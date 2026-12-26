package dev.lorp.tei.plugin.multiblock;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiMenus;
import dev.lorp.tei.platform.Services;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class PatchouliMultiblocks {
   private static final String FOLDER = "patchouli_books";
   private static final String DEFAULT_LANGUAGE = "en_us";
   private static final int CYCLE_TICKS = 20;
   private static final int MAX_STATES = 64;
   @Nullable
   private static volatile Entries cached;

   private PatchouliMultiblocks() {
   }

   private record Entries(String language, Map<ResourceLocation, JsonObject> entries) {
   }

   public static boolean clearCache() {
      Entries known = cached;
      cached = null;
      return known != null && !known.entries().isEmpty();
   }

   static void collect(Map<ResourceLocation, List<MultiblockShape>> out) {
      Map<ResourceLocation, Object> registered = registered();
      Set<ResourceLocation> shown = new LinkedHashSet<>();
      entries().forEach((id, entry) -> {
         try {
            entry(id, entry, registered, shown, out);
         } catch (RuntimeException e) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Patchouli entry {} skipped: {}", id, e.toString());
         }
      });
      registered.forEach((id, multiblock) -> {
         if (shown.add(id)) {
            registered(id, multiblock, null, ItemStack.EMPTY, List.of(), out);
         }
      });
   }

   private static void entry(
      ResourceLocation id,
      JsonObject entry,
      Map<ResourceLocation, Object> registered,
      Set<ResourceLocation> shown,
      Map<ResourceLocation, List<MultiblockShape>> out
   ) {
      if (GsonHelper.getAsBoolean(entry, "secret", false) || !flag(GsonHelper.getAsString(entry, "flag", ""))) {
         return;
      }

      ItemStack icon = icon(GsonHelper.getAsString(entry, "icon", ""));
      Component entryName = name(GsonHelper.getAsString(entry, "name", ""));
      Map<String, ResourceLocation> byTitle = new LinkedHashMap<>();

      for (JsonElement p : GsonHelper.getAsJsonArray(entry, "pages")) {
         if (!p.isJsonObject()) {
            continue;
         }

         JsonObject page = p.getAsJsonObject();
         if (!isMultiblock(page) || !flag(GsonHelper.getAsString(page, "flag", ""))) {
            continue;
         }

         String pageName = GsonHelper.getAsString(page, "name", "");
         Component named = name(pageName);
         Component title = named != null ? named : entryName;
         ItemStack controller = block(pageName, icon);
         List<Component> text = text(GsonHelper.getAsString(page, "text", ""));
         ResourceLocation ref = page.has("multiblock_id") ? ResourceLocation.tryParse(GsonHelper.getAsString(page, "multiblock_id")) : null;
         if (ref != null && registered.containsKey(ref)) {
            if (shown.add(ref)) {
               registered(ref, registered.get(ref), title, controller, text, out);
            }
         } else if (page.has("multiblock")) {
            String key = title == null ? "" : title.getString();
            ResourceLocation at = byTitle.computeIfAbsent(key, k -> byTitle.isEmpty() ? id : id.withSuffix("/" + (byTitle.size() + 1)));
            try {
               JsonObject multiblock = GsonHelper.getAsJsonObject(page, "multiblock");
               MultiblockFormat.Blocks blocks = MultiblockFormat.blocks(multiblock);
               boolean related = named != null || contains(blocks, controller);
               for (MultiblockShape s : MultiblockFormat.shapes(at, multiblock, related ? title : null, related ? controller : ItemStack.EMPTY)) {
                  add(out, new MultiblockShape(at, s.title(), s.controller(), s.cells(), s.label(), text, s.view(), null));
               }
            } catch (RuntimeException e) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Patchouli multiblock in {} skipped: {}", id, e.getMessage() == null ? e.toString() : e.getMessage());
            }
         }
      }
   }

   private static boolean contains(MultiblockFormat.Blocks blocks, ItemStack item) {
      return blocks.cells().values().stream().anyMatch(c -> c.items().stream().anyMatch(st -> st.is(item.getItem())));
   }

   private static ItemStack block(String name, ItemStack fallback) {
      String[] key = name.split("\\.", 3);
      ResourceLocation id = key.length == 3 && key[0].equals("block") ? ResourceLocation.tryBuild(key[1], key[2].replace('.', '/')) : null;
      ItemStack st = id == null ? ItemStack.EMPTY : new ItemStack(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id));
      return st.isEmpty() ? fallback : st;
   }

   private static void add(Map<ResourceLocation, List<MultiblockShape>> out, MultiblockShape s) {
      out.computeIfAbsent(s.id(), k -> new ArrayList<>()).add(s);
   }

   private static void registered(
      ResourceLocation id, Object multiblock, @Nullable Component title, ItemStack icon, List<Component> text, Map<ResourceLocation, List<MultiblockShape>> out
   ) {
      try {
         Map<BlockPos, MultiblockShape.Cell> cells = cells(multiblock);
         if (cells.isEmpty()) {
            return;
         }

         ItemStack controller = icon.isEmpty() ? MultiblockShape.guessController(cells, BlockPos.ZERO) : icon;
         Component name = title != null ? title : Component.literal(MultiblockFormat.words(id.getPath()));
         add(out, new MultiblockShape(id, name, controller, cells, null, text, MultiblockShape.View.DEFAULT, null));
      } catch (Throwable t) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Patchouli multiblock {} skipped: {}", id, t.toString());
      }
   }

   private static Map<ResourceLocation, Object> registered() {
      try {
         Map<?, ?> all = (Map<?, ?>)Class.forName("vazkii.patchouli.common.multiblock.MultiblockRegistry").getField("MULTIBLOCKS").get(null);
         Map<ResourceLocation, Object> out = new TreeMap<>();
         all.forEach((k, v) -> out.put((ResourceLocation)k, v));
         return out;
      } catch (ClassNotFoundException notInstalled) {
         return Map.of();
      } catch (Throwable t) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read Patchouli's multiblocks: {}", t.toString());
         return Map.of();
      }
   }

   static Map<BlockPos, MultiblockShape.Cell> cells(Object multiblock) throws Exception {
      Method simulate = Class.forName("vazkii.patchouli.api.IMultiblock")
         .getMethod("simulate", Level.class, BlockPos.class, Rotation.class, boolean.class);
      Object result = simulate.invoke(multiblock, Minecraft.getInstance().level, BlockPos.ZERO, Rotation.NONE, false);
      Collection<?> blocks = (Collection<?>)((com.mojang.datafixers.util.Pair<?, ?>)result).getSecond();
      Class<?> block = Class.forName("vazkii.patchouli.api.IMultiblock$SimulateResult");
      Method position = block.getMethod("getWorldPosition");
      Method matcher = block.getMethod("getStateMatcher");
      Method displayed = Class.forName("vazkii.patchouli.api.IStateMatcher").getMethod("getDisplayedState", long.class);
      Map<Object, MultiblockShape.Cell> known = new java.util.IdentityHashMap<>();
      Map<BlockPos, MultiblockShape.Cell> out = new LinkedHashMap<>();

      for (Object b : blocks) {
         Object m = matcher.invoke(b);
         MultiblockShape.Cell cell = known.get(m);
         if (cell == null && !known.containsKey(m)) {
            Set<BlockState> states = new LinkedHashSet<>();
            BlockState first = null;
            for (long i = 0; i < MAX_STATES; i++) {
               BlockState st = (BlockState)displayed.invoke(m, i * CYCLE_TICKS);
               if (first == null) {
                  first = st;
               } else if (st == first) {
                  break;
               }

               if (st != null && !st.isAir()) {
                  states.add(st);
               }
            }

            cell = states.isEmpty() ? null : MultiblockShape.Cell.of(List.copyOf(states));
            known.put(m, cell);
         }

         if (cell != null) {
            out.put(((BlockPos)position.invoke(b)).immutable(), cell);
         }
      }

      return out;
   }

   private static Map<ResourceLocation, JsonObject> entries() {
      String language = Minecraft.getInstance().getLanguageManager().getSelected();
      Entries known = cached;
      if (known == null || !known.language().equals(language)) {
         known = new Entries(language, read(language));
         cached = known;
      }

      return known.entries();
   }

   private static Map<ResourceLocation, JsonObject> read(String language) {
      Map<ResourceLocation, JsonObject> out = new TreeMap<>();
      Map<ResourceLocation, String> chosen = new TreeMap<>();

      for (Entry<ResourceLocation, Resource> e : Minecraft.getInstance()
         .getResourceManager()
         .listResources(FOLDER, p -> p.getPath().endsWith(".json"))
         .entrySet()) {
         read(e.getKey().getNamespace(), e.getKey().getPath().substring(FOLDER.length() + 1), language, chosen, out, () -> {
            try (var in = e.getValue().open()) {
               return in.readAllBytes();
            }
         });
      }

      Path external = Services.PLATFORM.gameDir().resolve(FOLDER);
      if (Files.isDirectory(external)) {
         try (Stream<Path> files = Files.walk(external)) {
            for (Path p : (Iterable<Path>)files.filter(f -> f.toString().endsWith(".json")).sorted()::iterator) {
               read("patchouli", external.relativize(p).toString().replace('\\', '/'), language, chosen, out, () -> Files.readAllBytes(p));
            }
         } catch (IOException | java.io.UncheckedIOException e) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not list {}: {}", external, e.toString());
         }
      }

      return out;
   }

   @FunctionalInterface
   private interface Source {
      byte[] read() throws IOException;
   }

   private static void read(
      String namespace, String path, String language, Map<ResourceLocation, String> chosen, Map<ResourceLocation, JsonObject> out, Source source
   ) {
      String[] parts = path.split("/", 4);
      if (parts.length < 4 || !parts[2].equals("entries") || !parts[1].equals(language) && !parts[1].equals(DEFAULT_LANGUAGE)) {
         return;
      }

      ResourceLocation id = ResourceLocation.tryBuild(namespace, parts[3].substring(0, parts[3].length() - ".json".length()));
      if (id == null || parts[1].equals(DEFAULT_LANGUAGE) && language.equals(chosen.get(id)) && !language.equals(DEFAULT_LANGUAGE)) {
         return;
      }

      try {
         String text = new String(source.read(), StandardCharsets.UTF_8);
         if (text.contains("multiblock")) {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            if (o.has("pages")) {
               out.put(id, slim(o));
               chosen.put(id, parts[1]);
            }
         }
      } catch (IOException | RuntimeException e) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Patchouli entry {} could not be read: {}", id, e.toString());
      }
   }

   private static JsonObject slim(JsonObject entry) {
      JsonObject out = new JsonObject();
      for (String key : new String[]{"name", "icon", "flag", "secret"}) {
         if (entry.has(key)) {
            out.add(key, entry.get(key));
         }
      }

      JsonArray pages = new JsonArray();
      for (JsonElement p : GsonHelper.getAsJsonArray(entry, "pages")) {
         if (p.isJsonObject() && isMultiblock(p.getAsJsonObject())) {
            pages.add(p);
         }
      }

      out.add("pages", pages);
      return out;
   }

   private static boolean isMultiblock(JsonObject page) {
      String type = GsonHelper.getAsString(page, "type", "");
      return type.equals("multiblock") || type.equals("patchouli:multiblock");
   }

   private static boolean flag(String flag) {
      if (flag.isEmpty()) {
         return true;
      }

      try {
         return (Boolean)Class.forName("vazkii.patchouli.common.base.PatchouliConfig").getMethod("getConfigFlag", String.class).invoke(null, flag);
      } catch (ReflectiveOperationException | LinkageError notInstalled) {
         return ownFlag(flag);
      }
   }

   static boolean ownFlag(String flag) {

      if (flag.startsWith("&") || flag.startsWith("|")) {
         Stream<String> all = Stream.of(flag.substring(1).split(",")).map(String::trim);
         return flag.startsWith("&") ? all.allMatch(PatchouliMultiblocks::ownFlag) : all.anyMatch(PatchouliMultiblocks::ownFlag);
      }

      boolean wanted = !flag.startsWith("!");
      String name = (wanted ? flag : flag.substring(1)).trim().toLowerCase(java.util.Locale.ROOT);
      return (name.startsWith("mod:") && Services.PLATFORM.isModLoaded(name.substring("mod:".length()))) == wanted;
   }

   private static ItemStack icon(String icon) {
      if (icon.isEmpty() || icon.endsWith(".png")) {
         return ItemStack.EMPTY;
      }

      return TeiMenus.stacks(new com.google.gson.JsonPrimitive(icon.split("[\\[{#]", 2)[0])).stream().findFirst().orElse(ItemStack.EMPTY);
   }

   @Nullable
   private static Component name(String name) {
      if (name.isBlank()) {
         return null;
      }

      return I18n.exists(name) ? Component.translatable(name) : Component.literal(plain(name).replace("\n", " ").trim());
   }

   static String plain(String text) {
      return text.replaceAll("\\$\\((br2|p)\\)", "\n\n")
         .replaceAll("\\$\\(br\\)", "\n")
         .replaceAll("\\$\\(li\\d*\\)", "\n- ")
         .replaceAll("\\$\\([^)]*\\)", "")
         .replace("/$", "");
   }

   private static List<Component> text(String text) {
      if (text.isBlank()) {
         return List.of();
      }

      List<Component> out = new ArrayList<>();
      for (String line : plain(I18n.exists(text) ? I18n.get(text) : text).split("\n")) {
         if (!line.isBlank()) {
            out.add(Component.literal(line.trim()));
         }
      }

      return List.copyOf(out);
   }
}
