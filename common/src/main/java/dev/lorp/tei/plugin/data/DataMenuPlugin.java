package dev.lorp.tei.plugin.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiMenus;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.plugin.generic.GenericRecipePlugin;
import java.lang.reflect.Field;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

@TeiPlugin
public final class DataMenuPlugin implements ITeiPlugin {
   private static volatile Set<ResourceLocation> covered = Set.of();
   private static final Map<String, List<Map<String, String>>> ENTRY_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
   private static final Map<String, List<ItemStack>> STACK_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

   public static boolean covers(ResourceLocation recipeType) {
      return covered.contains(recipeType);
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("data_menus");
   }

   @Override
   public int priority() {
      return 100;
   }

   @Override
   public void prepare(RegistryAccess access) {
      Set<ResourceLocation> types = new HashSet<>();
      for (TeiMenus.Menu m : TeiMenus.all()) {
         if (m.recipeType() != null) {
            types.add(m.recipeType());
         }
      }

      covered = Set.copyOf(types);
   }

   @Override
   public void clear() {
      covered = Set.of();
   }

   @Override
   public void register(TeiRegistry r) {
      ENTRY_CACHE.clear();
      STACK_CACHE.clear();
      try {
         this.registerAll(r);
      } finally {
         ENTRY_CACHE.clear();
         STACK_CACHE.clear();
      }
   }

   private void registerAll(TeiRegistry r) {
      for (TeiMenus.Menu m : TeiMenus.all()) {
         if (!m.definesRecipes()) {
            continue;
         }

         try {
            TeiCategory cat = new TeiCategory(
               m.id(),
               m.title() != null ? m.title() : Component.translatable("tei.category." + m.id().getNamespace() + "." + m.id().getPath().replace('/', '.')),
               m.icon() != null ? m.icon() : new ItemStack(Items.BOOK),
               m.width() != null ? m.width() : 118,
               m.height() != null ? m.height() : 54,
               m.workstations() != null ? m.workstations() : List.of(),
               m.order() != null ? m.order() : 250
            );
            r.addCategory(cat);
            List<SimpleDisplay> out = new ArrayList<>();
            build(r, m, cat, out);
            for (TeiMenus.Menu page : m.pages()) {
               build(r, page, cat, out);
            }

            r.addDisplays(out);
         } catch (Throwable t) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Menu {} failed: {}", m.id(), t.toString());
         }
      }
   }

   private static void build(TeiRegistry r, TeiMenus.Menu m, TeiCategory cat, List<SimpleDisplay> out) {
      {
         {
            if (m.recipeType() != null) {
               fromRecipes(r, m, cat, out);
            }

            for (TeiMenus.Recipe recipe : m.recipes()) {
               Function<String, String> values = values(recipe.id(), null, recipe.values());
               SimpleDisplay.Builder b = SimpleDisplay.builder(cat, recipe.id()).menuOwned().recipeTree(m.recipeTree());
               List<TeiMenus.SlotDef> defs = recipe.layout().isEmpty() ? m.slots() : recipe.layout();
               List<TeiSlot> slots = new ArrayList<>();
               for (int i = 0; i < defs.size(); i++) {
                  TeiMenus.SlotDef def = defs.get(i);
                  JsonElement content = i < recipe.contents().size() ? recipe.contents().get(i) : null;
                  List<ItemStack> stacks = content != null ? TeiMenus.stacks(content) : def.fixed();
                  if (content == null && stacks.isEmpty() && !def.source().startsWith("ingredient:") && !def.source().equals("result")) {
                     stacks = source(def.source(), List.of(), ItemStack.EMPTY, m, values);
                  }

                  for (TeiSlot slot : def.expand(stacks, values)) {
                     if (content != null && content.isJsonObject() && content.getAsJsonObject().has("note")) {
                        slot = slot.withNote(TeiMenus.text(content.getAsJsonObject().get("note"), values));
                     }

                     slots.add(slot);
                  }
               }

               slots.forEach(b::slot);
               int pageWidth = recipe.width() != null ? recipe.width() : m.width() != null ? m.width() : 0;
               List<JsonObject> wrapped = new ArrayList<>(m.decorationJson());
               wrapped.addAll(recipe.decorations());
               int textBottom = TeiMenus.wrappedBottom(wrapped, values, pageWidth);
               Integer height = recipe.height() != null ? recipe.height() : m.height();
               if (textBottom > 0 && (height == null || height < textBottom)) {
                  height = textBottom;
               }

               size(b, m, recipe.width(), height, slots);

               layers(b, m, values);
               layers(b, recipe.background(), recipe.decorations(), recipe.overlay(), recipe.tooltips(), values);
               out.add(b.build());
            }

            if (m.forEach() != null) {
               forEach(m, cat, out, r.registryAccess());
            }
         }
      }
   }

   private static void fromRecipes(TeiRegistry r, TeiMenus.Menu m, TeiCategory cat, List<SimpleDisplay> out) {
      RecipeType<?> type = BuiltInRegistries.RECIPE_TYPE.get(m.recipeType());
      if (type == null || r.recipeManager() == null) {
         return;
      }

      RegistryAccess access = r.registryAccess();
      List<? extends RecipeHolder<?>> holders = r.recipeManager().getAllRecipesFor((RecipeType)type);
      for (RecipeHolder<?> holder : holders) {
         try {
            Recipe<?> recipe = holder.value();
            List<Ingredient> ings = GenericRecipePlugin.ingredients(recipe);
            ItemStack result = GenericRecipePlugin.result(recipe, access);
            if (result.isEmpty()) {
               continue;
            }

            Function<String, String> values = values(holder.id(), recipe, Map.of());
            SimpleDisplay.Builder b = SimpleDisplay.builder(cat, holder.id()).menuOwned().recipeTree(m.recipeTree());
            List<TeiSlot> slots = new ArrayList<>();
            for (TeiMenus.SlotDef def : m.slots()) {
               List<ItemStack> stacks = def.fixed().isEmpty() ? source(def.source(), ings, result, m, values) : def.fixed();
               slots.addAll(def.expand(stacks, values));
            }

            slots.forEach(b::slot);
            size(b, m, null, null, slots);

            layers(b, m, values);
            out.add(b.build());
         } catch (Throwable ignored) {
         }
      }
   }

   private static void forEach(TeiMenus.Menu m, TeiCategory cat, List<SimpleDisplay> out, RegistryAccess access) {
      Map<String, List<String>> rowKeys = new java.util.HashMap<>();
      for (Map<String, String> entry : ENTRY_CACHE.computeIfAbsent(m.forEach(), k -> entries(k, access))) {
         try {
            String key = entry.getOrDefault("key", String.valueOf(out.size())).replace(':', '/');
            ResourceLocation id = m.idPrefix() != null
               ? ResourceLocation.parse(m.idPrefix() + key)
               : ResourceLocation.fromNamespaceAndPath(m.id().getNamespace(), m.id().getPath() + "/" + key);
            Function<String, String> values = values(id, null, entry);
            SimpleDisplay.Builder b = SimpleDisplay.builder(cat, id).menuOwned().recipeTree(m.recipeTree());
            List<TeiSlot> slots = new ArrayList<>();
            for (TeiMenus.SlotDef def : m.slots()) {
               List<ItemStack> stacks = def.fixed().isEmpty() ? source(def.source(), List.of(), ItemStack.EMPTY, m, values) : def.fixed();
               slots.addAll(def.expand(stacks, values));
            }

            slots.forEach(b::slot);
            size(b, m, null, null, slots);
            layers(b, m, values);
            if (m.split() != null) {
               b.rows(rowKeys.computeIfAbsent(TeiMenus.resolve(m.split(), values), DataMenuPlugin::rowKeys));
            }

            out.add(b.build());
         } catch (Throwable ignored) {
         }
      }
   }

   private static List<String> rowKeys(String keys) {
      return List.copyOf(Arrays.stream(keys.split(",")).map(k -> k.trim().replace(':', '/')).toList());
   }

   private static List<Map<String, String>> entries(String source, RegistryAccess access) {
      List<Map<String, String>> out = new ArrayList<>();
      if (source.equals("brewing")) {
         out.addAll(dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin.brewingEntries());
      } else if (source.equals("grindstone_disenchant")) {
         out.addAll(dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin.grindstoneDisenchantEntries(access));
      } else if (java.util.Set.of("stripping", "waxing", "unwaxing", "scraping", "flattening").contains(source)) {
         out.addAll(dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin.blockPairs(source));
      } else if (source.equals("fluids")) {
         out.addAll(dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin.fluidEntries());
      } else if (source.equals("tall_flowers")) {
         out.addAll(dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin.tallFlowerEntries());
      } else if (source.equals("dye_colors")) {
         for (net.minecraft.world.item.DyeColor c : net.minecraft.world.item.DyeColor.values()) {
            out.add(Map.of("key", c.getName(), "color", c.getName()));
         }
      } else if (source.equals("anvil_repair")) {
         out.addAll(dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin.anvilRepairEntries());
      } else if (source.equals("anvil_combine")) {
         out.addAll(dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin.anvilCombineEntries());
      } else if (source.equals("anvil_enchant")) {
         out.addAll(dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin.anvilEnchantEntries(access));
      } else if (source.equals("fuel")) {
         for (net.minecraft.world.item.Item item : BuiltInRegistries.ITEM) {
            int burn;
            try {
               burn = dev.lorp.tei.platform.Services.PLATFORM.burnTime(new ItemStack(item));
            } catch (Throwable t) {
               continue;
            }

            if (burn > 0) {
               String id = BuiltInRegistries.ITEM.getKey(item).toString();
               out.add(Map.of("key", id, "item", id, "burn_time", String.valueOf(burn), "smelts", dev.lorp.tei.client.gui.TeiDraw.number(burn / 200.0)));
            }
         }
      } else if (source.equals("compostables")) {
         for (net.minecraft.world.item.Item item : BuiltInRegistries.ITEM) {
            float chance = dev.lorp.tei.platform.Services.PLATFORM.compostChance(item);
            if (chance > 0.0F) {
               String id = BuiltInRegistries.ITEM.getKey(item).toString();
               out.add(Map.of("key", id, "item", id, "chance", String.valueOf(chance)));
            }
         }
      } else if (source.equals("oxidation")) {
         ((com.google.common.collect.BiMap<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.Block>)net.minecraft.world.level.block.WeatheringCopper.NEXT_BY_BLOCK.get())
            .forEach((from, to) -> {
               if (from.asItem() != Items.AIR && to.asItem() != Items.AIR) {
                  String a = BuiltInRegistries.ITEM.getKey(from.asItem()).toString();
                  out.add(Map.of("key", a, "from", a, "to", BuiltInRegistries.ITEM.getKey(to.asItem()).toString()));
               }
            });
      } else if (source.equals("structures")) {
         out.addAll(WorldEntries.structures());
      } else if (source.equals("biomes")) {
         out.addAll(WorldEntries.biomes(access));
      } else if (source.startsWith("#")) {
         for (ItemStack st : TeiMenus.stacks(new JsonPrimitive(source))) {
            String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
            out.add(Map.of("key", id, "item", id));
         }
      } else {
         TrulyEnoughItems.LOGGER.warn("[TEI] Unknown for_each source {}", source);
      }

      return out;
   }

   private static void size(SimpleDisplay.Builder b, TeiMenus.Menu m, Integer width, Integer height, List<TeiSlot> slots) {
      int w = 0;
      int h = 0;
      for (TeiSlot s : slots) {
         int size = s.large() ? 26 : 18;
         w = Math.max(w, s.x() + size);
         h = Math.max(h, s.y() + size);
      }

      int fw = width != null ? width : m.width() != null ? m.width() : w;
      int fh = height != null ? height : m.height() != null ? m.height() : h;
      if (fw > 0 && fh > 0) {
         b.size(fw, fh);
      }
   }

   private static void layers(SimpleDisplay.Builder b, TeiMenus.Menu m, Function<String, String> values) {
      if (!m.staticLayers()) {
         layers(b, m.backgroundJson(), m.decorationJson(), m.overlayJson(), m.tooltipJson(), values);
         return;
      }

      List<TeiMenus.Decoration> background = m.background();
      List<TeiMenus.Decoration> decorations = m.decorations();
      List<TeiMenus.Decoration> overlay = m.overlay();
      if (!background.isEmpty()) {
         b.background((g, x, y) -> TeiMenus.drawAll(background, g, net.minecraft.client.Minecraft.getInstance().font, x, y));
      }

      if (!decorations.isEmpty()) {
         b.decorate((g, font, x, y, mx, my, tick) -> TeiMenus.drawAll(decorations, g, font, x, y));
      }

      if (!overlay.isEmpty()) {
         b.overlay((g, font, x, y) -> TeiMenus.drawAll(overlay, g, font, x, y));
      }

      for (TeiMenus.Tooltip t : m.tooltips()) {
         if (t.shiftLines() != null) {
            b.tooltip(t.x(), t.y(), t.w(), t.h(), t.lines(), t.shiftLines());
         } else {
            b.tooltip(t.x(), t.y(), t.w(), t.h(), t.lines());
         }
      }
   }

   private static void layers(
      SimpleDisplay.Builder b, List<JsonObject> background, List<JsonObject> decorations, List<JsonObject> overlay, List<JsonObject> tooltips, Function<String, String> values
   ) {
      if (!background.isEmpty()) {
         List<TeiMenus.Decoration> list = TeiMenus.decorations(background, values);
         b.background((g, x, y) -> TeiMenus.drawAll(list, g, net.minecraft.client.Minecraft.getInstance().font, x, y));
      }

      if (!decorations.isEmpty()) {
         List<TeiMenus.Decoration> list = TeiMenus.decorations(decorations, values);
         b.decorate((g, font, x, y, mx, my, tick) -> TeiMenus.drawAll(list, g, font, x, y));
      }

      if (!overlay.isEmpty()) {
         List<TeiMenus.Decoration> list = TeiMenus.decorations(overlay, values);
         b.overlay((g, font, x, y) -> TeiMenus.drawAll(list, g, font, x, y));
      }

      for (TeiMenus.Tooltip t : TeiMenus.tooltips(tooltips, values)) {
         if (t.shiftLines() != null) {
            b.tooltip(t.x(), t.y(), t.w(), t.h(), t.lines(), t.shiftLines());
         } else {
            b.tooltip(t.x(), t.y(), t.w(), t.h(), t.lines());
         }
      }
   }

   private static Function<String, String> values(ResourceLocation id, Recipe<?> recipe, Map<String, String> given) {
      return key -> {
         String name = key;
         String format = null;
         int colon = key.lastIndexOf(':');
         if (colon > 0 && (key.endsWith(":seconds") || key.endsWith(":percent") || key.endsWith(":int") || key.endsWith(":ms") || key.endsWith(":sec"))) {
            name = key.substring(0, colon);
            format = key.substring(colon + 1);
         }

         String raw;
         if (name.equals("id")) {
            raw = id.toString();
         } else if (recipe instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe c && name.equals("cooking_time")) {
            raw = String.valueOf(c.getCookingTime());
         } else if (recipe instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe c && name.equals("experience")) {
            raw = dev.lorp.tei.client.gui.TeiDraw.number(c.getExperience());
         } else if (given.containsKey(name)) {
            raw = given.get(name);
         } else if (name.startsWith("field:") && recipe != null) {
            raw = field(recipe, name.substring(6));
         } else if (recipe != null && (raw = recipeValue(recipe, name)) != null) {
         } else {
            return null;
         }

         return raw == null ? null : format(raw, format);
      };
   }

   private static String format(String raw, String format) {
      if (format == null) {
         return raw;
      }

      try {
         double d = Double.parseDouble(raw);
         return switch (format) {
            case "seconds" -> {
               double s = d / 20.0;
               yield (s == Math.floor(s) ? String.valueOf((long)s) : String.format(Locale.ROOT, "%.1f", s)) + "s";
            }
            case "percent" -> String.format(Locale.ROOT, "%.0f%%", d * 100.0);
            case "int" -> String.valueOf((long)d);
            case "ms" -> String.valueOf((long)(d * 50.0));
            case "sec" -> dev.lorp.tei.client.gui.TeiDraw.number(d / 20.0);
            default -> raw;
         };
      } catch (NumberFormatException e) {
         return raw;
      }
   }

   @Nullable
   private static String recipeValue(Recipe<?> recipe, String name) {
      String camel = camel(name);
      String v = field(recipe, name);
      if (v == null && !camel.equals(name)) {
         v = field(recipe, camel);
      }

      if (v == null) {
         String cap = Character.toUpperCase(camel.charAt(0)) + camel.substring(1);
         for (String m : new String[]{camel, "get" + cap}) {
            try {
               java.lang.reflect.Method method = recipe.getClass().getMethod(m);
               if (method.getParameterCount() == 0 && method.getReturnType() != void.class) {
                  Object o = method.invoke(recipe);
                  if (o != null) {
                     v = String.valueOf(o);
                     break;
                  }
               }
            } catch (Throwable ignored) {
            }
         }
      }

      if (v == null) {
         return null;
      }

      try {
         return dev.lorp.tei.client.gui.TeiDraw.number(Double.parseDouble(v));
      } catch (NumberFormatException e) {
         return v;
      }
   }

   private static String camel(String name) {
      StringBuilder b = new StringBuilder();
      boolean up = false;
      for (char c : name.toCharArray()) {
         if (c == '_') {
            up = true;
         } else {
            b.append(up ? Character.toUpperCase(c) : c);
            up = false;
         }
      }

      return b.toString();
   }

   private static String field(Object o, String path) {
      Object cur = o;
      for (String part : path.split("\\.")) {
         if (cur == null) {
            return null;
         }

         Field found = null;
         for (Class<?> c = cur.getClass(); c != null && found == null; c = c.getSuperclass()) {
            try {
               found = c.getDeclaredField(part);
            } catch (NoSuchFieldException ignored) {
            }
         }

         if (found == null) {
            return null;
         }

         try {
            found.setAccessible(true);
            cur = found.get(cur);
         } catch (Exception e) {
            return null;
         }
      }

      return cur == null ? null : String.valueOf(cur);
   }

   private static List<ItemStack> source(String source, List<Ingredient> ings, ItemStack result, TeiMenus.Menu m, Function<String, String> values) {
      if (source.equals("result")) {
         return result.isEmpty() ? List.of() : List.of(result);
      }

      if (source.equals("workstation")) {
         return m.workstations() != null ? m.workstations() : List.of();
      }

      if (source.startsWith("ingredient:")) {
         try {
            int i = Integer.parseInt(source.substring("ingredient:".length()));
            return i >= 0 && i < ings.size() ? dev.lorp.tei.plugin.vanilla.VanillaPlugin.stacks(ings.get(i)) : List.of();
         } catch (NumberFormatException ignored) {
            return List.of();
         }
      }

      if (source.equals("none")) {
         return List.of();
      }

      String whole = source.startsWith("{") && source.indexOf('}') == source.length() - 1 ? values.apply(source.substring(1, source.length() - 1)) : null;
      String resolved = whole != null ? whole : TeiMenus.resolve(source, values).trim();
      if (resolved.startsWith("[") || resolved.startsWith("{")) {
         try {
            List<ItemStack> known = STACK_CACHE.get(resolved);
            if (known == null) {
               known = List.copyOf(TeiMenus.stacks(com.google.gson.JsonParser.parseString(resolved)));
               STACK_CACHE.put(resolved, known);
            }

            return known;
         } catch (Exception ignored) {
         }
      }

      return TeiMenus.stacks(new JsonPrimitive(resolved));
   }
}
