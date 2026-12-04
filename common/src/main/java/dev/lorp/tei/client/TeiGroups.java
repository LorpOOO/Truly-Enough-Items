package dev.lorp.tei.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Services;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.Map.Entry;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.BannerPatternItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SignItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

public final class TeiGroups {
   private static final Gson GSON = new Gson();
   public static final ResourceLocation SPAWN_EGGS = ResourceLocation.fromNamespaceAndPath("tei", "spawn_eggs");
   public static final ResourceLocation DEFAULTS = ResourceLocation.fromNamespaceAndPath("tei", "defaults");
   private static volatile TeiGroups.Data data = new TeiGroups.Data(List.of(), Set.of());
   private static final List<TeiGroups.Provider> PROVIDERS = new CopyOnWriteArrayList<>();
   private static volatile int version;
   public static final String DEFAULT_FILE = "default.json";
   private static final String OLD_DEFAULT_MARK = "\"entries\": [\"*\"]";
   private static volatile List<TeiGroups.DataGroup> resourceGroups = List.of();
   private static volatile Set<ResourceLocation> resourceRemoved = Set.of();
   private static final int DEFAULTS_VERSION = 2;
   private static final String VERSION_KEY = "tei_defaults_version";

   private TeiGroups() {
   }

   public static int version() {
      return version;
   }

   public static void changed() {
      version++;
   }

   public static void addProvider(TeiGroups.Provider p) {
      PROVIDERS.add(p);
      changed();
   }

   public static boolean defaultRemoved(ResourceLocation id) {
      Set<ResourceLocation> r = data.removed;
      return r.contains(DEFAULTS) || r.contains(id);
   }

   /** Resolved matchers of every group by id, filled while {@link #resolve()} runs; group references read it lazily. */
   private static volatile Map<ResourceLocation, Predicate<ItemStack>> refTargets = Map.of();
   /** Groups that take part in a reference cycle; references into them are skipped. */
   private static Set<ResourceLocation> refCyclic = Set.of();
   private static final Set<String> WARNED_REFS = java.util.concurrent.ConcurrentHashMap.newKeySet();

   /** The group id an entry refers to ({"group": id} or {"type": "tei:group", "id": id}), else null. */
   @Nullable
   private static ResourceLocation groupRef(JsonElement el) {
      if (!el.isJsonObject()) {
         return null;
      }

      JsonObject o = el.getAsJsonObject();
      String id = null;
      if (o.has("group") && o.get("group").isJsonPrimitive()) {
         id = o.get("group").getAsString();
      } else if (o.has("type") && "tei:group".equals(GsonHelper.getAsString(o, "type", "")) && o.has("id")) {
         id = GsonHelper.getAsString(o, "id");
      }

      return id == null ? null : ResourceLocation.tryParse(id);
   }

   private static Map<ResourceLocation, Set<ResourceLocation>> references(List<TeiGroups.DataGroup> groups) {
      Map<ResourceLocation, Set<ResourceLocation>> refs = new LinkedHashMap<>();

      for (TeiGroups.DataGroup g : groups) {
         Set<ResourceLocation> out = refs.computeIfAbsent(g.id, k -> new java.util.LinkedHashSet<>());

         for (JsonElement el : g.entries) {
            ResourceLocation r = groupRef(el);
            if (r != null) {
               out.add(r);
            }
         }
      }

      return refs;
   }

   /** Every group that can reach itself through references. */
   private static Set<ResourceLocation> cyclic(Map<ResourceLocation, Set<ResourceLocation>> refs) {
      Set<ResourceLocation> out = new java.util.HashSet<>();

      for (ResourceLocation start : refs.keySet()) {
         java.util.ArrayDeque<ResourceLocation> todo = new java.util.ArrayDeque<>(refs.getOrDefault(start, Set.of()));
         Set<ResourceLocation> seen = new java.util.HashSet<>();

         while (!todo.isEmpty()) {
            ResourceLocation n = todo.poll();
            if (n.equals(start)) {
               out.add(start);
               break;
            }

            if (seen.add(n)) {
               todo.addAll(refs.getOrDefault(n, Set.of()));
            }
         }
      }

      return out;
   }

   /** How many reference levels a group sits above plain groups; composites must match before their parts. */
   private static int depth(ResourceLocation id, Map<ResourceLocation, Set<ResourceLocation>> refs, Set<ResourceLocation> cyclic, Map<ResourceLocation, Integer> memo) {
      Integer m = memo.get(id);
      if (m != null) {
         return m;
      }

      memo.put(id, 0);
      int d = 0;

      for (ResourceLocation r : refs.getOrDefault(id, Set.of())) {
         if (!cyclic.contains(r)) {
            d = Math.max(d, depth(r, refs, cyclic, memo) + 1);
         }
      }

      memo.put(id, d);
      return d;
   }

   public static synchronized List<TeiGroups.Group> resolve() {
      TeiGroups.Data d = data;
      List<TeiGroups.Group> raw = new ArrayList<>();
      Map<ResourceLocation, Set<ResourceLocation>> refs = references(d.groups);
      Set<ResourceLocation> cyclic = cyclic(refs);
      Map<ResourceLocation, Predicate<ItemStack>> targets = new java.util.concurrent.ConcurrentHashMap<>();
      refTargets = targets;
      refCyclic = cyclic;

      for (ResourceLocation c : cyclic) {
         if (WARNED_REFS.add("cycle:" + c)) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Item list group {} refers to itself through other groups; those references are skipped", c);
         }
      }

      for (TeiGroups.Provider p : PROVIDERS) {
         try {
            p.collect(raw);
         } catch (Throwable var7) {
            TrulyEnoughItems.LOGGER.error("[TEI] Error collecting script item list groups", var7);
         }
      }

      net.minecraft.core.HolderLookup.Provider regs = registries();

      for (TeiGroups.DataGroup g : d.groups) {
         try {
            raw.add(resolve(g, regs));
         } catch (Throwable var6) {
            TrulyEnoughItems.LOGGER.error("[TEI] Bad item list group {}", g.id, var6);
         }
      }

      Map<ResourceLocation, TeiGroups.Group> all = new LinkedHashMap<>();

      for (TeiGroups.Group g : raw) {
         all.merge(g.id, g, (a, b) -> {
            List<ResourceLocation> subs = new ArrayList<>(a.subgroups);
            b.subgroups.stream().filter(x -> !subs.contains(x)).forEach(subs::add);
            return new TeiGroups.Group(a.id, a.name, a.matcher.or(b.matcher), a.icon != null ? a.icon : b.icon, a.perItem || b.perItem, List.copyOf(subs));
         });
      }

      // References see removed groups too, so a pack can fold several groups into one and drop the originals.
      all.forEach((id, g) -> targets.put(id, g.matcher));
      List<TeiGroups.Group> merged = new ArrayList<>();

      for (TeiGroups.Group g : all.values()) {
         if (!d.removed.contains(g.id)) {
            merged.add(g);
         }
      }

      Map<ResourceLocation, Integer> memo = new java.util.HashMap<>();
      merged.sort((a, b) -> Integer.compare(depth(b.id, refs, cyclic, memo), depth(a.id, refs, cyclic, memo)));
      return List.copyOf(merged);
   }

   private static net.minecraft.core.HolderLookup.Provider registries() {
      ClientLevel level = Minecraft.getInstance().level;
      return (net.minecraft.core.HolderLookup.Provider)(level != null
         ? level.registryAccess()
         : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
   }

   private static TeiGroups.Group resolve(TeiGroups.DataGroup g, net.minecraft.core.HolderLookup.Provider regs) {
      Component name = parseName(g.name, g.id, regs);
      List<Predicate<ItemStack>> parts = new ArrayList<>();
      // Plain item ids (the bulk of e.g. tei:variants) go into a set: one hash lookup per stack instead of a
      // predicate call per entry, which made grouping thousands of items O(items x entries) on the render thread.
      Set<Item> plain = new it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet<>();

      for (JsonElement el : g.entries) {
         try {
            Item simple = plainItem(el);
            if (simple != null) {
               plain.add(simple);
               continue;
            }

            Predicate<ItemStack> p = parseEntry(el, regs);
            if (p != null) {
               parts.add(p);
            }
         } catch (Throwable var8) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Bad entry {} in item list group {}: {}", new Object[]{el, g.id, var8.toString()});
         }
      }

      Predicate<ItemStack> matcher = s -> {
         if (!plain.isEmpty() && plain.contains(s.getItem()) && !ModIngredientStacks.isCarrier(s)) {
            return true;
         }

         for (Predicate<ItemStack> p : parts) {
            if (p.test(s)) {
               return true;
            }
         }

         return false;
      };
      Predicate<ItemStack> icon = null;
      if (g.icon != null) {
         try {
            icon = parseEntry(g.icon, regs);
         } catch (Throwable var7) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Bad icon in item list group {}: {}", g.id, var7.toString());
         }
      }

      return new TeiGroups.Group(g.id, name, matcher, icon, g.perItem, g.subgroups);
   }

   private static Component parseName(@Nullable JsonElement el, ResourceLocation id, net.minecraft.core.HolderLookup.Provider regs) {
      if (el == null || el.isJsonNull()) {
         return Component.translatableWithFallback("tei.group." + id.getNamespace() + "." + id.getPath().replace('/', '.'), id.toString());
      } else {
         return (Component)(el.isJsonPrimitive()
            ? Component.translatable(el.getAsString())
            : (Component)ComponentSerialization.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, regs), el).getOrThrow());
      }
   }

   /** The item of an entry that is just an item id (no tag, wildcard or components), else null. */
   @Nullable
   private static Item plainItem(JsonElement el) {
      String id;
      if (el.isJsonPrimitive()) {
         id = el.getAsString();
      } else if (el.isJsonObject() && el.getAsJsonObject().size() == 1 && el.getAsJsonObject().has("item")
         && el.getAsJsonObject().get("item").isJsonPrimitive()) {
         id = el.getAsJsonObject().get("item").getAsString();
      } else {
         return null;
      }

      if (id.isEmpty() || id.equals("*") || id.startsWith("#")) {
         return null;
      } else {
         ResourceLocation rl = ResourceLocation.tryParse(id);
         return rl == null ? null : BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
      }
   }

   @Nullable
   private static Predicate<ItemStack> parseEntry(JsonElement el, net.minecraft.core.HolderLookup.Provider regs) {
      if (el.isJsonPrimitive()) {
         String s = el.getAsString();
         if (s.equals("*")) {
            return st -> !ModIngredientStacks.isCarrier(st);
         } else {
            return s.startsWith("#") ? itemTag(s.substring(1)) : item(s, null);
         }
      } else if (!el.isJsonObject()) {
         return null;
      } else {
         JsonObject o = el.getAsJsonObject();
         ResourceLocation ref = groupRef(el);
         if (ref != null) {
            if (refCyclic.contains(ref)) {
               return null;
            }

            // Read at test time: hidden.json is parsed before resolve() builds the targets of this reload.
            return s -> {
               Predicate<ItemStack> p = refTargets.get(ref);
               if (p == null) {
                  if (WARNED_REFS.add("missing:" + ref)) {
                     TrulyEnoughItems.LOGGER.warn("[TEI] Item list group reference to unknown group {}", ref);
                  }

                  return false;
               }

               return p.test(s);
            };
         }

         if (o.has("type") && "tei:mod".equals(GsonHelper.getAsString(o, "type", "")) && o.has("mod")) {
            String mod = GsonHelper.getAsString(o, "mod");
            return s -> mod.equals(ModIngredientStacks.namespace(s));
         }

         if (GsonHelper.getAsBoolean(o, "spawn_eggs", false)) {
            return st -> st.getItem() instanceof SpawnEggItem;
         } else if (o.has("tag")) {
            return itemTag(GsonHelper.getAsString(o, "tag"));
         } else if (o.has("item")) {
            String id = GsonHelper.getAsString(o, "item");
            if (id.startsWith("#")) {
               return itemTag(id.substring(1));
            } else {
               DataComponentPatch patch = o.has("components")
                  ? (DataComponentPatch)DataComponentPatch.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, regs), o.get("components")).getOrThrow()
                  : null;
               return item(id, patch);
            }
         } else if (o.has("fluid")) {
            String id = GsonHelper.getAsString(o, "fluid");
            if (id.startsWith("#")) {
               TagKey<Fluid> tag = TagKey.create(Registries.FLUID, ResourceLocation.parse(id.substring(1)));
               return s -> {
                  Fluid f = FluidIngredients.fluidOf(s);
                  return f != null && f.builtInRegistryHolder().is(tag);
               };
            } else {
               Optional<Fluid> fluid = BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse(id));
               if (fluid.isEmpty()) {
                  return null;
               } else {
                  Fluid f0 = fluid.get();
                  return s -> FluidIngredients.fluidOf(s) == f0;
               }
            }
         } else if (o.has("type")) {
            String raw = GsonHelper.getAsString(o, "type");
            String type = raw.equals("jeed:effect") ? "tei:effect" : raw;
            String uid = GsonHelper.getAsString(o, "id", "*");
            return s -> {
               ModIngredientStacks.Entry e = ModIngredientStacks.entry(s);
               if (e == null || !type.equals(e.typeId())) {
                  return false;
               } else if (uid.equals("*")) {
                  return true;
               } else {
                  try {
                     return uid.equals(e.handler().uid(e.ingredient()));
                  } catch (Throwable var5x) {
                     return false;
                  }
               }
            };
         } else if (o.has("mod")) {
            String mod = GsonHelper.getAsString(o, "mod");
            return s -> mod.equals(ModIngredientStacks.namespace(s));
         } else {
            return null;
         }
      }
   }

   private static Predicate<ItemStack> itemTag(String id) {
      TagKey<Item> tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(id));
      return s -> !ModIngredientStacks.isCarrier(s) && s.is(tag);
   }

   @Nullable
   private static Predicate<ItemStack> item(String id, @Nullable DataComponentPatch patch) {
      Optional<Item> item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id));
      if (item.isEmpty()) {
         return null;
      } else {
         Item it = item.get();
         if (patch != null && !patch.isEmpty()) {
            List<TypedDataComponent<?>> present = new ArrayList<>();
            List<DataComponentType<?>> absent = new ArrayList<>();

            for (Entry<DataComponentType<?>, Optional<?>> e : patch.entrySet()) {
               if (e.getValue().isPresent()) {
                  present.add(new TypedDataComponent(e.getKey(), e.getValue().get()));
               } else {
                  absent.add(e.getKey());
               }
            }

            return s -> {
               if (!s.is(it)) {
                  return false;
               } else {
                  for (TypedDataComponent<?> c : present) {
                     if (!Objects.equals(s.get(c.type()), c.value())) {
                        return false;
                     }
                  }

                  for (DataComponentType<?> t : absent) {
                     if (s.has(t)) {
                        return false;
                     }
                  }

                  return true;
               }
            };
         } else {
            return s -> s.is(it) && !ModIngredientStacks.isCarrier(s);
         }
      }
   }

   public static Path configDir() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("groups");
   }

   public static Path hiddenFile() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("hidden.json");
   }

   public static synchronized void reloadConfig() {
      List<TeiGroups.DataGroup> groups = new ArrayList<>();
      Set<ResourceLocation> removed = new HashSet<>();
      Path dir = configDir();

      try {
         Files.createDirectories(dir);

         try (Stream<Path> files = Files.list(dir)) {
            for (Path p : files.filter(f -> f.getFileName().toString().endsWith(".json"))
               .sorted(Comparator.<Path, Boolean>comparing(f -> f.getFileName().toString().equals("default.json")).thenComparing(Comparator.naturalOrder()))
               .toList()) {
               String base = p.getFileName().toString();
               base = base.substring(0, base.length() - ".json".length());

               try (Reader reader = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                  readFile((JsonElement)GsonHelper.fromJson(GSON, reader, JsonElement.class), "tei", base, groups, removed);
               } catch (Exception var13) {
                  TrulyEnoughItems.LOGGER.error("[TEI] Error loading item list groups from {}", p, var13);
               }
            }
         }
      } catch (Exception var15) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read {}", dir, var15);
      }

      groups.addAll(resourceGroups);
      removed.addAll(resourceRemoved);
      data = new TeiGroups.Data(List.copyOf(groups), Set.copyOf(removed));
      loadHidden();
      changed();
   }

   private static void loadHidden() {
      Path file = hiddenFile();
      List<Predicate<ItemStack>> parts = new ArrayList<>();
      HiddenStacks.migrateLegacy();

      try {
         // hidden.json can hide whole groups ({"group": "<id>"}); build the group targets now, even with
         // item list grouping turned off, which never calls resolve() otherwise.
         resolve();
      } catch (Throwable e) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not resolve item list groups for {}", file, e);
      }

      try {
         if (!Files.exists(file)) {
            ConfigIO.writeAtomic(file, "{\n  \"items\": []\n}\n");
         }

         try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement root;
            try {
               root = (JsonElement)GsonHelper.fromJson(GSON, reader, JsonElement.class);
            } catch (JsonParseException var11) {
               ConfigIO.backupCorrupt(file);
               throw var11;
            }

            JsonElement items = root instanceof JsonObject o ? o.get("items") : root;
            net.minecraft.core.HolderLookup.Provider regs = registries();

            for (JsonElement el : entries(items)) {
               try {
                  Predicate<ItemStack> p = parseEntry(el, regs);
                  if (p != null) {
                     parts.add(p);
                  }
               } catch (Throwable var10) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Bad entry {} in {}: {}", new Object[]{el, file, var10.toString()});
               }
            }
         }
      } catch (Exception var13) {
         TrulyEnoughItems.LOGGER.error("[TEI] Error loading {}", file, var13);
      }

      HiddenStacks.setConfigHidden(parts.isEmpty() ? null : s -> {
         for (Predicate<ItemStack> p : parts) {
            if (p.test(s)) {
               return true;
            }
         }

         return false;
      });
   }

   private static List<JsonElement> entries(@Nullable JsonElement en) {
      List<JsonElement> out = new ArrayList<>();
      if (en != null && !en.isJsonNull()) {
         List<JsonElement> raw = new ArrayList<>();
         if (en instanceof JsonArray arr) {
            arr.forEach(raw::add);
         } else {
            raw.add(en);
         }

         for (JsonElement el : raw) {
            if (el.isJsonPrimitive() && el.getAsString().contains(",")) {
               for (String part : el.getAsString().split(",")) {
                  if (!part.isBlank()) {
                     out.add(new JsonPrimitive(part.trim()));
                  }
               }
            } else {
               out.add(el);
            }
         }

         return out;
      } else {
         return out;
      }
   }

   private static Predicate<ItemStack> tags(String... ids) {
      List<TagKey<Item>> keys = new ArrayList<>();

      for (String id : ids) {
         keys.add(TagKey.create(Registries.ITEM, ResourceLocation.parse(id)));
      }

      return s -> {
         for (TagKey<Item> k : keys) {
            if (s.is(k)) {
               return true;
            }
         }

         return false;
      };
   }

   private static Predicate<ItemStack> path(Predicate<String> test) {
      return s -> test.test(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath());
   }

   private static Predicate<ItemStack> block(Predicate<Block> test) {
      return s -> {
         if (s.getItem() instanceof BlockItem bi && test.test(bi.getBlock())) {
            return true;
         }

         return false;
      };
   }

   private static List<TeiGroups.DefaultGroup> defaultGroups() {
      return List.of(
         new TeiGroups.DefaultGroup("tei:banners", "tei.group.banners", tags("minecraft:banners")),
         new TeiGroups.DefaultGroup(
            "tei:banner_patterns", "tei.group.banner_patterns", path(p -> p.endsWith("_banner_pattern")).or(s -> s.getItem() instanceof BannerPatternItem)
         ),
         new TeiGroups.DefaultGroup("tei:beds", "tei.group.beds", tags("minecraft:beds")),
         new TeiGroups.DefaultGroup("tei:boats", "tei.group.boats", tags("minecraft:boats", "minecraft:chest_boats").or(s -> s.getItem() instanceof BoatItem)),
         new TeiGroups.DefaultGroup("tei:minecarts", "tei.group.minecarts", path(p -> p.endsWith("minecart")).or(s -> s.getItem() instanceof MinecartItem)),
         new TeiGroups.DefaultGroup("tei:music_discs", "tei.group.music_discs", tags("c:music_discs").or(path(p -> p.startsWith("music_disc_")))),
         new TeiGroups.DefaultGroup(
            "tei:armor_trims", "tei.group.armor_trims", tags("minecraft:trim_templates").or(path(p -> p.endsWith("_armor_trim_smithing_template")))
         ),
         new TeiGroups.DefaultGroup(
            "tei:pottery_sherds", "tei.group.pottery_sherds", tags("minecraft:decorated_pot_sherds").or(path(p -> p.endsWith("_pottery_sherd")))
         ),
         new TeiGroups.DefaultGroup("tei:mob_heads", "tei.group.mob_heads", block(b -> b instanceof AbstractSkullBlock)),
         new TeiGroups.DefaultGroup("tei:corals", "tei.group.corals", path(p -> p.contains("coral"))),
         new TeiGroups.DefaultGroup("tei:dyes", "tei.group.dyes", tags("c:dyes").or(s -> s.getItem() instanceof DyeItem)),
         new TeiGroups.DefaultGroup("tei:signs", "tei.group.signs", tags("minecraft:signs", "minecraft:hanging_signs").or(s -> s.getItem() instanceof SignItem)),
         new TeiGroups.DefaultGroup("tei:candles", "tei.group.candles", tags("minecraft:candles")),
         new TeiGroups.DefaultGroup("tei:glass_panes", "tei.group.glass_panes", tags("c:glass_panes").or(path(p -> p.endsWith("glass_pane")))),
         new TeiGroups.DefaultGroup("tei:glass", "tei.group.glass", tags("c:glass_blocks").or(path(p -> p.equals("glass") || p.endsWith("_stained_glass")))),
         new TeiGroups.DefaultGroup("tei:concrete_powder", "tei.group.concrete_powder", tags("c:concrete_powders").or(path(p -> p.endsWith("concrete_powder")))),
         new TeiGroups.DefaultGroup("tei:concrete", "tei.group.concrete", tags("c:concretes").or(path(p -> p.endsWith("_concrete")))),
         new TeiGroups.DefaultGroup("tei:shulker_boxes", "tei.group.shulker_boxes", tags("c:shulker_boxes").or(block(b -> b instanceof ShulkerBoxBlock))),
         new TeiGroups.DefaultGroup(
            "tei:copper",
            "tei.group.copper",
            s -> {
               ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
               String p = id.getPath();
               return id.getNamespace().equals("minecraft")
                  && p.contains("copper")
                  && s.getItem() instanceof BlockItem
                  && !p.contains("ore")
                  && !p.startsWith("raw_");
            }
         ),
         new TeiGroups.DefaultGroup("tei:flowers", "tei.group.flowers", tags("minecraft:small_flowers", "minecraft:tall_flowers")),
         new TeiGroups.DefaultGroup("tei:seeds", "tei.group.seeds", tags("c:seeds").or(path(p -> p.endsWith("_seeds") || p.equals("pitcher_pod"))))
      );
   }

   @Nullable
   private static Path defaultFileFinal;
   private static long defaultFileFinalStamp;

   public static void ensureDefaultFile(List<ItemStack> itemList) {
      Path file = configDir().resolve("default.json");
      writeExample();

      try {
         JsonObject existing = null;
         if (Files.exists(file)) {
            // A file already found final is not re-read and re-parsed on every index swap while it stays untouched.
            long stamp = Files.getLastModifiedTime(file).toMillis() * 31L + Files.size(file);
            if (file.equals(defaultFileFinal) && stamp == defaultFileFinalStamp) {
               return;
            }

            String text = Files.readString(file);
            if (!text.contains("\"entries\": [\"*\"]")) {
               JsonElement parsed = (JsonElement)GsonHelper.fromJson(GSON, text, JsonElement.class);
               if (!(parsed instanceof JsonObject o) || GsonHelper.getAsInt(o, "tei_defaults_version", 1) >= 2) {
                  defaultFileFinal = file;
                  defaultFileFinalStamp = stamp;
                  return;
               }

               existing = o;
            }
         }

         List<TeiGroups.DefaultGroup> families = defaultGroups();
         Set<String> eggs = new TreeSet<>();
         Set<String> variants = new LinkedHashSet<>();
         Map<String, Set<String>> members = new LinkedHashMap<>();

         for (TeiGroups.DefaultGroup g : families) {
            members.put(g.id(), new LinkedHashSet<>());
         }

         Map<Item, Integer> counts = new HashMap<>();

         for (ItemStack s : itemList) {
            if (!ModIngredientStacks.isCarrier(s)) {
               counts.merge(s.getItem(), 1, Integer::sum);
            }
         }

         for (ItemStack sx : itemList) {
            if (!ModIngredientStacks.isCarrier(sx)) {
               String id = BuiltInRegistries.ITEM.getKey(sx.getItem()).toString();
               if (sx.getItem() instanceof SpawnEggItem) {
                  eggs.add(id);
               } else {
                  TeiGroups.DefaultGroup family = null;
                  Iterator groups = families.iterator();

                  while (true) {
                     if (groups.hasNext()) {
                        TeiGroups.DefaultGroup g = (TeiGroups.DefaultGroup)groups.next();
                        if (!g.matcher().test(sx)) {
                           continue;
                        }

                        family = g;
                     }

                     if (family != null) {
                        members.get(family.id()).add(id);
                     } else if (counts.getOrDefault(sx.getItem(), 0) > 1) {
                        variants.add(id);
                     }
                     break;
                  }
               }
            }
         }

         JsonArray added = new JsonArray();

         for (TeiGroups.DefaultGroup g : families) {
            if (members.get(g.id()).size() > 1) {
               added.add(group(g.id(), g.name(), false, members.get(g.id())));
            }
         }

         JsonObject root;
         if (existing == null) {
            root = new JsonObject();
            root.addProperty("tei_defaults_version", 2);
            JsonArray groups = new JsonArray();
            groups.add(group("tei:spawn_eggs", "tei.group.spawn_eggs", false, eggs));
            groups.addAll(added);
            groups.add(group("tei:variants", "tei.group.variants", true, variants));
            root.add("groups", groups);
         } else {
            root = existing;
            JsonArray old = GsonHelper.isArrayNode(existing, "groups") ? existing.getAsJsonArray("groups") : new JsonArray();
            Set<String> have = new HashSet<>();

            for (JsonElement el : old) {
               if (el instanceof JsonObject) {
                  JsonObject o = (JsonObject)el;
                  if (o.has("id")) {
                     have.add(GsonHelper.getAsString(o, "id"));
                  }
               }
            }

            JsonArray groups = new JsonArray();
            boolean inserted = false;

            for (JsonElement elx : old) {
               if (!inserted && elx instanceof JsonObject o && "tei:variants".equals(GsonHelper.getAsString(o, "id", ""))) {
                  for (JsonElement a : added) {
                     if (!have.contains(((JsonObject)a).get("id").getAsString())) {
                        groups.add(a);
                     }
                  }

                  inserted = true;
               }

               groups.add(elx);
            }

            if (!inserted) {
               for (JsonElement ax : added) {
                  if (!have.contains(((JsonObject)ax).get("id").getAsString())) {
                     groups.add(ax);
                  }
               }
            }

            existing.add("groups", groups);
            existing.addProperty("tei_defaults_version", 2);
         }

         ConfigIO.writeAtomic(file, new GsonBuilder().setPrettyPrinting().create().toJson(root));
         reloadConfig();
      } catch (Exception var19) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not write {}", file, var19);
      }
   }

   /**
    * A disabled sample of composite groups next to default.json. The ".example" suffix keeps it from loading;
    * renaming it to .json turns it on.
    */
   private static void writeExample() {
      Path file = configDir().resolve("composite_groups.json.example");
      if (Files.exists(file)) {
         return;
      }

      String text = """
         {
           "_comment": "Rename this file to composite_groups.json to enable it. A group can include other groups with {\"group\": \"<id>\"} and whole mods with {\"mod\": \"<modid>\"}. Groups that include others are matched first, and \"remove\" can hide the parts that were folded in.",
           "groups": [
             {
               "id": "tei:nature",
               "name": "Nature",
               "entries": [
                 {"group": "tei:flowers"},
                 {"group": "tei:seeds"}
               ]
             },
             {
               "id": "tei:mod_create",
               "name": "Create",
               "entries": [
                 {"mod": "create"},
                 {"type": "tei:mod", "mod": "createaddition"}
               ]
             }
           ],
           "remove": ["tei:flowers", "tei:seeds"]
         }
         """;

      try {
         ConfigIO.writeAtomic(file, text);
      } catch (Exception e) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not write {}", file, e);
      }
   }

   private static JsonObject group(String id, String name, boolean perItem, Collection<String> ids) {
      JsonObject g = new JsonObject();
      g.addProperty("id", id);
      g.addProperty("name", name);
      if (perItem) {
         g.addProperty("per_item", true);
      }

      JsonArray e = new JsonArray();
      ids.forEach(e::add);
      g.add("entries", e);
      return g;
   }

   private static void readFile(@Nullable JsonElement root, String ns, String base, List<TeiGroups.DataGroup> groups, Set<ResourceLocation> removed) {
      if (root != null) {
         List<JsonObject> objects = new ArrayList<>();
         if (root instanceof JsonArray) {
            for (JsonElement el : (JsonArray)root) {
               if (el instanceof JsonObject o) {
                  objects.add(o);
               }
            }
         } else {
            label81:
            if (root instanceof JsonObject o) {
               if (o.has("groups")) {
                  JsonElement var16 = o.get("groups");
                  if (var16 instanceof JsonArray) {
                     for (JsonElement elx : (JsonArray)var16) {
                        if (elx instanceof JsonObject g) {
                           objects.add(g);
                        }
                     }

                     if (GsonHelper.isArrayNode(o, "remove")) {
                        for (JsonElement r : o.getAsJsonArray("remove")) {
                           removed.add(ResourceLocation.parse(r.getAsString()));
                        }
                     }
                     break label81;
                  }
               }

               objects.add(o);
            }
         }

         String path = base.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");

         for (int i = 0; i < objects.size(); i++) {
            JsonObject json = objects.get(i);
            if (GsonHelper.isArrayNode(json, "remove")) {
               for (JsonElement r : json.getAsJsonArray("remove")) {
                  removed.add(ResourceLocation.parse(r.getAsString()));
               }
            }

            if (json.has("entries") || json.has("subgroups")) {
               ResourceLocation id = json.has("id")
                  ? ResourceLocation.parse(GsonHelper.getAsString(json, "id"))
                  : ResourceLocation.fromNamespaceAndPath(ns, objects.size() == 1 ? path : path + "/" + i);
               List<ResourceLocation> subs = new ArrayList<>();
               if (GsonHelper.isArrayNode(json, "subgroups")) {
                  for (JsonElement el : json.getAsJsonArray("subgroups")) {
                     ResourceLocation rl = ResourceLocation.tryParse(el.getAsString());
                     if (rl != null) {
                        subs.add(rl);
                     }
                  }
               }

               groups.add(
                  new TeiGroups.DataGroup(
                     id,
                     json.get("name"),
                     json.get("icon"),
                     json.has("entries") ? entries(json.get("entries")) : List.of(),
                     GsonHelper.getAsBoolean(json, "per_item", false),
                     List.copyOf(subs)
                  )
               );
            }
         }
      }
   }

   private static record Data(List<TeiGroups.DataGroup> groups, Set<ResourceLocation> removed) {
   }

   private static record DataGroup(
      ResourceLocation id, @Nullable JsonElement name, @Nullable JsonElement icon, List<JsonElement> entries, boolean perItem, List<ResourceLocation> subgroups
   ) {
   }

   private static record DefaultGroup(String id, String name, Predicate<ItemStack> matcher) {
   }

   /**
    * An item list group. A group with {@code subgroups} is a container: its own entries (usually none) plus the listed
    * groups fold into one stack, and expanding it shows those groups, each still collapsed on its own.
    */
   public static record Group(
      ResourceLocation id, Component name, Predicate<ItemStack> matcher, @Nullable Predicate<ItemStack> icon, boolean perItem, List<ResourceLocation> subgroups
   ) {
      public Group(ResourceLocation id, Component name, Predicate<ItemStack> matcher, @Nullable Predicate<ItemStack> icon, boolean perItem) {
         this(id, name, matcher, icon, perItem, List.of());
      }

      public Group(ResourceLocation id, Component name, Predicate<ItemStack> matcher, @Nullable Predicate<ItemStack> icon) {
         this(id, name, matcher, icon, false, List.of());
      }
   }

   public static final class Loader extends SimplePreparableReloadListener<TeiGroups.Data> {
      protected TeiGroups.Data prepare(ResourceManager manager, ProfilerFiller profiler) {
         List<TeiGroups.DataGroup> groups = new ArrayList<>();
         Set<ResourceLocation> removed = new HashSet<>();
         String res = "tei/groups";

         for (Entry<ResourceLocation, Resource> e : manager.listResources(res, rl -> rl.getPath().endsWith(".json")).entrySet()) {
            ResourceLocation file = e.getKey();

            try (Reader reader = e.getValue().openAsReader()) {
               String path = file.getPath().substring(res.length() + 1, file.getPath().length() - ".json".length());
               TeiGroups.readFile((JsonElement)GsonHelper.fromJson(TeiGroups.GSON, reader, JsonElement.class), file.getNamespace(), path, groups, removed);
            } catch (Exception var14) {
               TrulyEnoughItems.LOGGER.error("[TEI] Error loading item list group {}", file, var14);
            }
         }

         return new TeiGroups.Data(List.copyOf(groups), Set.copyOf(removed));
      }

      protected void apply(TeiGroups.Data loaded, ResourceManager manager, ProfilerFiller profiler) {
         TeiGroups.resourceGroups = loaded.groups();
         TeiGroups.resourceRemoved = loaded.removed();
         TeiGroups.reloadConfig();
      }
   }

   public interface Provider {
      void collect(List<TeiGroups.Group> var1);
   }
}
