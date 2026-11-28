package dev.lorp.tei.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.core.SearchIndex;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientServices;
import dev.lorp.tei.platform.Services;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

public final class TeiTags {
   public static final ResourceLocation HIDDEN_FROM_RECIPE_VIEWERS = ResourceLocation.fromNamespaceAndPath("c", "hidden_from_recipe_viewers");
   private static final Map<TagKey<?>, ResourceLocation> MODELED_TAGS = new ConcurrentHashMap<>();
   private static volatile TeiTags.Exclusions exclusions = new TeiTags.Exclusions();
   @Nullable
   private static TeiTags.Data<Item> items;
   @Nullable
   private static TeiTags.Data<Fluid> fluids;

   private TeiTags() {
   }

   public static synchronized void invalidate() {
      items = null;
      fluids = null;
      SearchIndex.invalidateTagCache();
   }

   private static synchronized TeiTags.Data<Item> items() {
      if (items == null) {
         items = build(BuiltInRegistries.ITEM, i -> true);
      }

      return items;
   }

   public static boolean isFlowingVariant(Fluid f) {
      if (f instanceof FlowingFluid ff && f == ff.getFlowing() && ff.getSource() != f) {
         return true;
      }

      return false;
   }

   private static synchronized TeiTags.Data<Fluid> fluids() {
      if (fluids == null) {
         fluids = build(BuiltInRegistries.FLUID, f -> !isFlowingVariant(f));
      }

      return fluids;
   }

   private static <T> TeiTags.Data<T> build(Registry<T> registry, Predicate<T> filter) {
      ResourceLocation rid = registry.key().location();
      Set<T> hidden = new HashSet<>(values(registry, TagKey.create(registry.key(), HIDDEN_FROM_RECIPE_VIEWERS), filter));
      TeiTags.Exclusions ex = exclusions;
      Map<TagKey<T>, List<T>> raw = new HashMap<>();
      registry.getTagNames().forEach(key -> {
         if (!ex.contains(rid, key.location())) {
            List<T> list = values(registry, (TagKey<T>)key, filter);
            if (!hidden.containsAll(list)) {
               raw.put((TagKey<T>)key, list);
            }
         }
      });
      logUntranslated(raw.keySet());
      Map<Set<T>, TagKey<T>> bySet = new HashMap<>();

      for (Entry<TagKey<T>, List<T>> e : raw.entrySet()) {
         Set<T> set = new HashSet<>(e.getValue());
         bySet.merge(set, e.getKey(), TeiTags::betterTag);
      }

      Map<TagKey<T>, List<T>> values = new HashMap<>();
      Map<Set<T>, TagKey<T>> byContents = new HashMap<>();

      for (Entry<Set<T>, TagKey<T>> e : bySet.entrySet()) {
         values.put(e.getValue(), raw.get(e.getValue()));
         if (e.getKey().size() >= 2) {
            byContents.put(e.getKey(), e.getValue());
         }
      }

      List<TagKey<T>> sorted = new ArrayList<>(values.keySet());
      sorted.sort(Comparator.comparing(kx -> kx.location().toString()));
      List<TagKey<T>> bySize = new ArrayList<>(sorted);
      bySize.sort(Comparator.comparingInt(kx -> -values.get(kx).size()));
      Map<T, List<TagKey<T>>> tagsOf = new HashMap<>();

      for (TagKey<T> k : bySize) {
         if (values.get(k).size() >= 2) {
            for (T v : values.get(k)) {
               tagsOf.computeIfAbsent(v, x -> new ArrayList<>()).add(k);
            }
         }
      }

      Map<T, TagKey<T>> singles = new HashMap<>();

      for (TagKey<T> kx : sorted) {
         List<T> v = values.get(kx);
         if (v.size() == 1) {
            singles.merge(v.getFirst(), kx, TeiTags::betterTag);
         }
      }

      return new TeiTags.Data<>(List.copyOf(sorted), values, byContents, tagsOf, singles, new ConcurrentHashMap<>());
   }

   private static <T> List<T> values(Registry<T> registry, TagKey<T> key, Predicate<T> filter) {
      List<T> out = new ArrayList<>();
      registry.getTag(key).ifPresent(set -> set.forEach(h -> {
            if (filter.test((T)h.value())) {
               out.add((T)h.value());
            }
         }));
      return List.copyOf(new LinkedHashSet<>(out));
   }

   private static <T> TagKey<T> betterTag(TagKey<T> a, TagKey<T> b) {
      boolean at = hasTranslation(a);
      boolean bt = hasTranslation(b);
      if (at != bt) {
         return at ? a : b;
      } else {
         boolean am = model(a) != null;
         boolean bm = model(b) != null;
         if (am != bm) {
            return am ? a : b;
         } else {
            String an = a.location().getNamespace();
            String bn = b.location().getNamespace();
            if (!an.equals(bn)) {
               boolean forge = Services.PLATFORM.isModLoaded("forge");
               if (an.equals("minecraft")) {
                  return a;
               }

               if (bn.equals("minecraft")) {
                  return b;
               }

               if (an.equals("c")) {
                  return a;
               }

               if (bn.equals("c")) {
                  return b;
               }

               if (an.equals("fabric")) {
                  return forge ? b : a;
               }

               if (bn.equals("fabric")) {
                  return forge ? a : b;
               }

               if (an.equals("forge")) {
                  return forge ? a : b;
               }

               if (bn.equals("forge")) {
                  return forge ? b : a;
               }
            }

            return a.location().toString().length() <= b.location().toString().length() ? a : b;
         }
      }
   }

   private static final java.util.Set<String> LOGGED_UNTRANSLATED = java.util.concurrent.ConcurrentHashMap.newKeySet();

   private static void logUntranslated(Collection<? extends TagKey<?>> tags) {
      try {
         if (!TeiConfig.LOG_UNTRANSLATED_TAGS.get()) {
            return;
         }
      } catch (Throwable var4) {
         return;
      }

      List<String> untranslated = new ArrayList<>();

      for (TagKey<?> t : tags) {
         String id = t.location().toString();
         if (!hasTranslation(t) && LOGGED_UNTRANSLATED.add(id)) {
            untranslated.add(id);
         }
      }

      if (!untranslated.isEmpty()) {
         // One line instead of one warning per tag (packs easily have hundreds), and each tag only once per session
         untranslated.sort(null);
         TrulyEnoughItems.LOGGER.warn("[TEI] {} untranslated tag(s): #{}", untranslated.size(), String.join(", #", untranslated));
         TrulyEnoughItems.LOGGER.info("[TEI]  Tag warning can be disabled in the config, EMI docs describe how to add a translation or exclude tags.");
      }
   }

   public static void logNonTagIngredients(Collection<TeiDisplay> displays) {
      try {
         if (!TeiConfig.LOG_NON_TAG_INGREDIENTS.get()) {
            return;
         }
      } catch (Throwable var6) {
         return;
      }

      for (TeiDisplay d : displays) {
         if (d.usableForRecipeTree()) {
            Set<List<ItemStack>> seen = new HashSet<>();

            for (TeiSlot s : d.slots()) {
               if (s.role() == TeiSlot.Role.INPUT && s.stacks().size() >= 2 && seen.add(s.stacks()) && TagTooltip.find(s.stacks()) == null) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Recipe {} uses non-tag ingredient: {}", d.id(), s.stacks());
               }
            }
         }
      }
   }

   public static List<TagKey<Item>> itemTags() {
      return items().sorted();
   }

   public static List<TagKey<Fluid>> fluidTags() {
      return fluids().sorted();
   }

   public static List<Item> values(TagKey<Item> tag) {
      return items().values().getOrDefault(tag, List.of());
   }

   public static List<Fluid> fluidValues(TagKey<Fluid> tag) {
      return fluids().values().getOrDefault(tag, List.of());
   }

   @Nullable
   public static TagKey<Item> exactItems(Set<Item> set) {
      return set.size() < 2 ? null : items().byContents().get(set);
   }

   @Nullable
   public static TagKey<Fluid> exactFluids(Set<Fluid> set) {
      return set.size() < 2 ? null : fluids().byContents().get(set);
   }

   public static List<TagKey<Item>> coverItems(Set<Item> set) {
      return cover(items(), set);
   }

   public static List<TagKey<Fluid>> coverFluids(Set<Fluid> set) {
      return cover(fluids(), set);
   }

   private static <T> List<TagKey<T>> cover(TeiTags.Data<T> data, Set<T> set) {
      return set.size() < 2 ? List.of() : data.covers().computeIfAbsent(Set.copyOf(set), s -> {
         List<TagKey<T>> candidates = new ArrayList<>();
         Set<TagKey<T>> seen = new HashSet<>();

         for (T v : s) {
            for (TagKey<T> k : data.tagsOf().getOrDefault(v, List.of())) {
               if (seen.add(k)) {
                  candidates.add(k);
               }
            }
         }

         candidates.sort(Comparator.<TagKey<T>>comparingInt(kx -> -data.values().get(kx).size()).thenComparing(kx -> kx.location().toString()));
         Set<T> left = new HashSet<>(s);
         List<TagKey<T>> keys = new ArrayList<>();

         for (TagKey<T> kx : candidates) {
            List<T> values = data.values().get(kx);
            if (left.containsAll(values)) {
               values.forEach(left::remove);
               keys.add(kx);
            }

            if (left.isEmpty()) {
               break;
            }
         }

         for (T v : List.copyOf(left)) {
            TagKey<T> single = data.singles().get(v);
            if (single != null) {
               keys.add(single);
               left.remove(v);
            }
         }

         return List.copyOf(keys);
      });
   }

   public static boolean isItem(TagKey<?> tag) {
      return tag.registry().equals(Registries.ITEM);
   }

   public static boolean isFluid(TagKey<?> tag) {
      return tag.registry().equals(Registries.FLUID);
   }

   public static boolean hasTranslation(TagKey<?> tag) {
      return translationKey(tag) != null;
   }

   @Nullable
   public static String translationKey(TagKey<?> tag) {
      ResourceLocation registry = tag.registry().location();
      String s;
      if (registry.getNamespace().equals("minecraft")) {
         s = translatePrefix("tag." + registry.getPath().replace("/", ".") + ".", tag.location());
      } else {
         s = translatePrefix("tag." + registry.getNamespace() + "." + registry.getPath().replace("/", ".") + ".", tag.location());
      }

      return s != null ? s : translatePrefix("tag.", tag.location());
   }

   @Nullable
   private static String translatePrefix(String prefix, ResourceLocation id) {
      String s = prefix + id.getNamespace() + "." + id.getPath().replace('/', '.');
      if (I18n.exists(s)) {
         return s;
      } else {
         if (id.getNamespace().equals("forge")) {
            s = prefix + "c." + id.getPath().replace('/', '.');
            if (I18n.exists(s)) {
               return s;
            }
         }

         return null;
      }
   }

   public static Component name(TagKey<?> tag) {
      String key = translationKey(tag);
      return key == null ? Component.literal("#" + tag.location()) : Component.translatable(key);
   }

   public static void registerModels(Consumer<ResourceLocation> event) {
      MODELED_TAGS.clear();
      ResourceManager manager = Minecraft.getInstance().getResourceManager();

      for (ResourceLocation id : manager.listResources("models/tag_icons", rl -> rl.getPath().endsWith(".json")).keySet()) {
         if (id.getNamespace().equals("tei")) {
            String path = id.getPath();
            path = path.substring("models/tag_icons/".length(), path.length() - 5);
            String[] parts = path.split("/");
            if (parts.length >= 3) {
               try {
                  TagKey<?> key = TagKey.create(
                     ResourceKey.createRegistryKey(ResourceLocation.withDefaultNamespace(parts[1])),
                     ResourceLocation.fromNamespaceAndPath(parts[0], path.substring(parts[0].length() + parts[1].length() + 2))
                  );
                  ResourceLocation mid = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "tag_icons/" + path);
                  MODELED_TAGS.putIfAbsent(key, mid);
                  event.accept(mid);
               } catch (Exception var9) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Bad tag model {}: {}", id, var9.toString());
               }
            }
         }
      }

      for (ResourceLocation idx : manager.listResources("models/tag", rl -> rl.getPath().endsWith(".json")).keySet()) {
         String path = idx.getPath();
         path = path.substring(11, path.length() - 5);
         String[] parts = path.split("/");
         if (parts.length > 1) {
            try {
               TagKey<?> key = TagKey.create(
                  ResourceKey.createRegistryKey(ResourceLocation.withDefaultNamespace(parts[0])),
                  ResourceLocation.fromNamespaceAndPath(idx.getNamespace(), path.substring(1 + parts[0].length()))
               );
               ResourceLocation mid = ResourceLocation.fromNamespaceAndPath(idx.getNamespace(), "tag/" + path);
               MODELED_TAGS.put(key, mid);
               event.accept(mid);
            } catch (Exception var8) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Bad tag model {}: {}", idx, var8.toString());
            }
         }
      }

      invalidate();
   }

   @Nullable
   public static ResourceLocation model(TagKey<?> tag) {
      ResourceLocation rid = tag.location();
      return rid.getNamespace().equals("forge") && !MODELED_TAGS.containsKey(tag)
         ? MODELED_TAGS.get(TagKey.create(tag.registry(), ResourceLocation.fromNamespaceAndPath("c", rid.getPath())))
         : MODELED_TAGS.get(tag);
   }

   private static final Direction[] DIRECTIONS = Direction.values();
   // Render thread only; reseeded before every getQuads call, so sharing it is invisible.
   private static final RandomSource MODEL_RANDOM = RandomSource.create();

   public static boolean renderModel(GuiGraphics g, TagKey<?> tag, int x, int y) {
      ResourceLocation id = model(tag);
      if (id == null) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         BakedModel model = ClientServices.CLIENT.standaloneModel(id);
         if (model != null && model != mc.getModelManager().getMissingModel()) {
            PoseStack ps = g.pose();
            ps.pushPose();
            ps.translate((float)(x + 8), (float)(y + 8), 150.0F);
            ps.scale(16.0F, -16.0F, 16.0F);
            model.getTransforms().getTransform(ItemDisplayContext.GUI).apply(false, ps);
            ps.translate(-0.5F, -0.5F, -0.5F);
            boolean flat = !model.usesBlockLight();
            g.flush();
            if (flat) {
               Lighting.setupForFlatItems();
            }

            VertexConsumer vc = g.bufferSource().getBuffer(Sheets.translucentCullBlockSheet());
            RandomSource random = MODEL_RANDOM;
            Pose pose = ps.last();

            for (Direction d : DIRECTIONS) {
               random.setSeed(42L);

               for (BakedQuad q : model.getQuads(null, d, random)) {
                  vc.putBulkData(pose, q, 1.0F, 1.0F, 1.0F, 1.0F, 15728880, OverlayTexture.NO_OVERLAY);
               }
            }

            random.setSeed(42L);

            for (BakedQuad q : model.getQuads(null, null, random)) {
               vc.putBulkData(pose, q, 1.0F, 1.0F, 1.0F, 1.0F, 15728880, OverlayTexture.NO_OVERLAY);
            }

            g.flush();
            if (flat) {
               Lighting.setupFor3DItems();
            }

            ps.popPose();
            return true;
         } else {
            return false;
         }
      }
   }

   public static void renderIcon(GuiGraphics g, TagKey<?> tag, int x, int y) {
      if (!renderModel(g, tag, x, y)) {
         if (isFluid(tag)) {
            List<Fluid> list = fluidValues((TagKey<Fluid>)tag);
            if (!list.isEmpty()) {
               TagTooltip.Client.drawFluid(g, new TeiFluidStack(list.getFirst(), 1000L), x, y);
            }
         } else if (isItem(tag)) {
            List<Item> list = values((TagKey<Item>)tag);
            if (!list.isEmpty()) {
               g.renderItem(new ItemStack((ItemLike)list.getFirst()), x, y);
            }
         }
      }
   }

   private static record Data<T>(
      List<TagKey<T>> sorted,
      Map<TagKey<T>, List<T>> values,
      Map<Set<T>, TagKey<T>> byContents,
      Map<T, List<TagKey<T>>> tagsOf,
      Map<T, TagKey<T>> singles,
      Map<Set<T>, List<TagKey<T>>> covers
   ) {
   }

   public static final class Exclusions {
      final Set<ResourceLocation> global = new HashSet<>();
      final Map<ResourceLocation, Set<ResourceLocation>> byType = new HashMap<>();

      void add(ResourceLocation id) {
         this.global.add(id);
      }

      void add(ResourceLocation type, ResourceLocation id) {
         this.byType.computeIfAbsent(type, t -> new HashSet<>()).add(id);
      }

      void clear() {
         this.global.clear();
         this.byType.clear();
      }

      public boolean contains(ResourceLocation type, ResourceLocation id) {
         return this.global.contains(id) || this.byType.containsKey(type) && this.byType.get(type).contains(id);
      }
   }

   public static final class ExclusionsLoader extends SimplePreparableReloadListener<TeiTags.Exclusions> {
      protected TeiTags.Exclusions prepare(ResourceManager manager, ProfilerFiller profiler) {
         TeiTags.Exclusions out = new TeiTags.Exclusions();

         for (ResourceLocation id : manager.listResources("tag/exclusions", rl -> rl.getPath().endsWith(".json")).keySet()) {
            if (id.getNamespace().equals("emi") || id.getNamespace().equals("tei")) {
               for (Resource resource : manager.getResourceStack(id)) {
                  try (Reader reader = resource.openAsReader()) {
                     JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                     if (json.has("replace") && json.get("replace").getAsBoolean()) {
                        out.clear();
                     }

                     for (String key : json.keySet()) {
                        if (json.get(key).isJsonArray()) {
                           ResourceLocation type = key.equals("exclusions") ? null : ResourceLocation.parse(key);

                           for (JsonElement el : json.getAsJsonArray(key)) {
                              ResourceLocation eid = ResourceLocation.parse(el.getAsString());
                              ResourceLocation forge = eid.getNamespace().equals("c") ? ResourceLocation.fromNamespaceAndPath("forge", eid.getPath()) : null;
                              if (type == null) {
                                 out.add(eid);
                                 if (forge != null) {
                                    out.add(forge);
                                 }
                              } else {
                                 out.add(type, eid);
                                 if (forge != null) {
                                    out.add(type, forge);
                                 }
                              }
                           }
                        }
                     }
                  } catch (Exception var19) {
                     TrulyEnoughItems.LOGGER.error("[TEI] Error loading tag exclusions {}", id, var19);
                  }
               }
            }
         }

         return out;
      }

      protected void apply(TeiTags.Exclusions loaded, ResourceManager manager, ProfilerFiller profiler) {
         TeiTags.exclusions = loaded;
         TeiTags.invalidate();
         TagTooltip.invalidate();
         SearchIndex.invalidateTagCache();
      }
   }
}
