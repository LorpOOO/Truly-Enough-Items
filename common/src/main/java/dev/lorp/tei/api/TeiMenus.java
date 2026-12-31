package dev.lorp.tei.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.plugin.external.CatalogFluids;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "BooleanMethodIsAlwaysInverted", "ConstantValue", "MathClampMigration", "NonAtomicOperationOnVolatileField"
})
public final class TeiMenus {
   private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}\"]+)}");
   private static volatile Map<ResourceLocation, TeiMenus.Menu> menus = Map.of();
   private static volatile int version;
   public static Runnable onReload = () -> {
   };

   private TeiMenus() {
   }

   public static int version() {
      return version;
   }

   @Nullable
   public static TeiMenus.Menu get(ResourceLocation category) {
      Map<ResourceLocation, TeiMenus.Menu> m = menus;
      return m.isEmpty() ? null : m.get(category);
   }

   public static boolean replaced(TeiCategory category) {
      TeiMenus.Menu m = get(category.id());
      return m != null && m.replace();
   }

   public static boolean takesOver(ResourceLocation category) {
      TeiMenus.Menu m = get(category);
      return m != null && m.replace() && m.definesRecipes();
   }

   public static List<TeiMenus.Menu> all() {
      return List.copyOf(menus.values());
   }

   public static void receive(List<String> files) {
      Map<ResourceLocation, JsonObject> merged = new LinkedHashMap<>();
      List<JsonObject> adds = new ArrayList<>();
      Map<ResourceLocation, String> multiblocks = new LinkedHashMap<>();
      for (String json : files) {
         try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (GsonHelper.getAsString(o, "_kind", "").equals(dev.lorp.tei.menu.MenuNetwork.MULTIBLOCK)) {
               multiblocks.put(ResourceLocation.parse(GsonHelper.getAsString(o, "_id")), json);
               continue;
            }

            for (JsonObject one : perCategory(o)) {
               ResourceLocation cid = ResourceLocation.parse(GsonHelper.getAsString(one, "category"));
               if (GsonHelper.getAsBoolean(one, "add", false)) {
                  adds.add(one);
               } else {
                  merged.put(cid, one);
               }
            }
         } catch (Exception ex) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not read menu: {}", ex.toString());
         }
      }

      for (JsonObject a : adds) {
         ResourceLocation cid = ResourceLocation.parse(GsonHelper.getAsString(a, "category"));
         JsonObject base = merged.get(cid);
         if (base == null) {
            merged.put(cid, a);
            continue;
         }

         for (String key : new String[]{"recipes", "info", "pages", "workstations"}) {
            if (a.has(key)) {
               JsonArray into = base.has(key) && base.get(key).isJsonArray() ? base.getAsJsonArray(key) : new JsonArray();
               JsonElement add = a.get(key);
               if (add.isJsonArray()) {
                  into.addAll(add.getAsJsonArray());
               } else {
                  into.add(add);
               }

               base.add(key, into);
            }
         }
      }

      Map<ResourceLocation, TeiMenus.Menu> out = new LinkedHashMap<>();
      for (Map.Entry<ResourceLocation, JsonObject> e : merged.entrySet()) {
         try {
            TeiMenus.Menu m = parse(e.getKey(), e.getValue());
            out.put(m.id, m);
         } catch (Exception ex) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not read menu {}: {}", e.getKey(), ex.toString());
         }
      }

      menus = Map.copyOf(out);
      dev.lorp.tei.plugin.multiblock.MultiblockData.receive(multiblocks);
      version++;
      TrulyEnoughItems.LOGGER.info("[TEI] Received {} recipe menu(s)", out.size());
      onReload.run();
   }

   private static List<JsonObject> perCategory(JsonObject o) {
      if (!GsonHelper.isArrayNode(o, "category")) {
         return List.of(o);
      }

      List<JsonObject> out = new ArrayList<>();
      for (JsonElement id : o.getAsJsonArray("category")) {
         JsonObject one = o.deepCopy();
         one.add("category", id);
         out.add(one);
      }

      return out;
   }

   public static void clear() {
      dev.lorp.tei.plugin.multiblock.MultiblockData.receive(Map.of());
      if (!menus.isEmpty()) {
         menus = Map.of();
         version++;
      }
   }

   public static List<TeiSlot> place(TeiMenus.Menu menu, List<TeiSlot> slots) {
      if (menu.positions.isEmpty() && menu.removed.isEmpty() && menu.added.isEmpty()) {
         return slots;
      }

      List<TeiSlot> out = new ArrayList<>(slots.size() + menu.added.size());
      for (int i = 0; i < slots.size(); i++) {
         if (menu.removed.contains(i)) {
            continue;
         }

         TeiSlot s = slots.get(i);
         if (i < menu.positions.size() && menu.positions.get(i) != null) {
            int[] p = menu.positions.get(i);
            out.add(new TeiSlot(p[0], p[1], s.stacks(), s.role(), s.large(), s.amount(), s.note(), s.drawBack()));
         } else {
            out.add(s);
         }
      }

      for (TeiMenus.SlotDef def : menu.added) {
         out.addAll(def.expand(def.fixed, null));
      }

      return List.copyOf(out);
   }

   public static void drawAll(List<TeiMenus.Decoration> list, GuiGraphics g, Font font, int x, int y) {
      for (TeiMenus.Decoration d : list) {
         try {
            d.draw(g, font, x, y);
         } catch (Throwable ignored) {
         }
      }
   }

   public static List<Component> tooltipAt(List<TeiMenus.Tooltip> list, int relX, int relY) {
      for (TeiMenus.Tooltip t : list) {
         if (relX >= t.x && relX < t.x + t.w && relY >= t.y && relY < t.y + t.h) {
            return t.shown();
         }
      }

      return List.of();
   }

   public static List<ItemStack> stacks(@Nullable JsonElement el) {
      List<ItemStack> out = new ArrayList<>();
      if (el == null || el.isJsonNull()) {
         return out;
      }

      if (el.isJsonArray()) {
         for (JsonElement e : el.getAsJsonArray()) {
            out.addAll(stacks(e));
         }

         return out;
      }

      if (el.isJsonPrimitive()) {
         String s = el.getAsString().trim();
         int count = 1;
         int space = s.indexOf(' ');
         if (space > 0) {
            try {
               count = Integer.parseInt(s.substring(space + 1).trim());
            } catch (NumberFormatException ignored) {
            }

            s = s.substring(0, space);
         }

         addString(out, s, count);
         return out;
      }

      JsonObject o = el.getAsJsonObject();
      int count = GsonHelper.getAsInt(o, "count", 1);
      if (o.has("stacks")) {
         out.addAll(stacks(o.get("stacks")));
      } else if (o.has("item")) {
         List<ItemStack> made = new ArrayList<>();
         addString(made, GsonHelper.getAsString(o, "item"), count);
         for (ItemStack st : made) {
            out.add(modify(st, o));
         }
      } else if (o.has("tag")) {
         addString(out, "#" + GsonHelper.getAsString(o, "tag"), count);
      } else if (o.has("fluid")) {
         addString(out, "fluid:" + GsonHelper.getAsString(o, "fluid"), count);
      }

      return out;
   }

   private static ItemStack modify(ItemStack st, JsonObject o) {
      if (o.has("damage") && st.isDamageableItem()) {
         double d = GsonHelper.getAsDouble(o, "damage");
         st.setDamageValue(d < 1.0 ? (int)(st.getMaxDamage() * d) : (int)d);
      }

      if (o.has("potion")) {
         ResourceLocation pid = ResourceLocation.tryParse(GsonHelper.getAsString(o, "potion"));
         if (pid != null) {
            BuiltInRegistries.POTION.getHolder(pid).ifPresent(h -> st.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(h)));
         }
      }

      if (o.has("dyed")) {
         String d = GsonHelper.getAsString(o, "dyed");
         net.minecraft.world.item.DyeColor dye = net.minecraft.world.item.DyeColor.byName(d, null);
         int rgb = dye != null ? dye.getTextureDiffuseColor() & 0xFFFFFF : (int)Long.parseLong(d.replace("#", ""), 16);
         st.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(rgb, true));
      }

      if (o.has("name")) {
         st.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, text(o.get("name")));
      }

      net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
      if (level != null && (o.has("enchantments") || o.has("stored_enchantments"))) {
         var registry = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
         if (o.has("enchantments")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("enchantments").entrySet()) {
               registry.getHolder(ResourceLocation.parse(e.getKey())).ifPresent(h -> st.enchant(h, e.getValue().getAsInt()));
            }
         }

         if (o.has("stored_enchantments")) {
            net.minecraft.world.item.enchantment.ItemEnchantments.Mutable m = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
               st.getOrDefault(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY)
            );
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("stored_enchantments").entrySet()) {
               registry.getHolder(ResourceLocation.parse(e.getKey())).ifPresent(h -> m.set(h, e.getValue().getAsInt()));
            }

            st.set(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, m.toImmutable());
         }
      }

      return st;
   }

   private static void addString(List<ItemStack> out, String s, int count) {
      if (s.startsWith("#block:")) {
         ResourceLocation tag = ResourceLocation.tryParse(s.substring(7));
         if (tag != null) {
            for (Holder<net.minecraft.world.level.block.Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, tag))) {
               ItemStack st = new ItemStack(h.value().asItem(), count);
               if (!st.isEmpty()) {
                  out.add(st);
               }
            }
         }
      } else if (s.startsWith("effect:")) {
         ResourceLocation id = ResourceLocation.tryParse(s.substring(7));
         if (id != null) {
            BuiltInRegistries.MOB_EFFECT.getHolder(id).ifPresent(h -> out.add(dev.lorp.tei.client.effect.EffectIngredients.stack(h)));
         }
      } else if (s.startsWith("#")) {
         ResourceLocation tag = ResourceLocation.tryParse(s.startsWith("#item:") ? s.substring(6) : s.substring(1));
         if (tag != null) {
            TagKey<Item> key = TagKey.create(Registries.ITEM, tag);
            for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(key)) {
               out.add(new ItemStack(h, count));
            }

            dev.lorp.tei.client.TagTooltip.remember(out, key);
         }
      } else if (s.startsWith("fluid:")) {
         Fluid f = fluid(s.substring(6));
         if (f != null) {
            ItemStack st = FluidIngredients.stack(f);
            if (!st.isEmpty()) {
               out.add(st);
            }
         }
      } else {
         ResourceLocation id = ResourceLocation.tryParse(s.startsWith("item:") ? s.substring(5) : s);
         if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) {
               out.add(new ItemStack(item, count));
            }
         }
      }
   }

   @Nullable
   private static Fluid fluid(String id) {
      ResourceLocation rl = ResourceLocation.tryParse(id);
      return rl != null && BuiltInRegistries.FLUID.containsKey(rl) ? BuiltInRegistries.FLUID.get(rl) : null;
   }

   public static boolean hasPlaceholders(List<JsonObject> list) {
      for (JsonObject o : list) {
         if (PLACEHOLDER.matcher(o.toString()).find()) {
            return true;
         }
      }

      return false;
   }

   public static String resolve(String s, @Nullable Function<String, String> values) {
      if (values == null || s.indexOf('{') < 0) {
         return s;
      }

      Matcher m = PLACEHOLDER.matcher(s);
      StringBuilder sb = new StringBuilder();
      while (m.find()) {
         String v = values.apply(m.group(1));
         m.appendReplacement(sb, Matcher.quoteReplacement(v != null ? v : m.group(0)));
      }

      m.appendTail(sb);
      return sb.toString();
   }

   public static Component text(JsonElement el) {
      return text(el, null);
   }

   public static Component text(JsonElement el, @Nullable Function<String, String> values) {
      if (el.isJsonObject()) {
         JsonObject o = el.getAsJsonObject();
         if (o.has("translate")) {
            List<Object> args = new ArrayList<>();
            for (JsonElement a : GsonHelper.getAsJsonArray(o, "with", new JsonArray())) {
               args.add(a.isJsonPrimitive() ? resolve(a.getAsString(), values) : text(a, values));
            }

            return Component.translatable(GsonHelper.getAsString(o, "translate"), args.toArray());
         }

         return Component.literal(resolve(GsonHelper.getAsString(o, "text", ""), values));
      }

      String s = resolve(el.getAsString(), values);
      return s.contains(" ") || !s.contains(".") ? Component.literal(s) : Component.translatable(s);
   }

   private static double number(JsonObject o, String key, double def, @Nullable Function<String, String> values) {
      if (!o.has(key)) {
         return def;
      }

      JsonElement e = o.get(key);
      try {
         return e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : Double.parseDouble(resolve(e.getAsString(), values).trim());
      } catch (Exception ex) {
         return def;
      }
   }

   private static int color(JsonObject o, String key, int def) {
      if (!o.has(key)) {
         return def;
      }

      String s = GsonHelper.getAsString(o, key).replace("#", "");
      long v = Long.parseLong(s, 16);
      return (int)(s.length() <= 6 ? v | 0xFF000000L : v);
   }

   static TeiMenus.Menu parse(ResourceLocation id, JsonObject o) {
      ResourceLocation cid = ResourceLocation.parse(GsonHelper.getAsString(o, "category", id.toString()));
      Component title = o.has("title") ? text(o.get("title")) : null;
      ItemStack icon = null;
      TeiMenus.IconSprite sprite = o.has("icon") && o.get("icon").isJsonObject() && o.getAsJsonObject("icon").has("texture")
         ? TeiMenus.IconSprite.parse(o.getAsJsonObject("icon"))
         : null;
      if (o.has("icon") && sprite == null) {
         List<ItemStack> l = stacks(o.get("icon"));
         icon = l.isEmpty() ? null : l.getFirst();
      }

      List<int[]> positions = new ArrayList<>();
      List<TeiMenus.SlotDef> slots = new ArrayList<>();
      for (JsonElement e : GsonHelper.getAsJsonArray(o, "slots", new JsonArray())) {
         if (e.isJsonNull()) {
            positions.add(null);
            continue;
         }

         TeiMenus.SlotDef def = TeiMenus.SlotDef.parse(e.getAsJsonObject(), slots.size());
         positions.add(new int[]{def.x, def.y});
         slots.add(def);
      }

      Set<Integer> removed = new HashSet<>();
      for (JsonElement e : GsonHelper.getAsJsonArray(o, "remove_slots", new JsonArray())) {
         removed.add(e.getAsInt());
      }

      List<TeiMenus.SlotDef> added = new ArrayList<>();
      for (JsonElement e : GsonHelper.getAsJsonArray(o, "add_slots", new JsonArray())) {
         added.add(TeiMenus.SlotDef.parse(e.getAsJsonObject(), -1));
      }

      List<TeiMenus.Recipe> recipes = new ArrayList<>();
      int n = 0;
      for (JsonElement e : GsonHelper.getAsJsonArray(o, "recipes", new JsonArray())) {
         JsonObject r = e.getAsJsonObject();
         List<JsonElement> contents = new ArrayList<>();
         for (JsonElement c : GsonHelper.getAsJsonArray(r, "slots", new JsonArray())) {
            contents.add(c);
         }

         Map<String, String> vals = new LinkedHashMap<>();
         if (r.has("values")) {
            for (Map.Entry<String, JsonElement> v : r.getAsJsonObject("values").entrySet()) {
               vals.put(v.getKey(), v.getValue().getAsString());
            }
         }

         ResourceLocation rid = r.has("id")
            ? ResourceLocation.parse(GsonHelper.getAsString(r, "id"))
            : ResourceLocation.fromNamespaceAndPath(cid.getNamespace(), cid.getPath() + "/" + n);
         List<TeiMenus.SlotDef> layout = new ArrayList<>();
         for (JsonElement le : GsonHelper.getAsJsonArray(r, "layout", new JsonArray())) {
            layout.add(TeiMenus.SlotDef.parse(le.getAsJsonObject(), layout.size()));
         }

         recipes.add(
            new TeiMenus.Recipe(
               rid,
               contents,
               vals,
               List.copyOf(layout),
               r.has("width") ? GsonHelper.getAsInt(r, "width") : null,
               r.has("height") ? GsonHelper.getAsInt(r, "height") : null,
               layers(r, "background"),
               layers(r, "decorations"),
               layers(r, "overlay"),
               layers(r, "tooltips")
            )
         );
         n++;
      }

      int infoWidth = GsonHelper.getAsInt(o, "width", 160);
      for (JsonElement e : GsonHelper.getAsJsonArray(o, "info", new JsonArray())) {
         JsonObject r = e.getAsJsonObject();
         List<JsonElement> items = new ArrayList<>();
         if (r.has("items")) {
            JsonElement it = r.get("items");
            if (it.isJsonArray()) {
               it.getAsJsonArray().forEach(items::add);
            } else {
               items.add(it);
            }
         }

         int cols = Math.max(1, infoWidth / 18);
         int rows = items.isEmpty() ? 0 : (items.size() + cols - 1) / cols;
         List<TeiMenus.SlotDef> layout = new ArrayList<>();
         for (int i = 0; i < items.size(); i++) {
            JsonObject sd = new JsonObject();
            sd.addProperty("x", (i % cols) * 18);
            sd.addProperty("y", (i / cols) * 18);
            sd.addProperty("role", GsonHelper.getAsString(r, "role", "output"));
            sd.add("stacks", items.get(i));
            layout.add(TeiMenus.SlotDef.parse(sd, layout.size()));
         }

         JsonObject deco = new JsonObject();
         deco.addProperty("type", "text");
         deco.addProperty("x", 0);
         deco.addProperty("y", rows * 18 + (rows > 0 ? 4 : 0));
         deco.addProperty("wrap", true);
         deco.addProperty("max_width", infoWidth);
         JsonArray paras = new JsonArray();
         JsonElement t = r.get("text");
         if (t != null && t.isJsonArray()) {
            t.getAsJsonArray().forEach(paras::add);
         } else if (t != null) {
            paras.add(t);
         }

         deco.add("paragraphs", paras);
         if (r.has("color")) {
            deco.add("color", r.get("color"));
         }

         List<JsonObject> decos = new ArrayList<>(layers(r, "decorations"));
         decos.addFirst(deco);
         Map<String, String> vals = new LinkedHashMap<>();
         if (r.has("values")) {
            for (Map.Entry<String, JsonElement> v : r.getAsJsonObject("values").entrySet()) {
               vals.put(v.getKey(), v.getValue().getAsString());
            }
         }

         ResourceLocation rid = r.has("id")
            ? ResourceLocation.parse(GsonHelper.getAsString(r, "id"))
            : ResourceLocation.fromNamespaceAndPath(cid.getNamespace(), cid.getPath() + "/" + n);
         recipes.add(
            new TeiMenus.Recipe(
               rid, List.of(), vals, List.copyOf(layout), infoWidth, r.has("height") ? GsonHelper.getAsInt(r, "height") : null,
               layers(r, "background"), decos, layers(r, "overlay"), layers(r, "tooltips")
            )
         );
         n++;
      }

      List<TeiMenus.ClickArea> areas = new ArrayList<>();
      for (JsonElement e : GsonHelper.getAsJsonArray(o, "click_areas", new JsonArray())) {
         JsonObject a = e.getAsJsonObject();
         areas.add(
            new TeiMenus.ClickArea(
               GsonHelper.getAsString(a, "screen"),
               GsonHelper.getAsInt(a, "x"),
               GsonHelper.getAsInt(a, "y"),
               GsonHelper.getAsInt(a, "width", 22),
               GsonHelper.getAsInt(a, "height", 15)
            )
         );
      }

      TeiMenus.Menu menu = new TeiMenus.Menu(
         cid,
         GsonHelper.getAsBoolean(o, "replace", false),
         List.copyOf(areas),
         title,
         icon,
         o.has("width") ? GsonHelper.getAsInt(o, "width") : null,
         o.has("height") ? GsonHelper.getAsInt(o, "height") : null,
         o.has("order") ? GsonHelper.getAsInt(o, "order") : null,
         o.has("workstations") ? stacks(o.get("workstations")) : null,
         positions,
         slots,
         removed,
         added,
         layers(o, "background"),
         layers(o, "decorations"),
         layers(o, "overlay"),
         layers(o, "tooltips"),
         GsonHelper.getAsBoolean(o, "replace_decorations", false),
         o.has("recipe_type") ? ResourceLocation.parse(GsonHelper.getAsString(o, "recipe_type")) : null,
         recipes,
         o.has("for_each") ? GsonHelper.getAsString(o, "for_each") : null,
         GsonHelper.getAsBoolean(o, "recipe_tree", true),
         o.has("id_prefix") ? GsonHelper.getAsString(o, "id_prefix") : null,
         pages(cid, o),
         o.has("last") ? GsonHelper.getAsBoolean(o, "last") : null,
         GsonHelper.getAsBoolean(o, "alternative_inputs", false),
         GsonHelper.getAsBoolean(o, "input_count_is_output", false),
         tools(o)
      );
      menu.iconSprite = sprite;
      menu.panelColor = color(o, "panel_color", 0);
      menu.catalysts = o.has("catalysts") ? dev.lorp.tei.core.Reuse.Catalyst.parse(GsonHelper.getAsString(o, "catalysts")) : null;
      menu.split = o.has("split") ? GsonHelper.getAsString(o, "split") : null;
      return menu;
   }

   public record IconSprite(ResourceLocation texture, int u, int v, int width, int height, float scale, int textureWidth, int textureHeight) {
      static TeiMenus.IconSprite parse(JsonObject o) {
         return new TeiMenus.IconSprite(
            ResourceLocation.parse(GsonHelper.getAsString(o, "texture")),
            GsonHelper.getAsInt(o, "u", 0),
            GsonHelper.getAsInt(o, "v", 0),
            GsonHelper.getAsInt(o, "width", 16),
            GsonHelper.getAsInt(o, "height", 16),
            GsonHelper.getAsFloat(o, "scale", 1.0F),
            GsonHelper.getAsInt(o, "texture_width", 256),
            GsonHelper.getAsInt(o, "texture_height", 256)
         );
      }

      public void draw(net.minecraft.client.gui.GuiGraphics g, int x, int y) {
         g.pose().pushPose();
         g.pose().translate(x + (16.0F - this.width * this.scale) / 2.0F, y + (16.0F - this.height * this.scale) / 2.0F, 0.0F);
         g.pose().scale(this.scale, this.scale, 1.0F);
         g.blit(this.texture, 0, 0, (float)this.u, (float)this.v, this.width, this.height, this.textureWidth, this.textureHeight);
         g.pose().popPose();
      }
   }

   private static Map<Integer, Integer> tools(JsonObject o) {
      Map<Integer, Integer> out = new LinkedHashMap<>();
      for (JsonElement e : GsonHelper.getAsJsonArray(o, "tools", new JsonArray())) {
         JsonObject t = e.getAsJsonObject();
         out.put(GsonHelper.getAsInt(t, "input"), Math.max(0, GsonHelper.getAsInt(t, "wear", 1)));
      }

      return Map.copyOf(out);
   }

   private static List<TeiMenus.Menu> pages(ResourceLocation cid, JsonObject o) {
      List<TeiMenus.Menu> out = new ArrayList<>();
      for (JsonElement e : GsonHelper.getAsJsonArray(o, "pages", new JsonArray())) {
         JsonObject p = e.getAsJsonObject().deepCopy();
         p.addProperty("category", cid.toString());
         for (String inherit : new String[]{"recipe_tree", "alternative_inputs", "input_count_is_output", "tools", "width", "height", "slots", "background", "decorations", "overlay", "tooltips"}) {
            if (!p.has(inherit) && o.has(inherit)) {
               p.add(inherit, o.get(inherit));
            }
         }

         out.add(parse(cid, p));
      }

      return out;
   }

   private static List<JsonObject> layers(JsonObject o, String key) {
      List<JsonObject> out = new ArrayList<>();
      for (JsonElement e : GsonHelper.getAsJsonArray(o, key, new JsonArray())) {
         if (e.isJsonObject()) {
            out.add(e.getAsJsonObject());
         }
      }

      return List.copyOf(out);
   }

   private static List<Component> paragraphs(JsonObject o, @Nullable Function<String, String> values) {
      List<Component> out = new ArrayList<>();
      if (o.has("paragraphs")) {
         for (JsonElement e : GsonHelper.getAsJsonArray(o, "paragraphs")) {
            out.add(text(e, values));
         }
      }

      if (o.has("text")) {
         out.addFirst(text(o.get("text"), values));
      }

      return out;
   }

   private static List<net.minecraft.util.FormattedCharSequence> wrapLines(Font f, List<Component> paras, int maxWidth, float scale) {
      List<net.minecraft.util.FormattedCharSequence> out = new ArrayList<>();
      int w = maxWidth > 0 ? Math.max(1, (int)(maxWidth / scale)) : Integer.MAX_VALUE;
      for (int i = 0; i < paras.size(); i++) {
         if (i > 0) {
            out.add(net.minecraft.util.FormattedCharSequence.EMPTY);
         }

         out.addAll(f.split(paras.get(i), w));
      }

      return out;
   }

   private static float lineHeight(Font f, JsonObject o, float scale) {
      return o.has("line_height") ? GsonHelper.getAsFloat(o, "line_height") : (f.lineHeight + 1) * scale;
   }

   public static int wrappedBottom(List<JsonObject> list, @Nullable Function<String, String> values, int pageWidth) {
      Font f;
      try {
         f = net.minecraft.client.Minecraft.getInstance().font;
      } catch (Throwable t) {
         return 0;
      }

      if (f == null) {
         return 0;
      }

      int bottom = 0;
      for (JsonObject o : list) {
         try {
            if (!GsonHelper.getAsString(o, "type", "").equals("text") || !(GsonHelper.getAsBoolean(o, "wrap", false) || o.has("paragraphs"))) {
               continue;
            }

            int x = (int)number(o, "x", 0, values);
            int y = (int)number(o, "y", 0, values);
            float scale = (float)number(o, "scale", 1.0, values);
            int maxWidth = (int)number(o, "max_width", 0, values);
            if (maxWidth <= 0 && pageWidth > 0) {
               maxWidth = pageWidth - x;
               o.addProperty("max_width", maxWidth);
            }

            int lines = wrapLines(f, paragraphs(o, values), maxWidth, scale).size();
            bottom = Math.max(bottom, y + (int)Math.ceil(lines * lineHeight(f, o, scale)) - 1);
         } catch (Exception ignored) {
         }
      }

      return bottom;
   }

   public static List<TeiMenus.Decoration> decorations(List<JsonObject> list, @Nullable Function<String, String> values) {
      List<TeiMenus.Decoration> out = new ArrayList<>();
      for (JsonObject o : list) {
         try {
            TeiMenus.Decoration d = decoration(o, values);
            if (d != null) {
               out.add(d);
            }
         } catch (Exception ex) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Bad menu element {}: {}", o, ex.toString());
         }
      }

      return List.copyOf(out);
   }

   public static List<TeiMenus.Tooltip> tooltips(List<JsonObject> list, @Nullable Function<String, String> values) {
      List<TeiMenus.Tooltip> out = new ArrayList<>();
      for (JsonObject o : list) {
         List<Component> lines = new ArrayList<>();
         JsonElement t = o.get("lines");
         if (t != null && t.isJsonArray()) {
            for (JsonElement l : t.getAsJsonArray()) {
               lines.add(text(l, values));
            }
         } else if (o.has("text")) {
            lines.add(text(o.get("text"), values));
         }

         List<Component> shift = null;
         if (o.has("list")) {
            List<Component> names = listNames(resolve(GsonHelper.getAsString(o, "list"), values), GsonHelper.getAsString(o, "list_kind", "text"));
            ChatFormatting style = ChatFormatting.getByName(GsonHelper.getAsString(o, "list_color", "gray"));
            if (style == null) {
               style = ChatFormatting.GRAY;
            }

            int limit = Math.max(1, GsonHelper.getAsInt(o, "list_limit", 30));
            shift = new ArrayList<>(lines);
            dev.lorp.tei.client.LongList.append(lines, names, limit, style, false);
            dev.lorp.tei.client.LongList.append(shift, names, limit, style, true);
            if (names.size() <= limit) {
               shift = null;
            }
         }

         out.add(new TeiMenus.Tooltip(
            GsonHelper.getAsInt(o, "x", 0), GsonHelper.getAsInt(o, "y", 0), GsonHelper.getAsInt(o, "width", 18), GsonHelper.getAsInt(o, "height", 18), List.copyOf(lines),
            shift == null ? null : List.copyOf(shift)
         ));
      }

      return List.copyOf(out);
   }

   private static List<Component> listNames(String raw, String kind) {
      List<String> entries = new ArrayList<>();
      String t = raw.trim();
      if (t.startsWith("[")) {
         try {
            for (JsonElement e : com.google.gson.JsonParser.parseString(t).getAsJsonArray()) {
               entries.add(e.getAsString());
            }
         } catch (Exception ignored) {
         }
      } else if (!t.isEmpty()) {
         for (String part : t.split(",")) {
            if (!part.isBlank()) {
               entries.add(part.trim());
            }
         }
      }

      List<Component> out = new ArrayList<>(entries.size());
      for (String s : entries) {
         out.add(listName(s, kind));
      }

      return out;
   }

   private static Component listName(String s, String kind) {
      ResourceLocation id = ResourceLocation.tryParse(s);
      if (id == null) {
         return Component.literal(s);
      }

      String pretty = dev.lorp.tei.plugin.structure.StructurePlugin.prettyLast(id);
      return switch (kind) {
         case "biome" -> Component.translatableWithFallback("biome." + id.getNamespace() + "." + id.getPath(), pretty);
         case "dimension" -> Component.translatableWithFallback("dimension." + id.getNamespace() + "." + id.getPath(), pretty);
         case "structure" -> dev.lorp.tei.plugin.structure.StructurePlugin.name(id);
         case "entity" -> BuiltInRegistries.ENTITY_TYPE.containsKey(id) ? BuiltInRegistries.ENTITY_TYPE.get(id).getDescription() : Component.literal(pretty);
         case "item" -> BuiltInRegistries.ITEM.containsKey(id) ? new ItemStack(BuiltInRegistries.ITEM.get(id)).getHoverName() : Component.literal(pretty);
         case "translate" -> Component.translatable(s);
         default -> Component.literal(s);
      };
   }

   @Nullable
   private static TeiMenus.Decoration decoration(JsonObject o, @Nullable Function<String, String> values) {
      int x = (int)number(o, "x", 0, values);
      int y = (int)number(o, "y", 0, values);
      int time = (int)number(o, "time", 0, values);
      String type = GsonHelper.getAsString(o, "type");
      return switch (type) {
         case "arrow" -> (g, f, dx, dy) -> {
            if (time > 0) {
               TeiDraw.fillingArrow(g, dx + x, dy + y, time);
            } else if (GsonHelper.getAsBoolean(o, "full", false)) {
               TeiDraw.fullArrow(g, dx + x, dy + y);
            } else {
               TeiDraw.emptyArrow(g, dx + x, dy + y);
            }
         };
         case "flame" -> (g, f, dx, dy) -> {
            if (time > 0) {
               TeiDraw.burningFlame(g, dx + x, dy + y, time);
            } else if (GsonHelper.getAsBoolean(o, "full", false)) {
               TeiDraw.fullFlame(g, dx + x, dy + y);
            } else {
               TeiDraw.emptyFlame(g, dx + x, dy + y);
            }
         };
         case "plus" -> (g, f, dx, dy) -> TeiDraw.plus(g, dx + x, dy + y);
         case "shapeless" -> (g, f, dx, dy) -> TeiDraw.shapeless(g, dx + x, dy + y);
         case "slot" -> {
            int size = GsonHelper.getAsInt(o, "size", 18);
            yield (g, f, dx, dy) -> TeiDraw.slot(g, dx + x, dy + y, size);
         }
         case "rect" -> {
            int w = (int)number(o, "width", 1, values);
            int h = (int)number(o, "height", 1, values);
            int fill = color(o, "color", 0);
            int border = color(o, "border", 0);
            yield (g, f, dx, dy) -> {
               if (fill != 0) {
                  g.fill(dx + x, dy + y, dx + x + w, dy + y + h, fill);
               }

               if (border != 0) {
                  g.renderOutline(dx + x, dy + y, w, h, border);
               }
            };
         }
         case "text" -> {
            if (GsonHelper.getAsBoolean(o, "wrap", false) || o.has("paragraphs")) {
               List<Component> paras = paragraphs(o, values);
               int color = color(o, "color", 0xFF404040);
               boolean shadow = GsonHelper.getAsBoolean(o, "shadow", false);
               float scale = (float)number(o, "scale", 1.0, values);
               int maxWidth = (int)number(o, "max_width", 0, values);
               boolean center = GsonHelper.getAsString(o, "align", "left").equals("center");
               yield (g, f, dx, dy) -> {
                  List<net.minecraft.util.FormattedCharSequence> lines = wrapLines(f, paras, maxWidth, scale);
                  float lh = lineHeight(f, o, scale);
                  for (int i = 0; i < lines.size(); i++) {
                     net.minecraft.util.FormattedCharSequence line = lines.get(i);
                     float ox = center ? -f.width(line) * scale / 2.0F : 0.0F;
                     g.pose().pushPose();
                     g.pose().translate(dx + x + ox, dy + y + i * lh, 0.0F);
                     g.pose().scale(scale, scale, 1.0F);
                     g.drawString(f, line, 0, 0, color, shadow);
                     g.pose().popPose();
                  }
               };
            }

            Component text = text(o.get("text"), values);
            int color = color(o, "color", 0xFF404040);
            boolean shadow = GsonHelper.getAsBoolean(o, "shadow", false);
            String align = GsonHelper.getAsString(o, "align", GsonHelper.getAsBoolean(o, "centered", false) ? "center" : "left");
            float scale = (float)number(o, "scale", 1.0, values);
            int maxWidth = (int)number(o, "max_width", 0, values);
            yield (g, f, dx, dy) -> {
               int w = f.width(text);
               float s = maxWidth > 0 && w * scale > maxWidth ? (float)maxWidth / w : scale;
               float ox = switch (align) {
                  case "center" -> -w * s / 2.0F;
                  case "right" -> -w * s;
                  default -> 0.0F;
               };
               g.pose().pushPose();
               g.pose().translate(dx + x + ox, dy + y, 0.0F);
               g.pose().scale(s, s, 1.0F);
               g.drawString(f, text, 0, 0, color, shadow);
               g.pose().popPose();
            };
         }
         case "texture" -> {
            ResourceLocation tex = ResourceLocation.parse(GsonHelper.getAsString(o, "texture"));
            int u = (int)number(o, "u", 0, values);
            int v = (int)number(o, "v", 0, values);
            int w = (int)number(o, "width", 16, values);
            int h = (int)number(o, "height", 16, values);
            int tw = GsonHelper.getAsInt(o, "texture_width", 256);
            int th = GsonHelper.getAsInt(o, "texture_height", 256);
            int drawW = (int)number(o, "draw_width", w, values);
            int drawH = (int)number(o, "draw_height", h, values);
            int frames = Math.max(1, GsonHelper.getAsInt(o, "frames", 1));
            int frameTime = Math.max(1, GsonHelper.getAsInt(o, "frame_time", 100));
            yield (g, f, dx, dy) -> {
               int frame = frames > 1 ? (int)(System.currentTimeMillis() / frameTime % frames) : 0;
               g.blit(tex, dx + x, dy + y, drawW, drawH, (float)u, (float)(v + frame * h), w, h, tw, th);
            };
         }
         case "bar" -> bar(o, x, y, time, values);
         case "fluid" -> {
            Fluid fl = fluid(resolve(GsonHelper.getAsString(o, "fluid"), values));
            int w = (int)number(o, "width", 16, values);
            int h = (int)number(o, "height", 16, values);
            long amount = (long)number(o, "amount", 1000, values);
            long capacity = (long)number(o, "capacity", amount, values);
            if (fl == null) {
               yield null;
            }

            TeiFluidStack stack = new TeiFluidStack(fl, amount);
            yield (g, f, dx, dy) -> CatalogFluids.drawArea(g, stack, dx + x, dy + y, w, h, capacity);
         }
         case "effect" -> {
            ResourceLocation eid = ResourceLocation.tryParse(resolve(GsonHelper.getAsString(o, "effect"), values));
            int size = (int)number(o, "size", 18, values);
            var holder = eid == null ? java.util.Optional.<Holder.Reference<net.minecraft.world.effect.MobEffect>>empty() : BuiltInRegistries.MOB_EFFECT.getHolder(eid);
            if (holder.isEmpty()) {
               yield null;
            }

            Holder<net.minecraft.world.effect.MobEffect> h = holder.get();
            yield (g, f, dx, dy) -> g.blit(dx + x, dy + y, 0, size, size, net.minecraft.client.Minecraft.getInstance().getMobEffectTextures().get(h));
         }
         case "item" -> {
            List<ItemStack> l = stacks(o.get("stack"));
            float scale = (float)number(o, "scale", 1.0, values);
            if (l.isEmpty()) {
               yield null;
            }

            ItemStack st = l.getFirst();
            yield (g, f, dx, dy) -> {
               g.pose().pushPose();
               g.pose().translate(dx + x, dy + y, 0.0F);
               g.pose().scale(scale, scale, 1.0F);
               g.renderItem(st, 0, 0);
               g.pose().popPose();
            };
         }
         default -> {
            TrulyEnoughItems.LOGGER.warn("[TEI] Unknown menu element type {}", type);
            yield null;
         }
      };
   }

   private static TeiMenus.Decoration bar(JsonObject o, int x, int y, int time, @Nullable Function<String, String> values) {
      int w = (int)number(o, "width", 16, values);
      int h = (int)number(o, "height", 4, values);
      double max = number(o, "max", 1.0, values);
      double value = number(o, "value", max, values);
      String dir = GsonHelper.getAsString(o, "direction", "right");
      int fill = color(o, "color", 0xFF3FB33F);
      int back = color(o, "background", 0);
      int border = color(o, "border", 0);
      ResourceLocation tex = o.has("texture") ? ResourceLocation.parse(GsonHelper.getAsString(o, "texture")) : null;
      int u = GsonHelper.getAsInt(o, "u", 0);
      int v = GsonHelper.getAsInt(o, "v", 0);
      int bu = GsonHelper.getAsInt(o, "background_u", -1);
      int bv = GsonHelper.getAsInt(o, "background_v", -1);
      int tw = GsonHelper.getAsInt(o, "texture_width", 256);
      int th = GsonHelper.getAsInt(o, "texture_height", 256);
      boolean reverse = GsonHelper.getAsBoolean(o, "reverse", false);
      return (g, f, dx, dy) -> {
         int px = dx + x;
         int py = dy + y;
         double frac = time > 0 ? (double)(System.currentTimeMillis() % time) / time : (max <= 0 ? 0 : value / max);
         if (reverse) {
            frac = 1.0 - frac;
         }

         frac = Math.max(0.0, Math.min(1.0, frac));
         if (back != 0) {
            g.fill(px, py, px + w, py + h, back);
         }

         if (tex != null && bu >= 0 && bv >= 0) {
            g.blit(tex, px, py, (float)bu, (float)bv, w, h, tw, th);
         }

         int fw = (int)Math.round(w * frac);
         int fh = (int)Math.round(h * frac);
         int[] r = switch (dir) {
            case "left" -> new int[]{w - fw, 0, fw, h};
            case "up" -> new int[]{0, h - fh, w, fh};
            case "down" -> new int[]{0, 0, w, fh};
            default -> new int[]{0, 0, fw, h};
         };
         if (r[2] > 0 && r[3] > 0) {
            if (tex != null) {
               g.blit(tex, px + r[0], py + r[1], (float)(u + r[0]), (float)(v + r[1]), r[2], r[3], tw, th);
            } else {
               g.fill(px + r[0], py + r[1], px + r[0] + r[2], py + r[1] + r[3], fill);
            }
         }

         if (border != 0) {
            g.renderOutline(px, py, w, h, border);
         }
      };
   }

   @FunctionalInterface
   public interface Decoration {
      void draw(GuiGraphics g, Font font, int x, int y);
   }

   public static final class Menu {
      final ResourceLocation id;
      private final boolean replace;
      private final List<TeiMenus.ClickArea> clickAreas;
      @Nullable
      private final Component title;
      @Nullable
      private final ItemStack icon;
      @Nullable
      private final Integer width;
      @Nullable
      private final Integer height;
      @Nullable
      private final Integer order;
      @Nullable
      private final List<ItemStack> workstations;
      final List<int[]> positions;
      private final List<TeiMenus.SlotDef> slots;
      final Set<Integer> removed;
      final List<TeiMenus.SlotDef> added;
      private final List<JsonObject> backgroundJson;
      private final List<JsonObject> decorationJson;
      private final List<JsonObject> overlayJson;
      private final List<JsonObject> tooltipJson;
      private final List<TeiMenus.Decoration> background;
      private final List<TeiMenus.Decoration> decorations;
      private final List<TeiMenus.Decoration> overlay;
      private final List<TeiMenus.Tooltip> tooltips;
      private final boolean replaceDecorations;
      private final boolean staticLayers;
      @Nullable
      private final ResourceLocation recipeType;
      private final List<TeiMenus.Recipe> recipes;
      @Nullable
      private final String forEach;
      private final boolean recipeTree;
      @Nullable
      private final String idPrefix;
      private final List<TeiMenus.Menu> pages;
      @Nullable
      private final Boolean last;
      private final boolean alternativeInputs;
      private final boolean inputCountIsOutput;
      private final Map<Integer, Integer> tools;
      @Nullable
      TeiMenus.IconSprite iconSprite;
      private int panelColor;
      @Nullable
      private String split;
      @Nullable
      private dev.lorp.tei.core.Reuse.Catalyst catalysts;

      Menu(
         ResourceLocation id,
         boolean replace,
         List<TeiMenus.ClickArea> clickAreas,
         @Nullable Component title,
         @Nullable ItemStack icon,
         @Nullable Integer width,
         @Nullable Integer height,
         @Nullable Integer order,
         @Nullable List<ItemStack> workstations,
         List<int[]> positions,
         List<TeiMenus.SlotDef> slots,
         Set<Integer> removed,
         List<TeiMenus.SlotDef> added,
         List<JsonObject> background,
         List<JsonObject> decorations,
         List<JsonObject> overlay,
         List<JsonObject> tooltips,
         boolean replaceDecorations,
         @Nullable ResourceLocation recipeType,
         List<TeiMenus.Recipe> recipes,
         @Nullable String forEach,
         boolean recipeTree,
         @Nullable String idPrefix,
         List<TeiMenus.Menu> pages,
         @Nullable Boolean last,
         boolean alternativeInputs,
         boolean inputCountIsOutput,
         Map<Integer, Integer> tools
      ) {
         this.tools = tools;
         this.last = last;
         this.alternativeInputs = alternativeInputs;
         this.inputCountIsOutput = inputCountIsOutput;
         this.forEach = forEach;
         this.idPrefix = idPrefix;
         this.pages = List.copyOf(pages);
         this.recipeTree = recipeTree;
         this.id = id;
         this.replace = replace;
         this.clickAreas = clickAreas;
         this.title = title;
         this.icon = icon;
         this.width = width;
         this.height = height;
         this.order = order;
         this.workstations = workstations;
         this.positions = new ArrayList<>(positions);
         this.slots = List.copyOf(slots);
         this.removed = Set.copyOf(removed);
         this.added = List.copyOf(added);
         this.backgroundJson = background;
         this.decorationJson = decorations;
         this.overlayJson = overlay;
         this.tooltipJson = tooltips;
         this.background = TeiMenus.decorations(background, null);
         this.decorations = TeiMenus.decorations(decorations, null);
         this.overlay = TeiMenus.decorations(overlay, null);
         this.tooltips = TeiMenus.tooltips(tooltips, null);
         this.staticLayers = !hasPlaceholders(background) && !hasPlaceholders(decorations) && !hasPlaceholders(overlay) && !hasPlaceholders(tooltips);
         this.replaceDecorations = replaceDecorations;
         this.recipeType = recipeType;
         this.recipes = List.copyOf(recipes);
      }

      public ResourceLocation id() {
         return this.id;
      }

      public boolean replace() {
         return this.replace;
      }

      public List<TeiMenus.ClickArea> clickAreas() {
         return this.clickAreas;
      }

      @Nullable
      public Component title() {
         return this.title;
      }

      @Nullable
      public ItemStack icon() {
         return this.icon;
      }

      @Nullable
      public TeiMenus.IconSprite iconSprite() {
         return this.iconSprite;
      }

      @Nullable
      public Integer width() {
         return this.width;
      }

      @Nullable
      public Integer height() {
         return this.height;
      }

      @Nullable
      public Integer order() {
         return this.order;
      }

      @Nullable
      public List<ItemStack> workstations() {
         return this.workstations;
      }

      public List<TeiMenus.SlotDef> slots() {
         return this.slots;
      }

      public List<TeiMenus.Decoration> background() {
         return this.background;
      }

      public List<TeiMenus.Decoration> decorations() {
         return this.decorations;
      }

      public List<TeiMenus.Decoration> overlay() {
         return this.overlay;
      }

      public List<TeiMenus.Tooltip> tooltips() {
         return this.tooltips;
      }

      public List<JsonObject> backgroundJson() {
         return this.backgroundJson;
      }

      public List<JsonObject> decorationJson() {
         return this.decorationJson;
      }

      public List<JsonObject> overlayJson() {
         return this.overlayJson;
      }

      public List<JsonObject> tooltipJson() {
         return this.tooltipJson;
      }

      public boolean staticLayers() {
         return this.staticLayers;
      }

      public boolean replaceDecorations() {
         return this.replaceDecorations;
      }

      @Nullable
      public ResourceLocation recipeType() {
         return this.recipeType;
      }

      public List<TeiMenus.Recipe> recipes() {
         return this.recipes;
      }

      @Nullable
      public String forEach() {
         return this.forEach;
      }

      @Nullable
      public Boolean last() {
         return this.last;
      }

      @Nullable
      public String idPrefix() {
         return this.idPrefix;
      }

      @Nullable
      public dev.lorp.tei.core.Reuse.Catalyst catalysts() {
         return this.catalysts;
      }

      @Nullable
      public String split() {
         return this.split;
      }

      public List<TeiMenus.Menu> pages() {
         return this.pages;
      }

      public boolean recipeTree() {
         return this.recipeTree;
      }

      public boolean alternativeInputs() {
         return this.alternativeInputs;
      }

      public int panelColor() {
         return this.panelColor;
      }

      public Map<Integer, Integer> tools() {
         return this.tools;
      }

      public boolean inputCountIsOutput() {
         return this.inputCountIsOutput;
      }

      public boolean definesRecipes() {
         return this.recipeType != null || !this.recipes.isEmpty() || this.forEach != null || !this.pages.isEmpty();
      }
   }

   public record Recipe(
      ResourceLocation id,
      List<JsonElement> contents,
      Map<String, String> values,
      List<TeiMenus.SlotDef> layout,
      @Nullable Integer width,
      @Nullable Integer height,
      List<JsonObject> background,
      List<JsonObject> decorations,
      List<JsonObject> overlay,
      List<JsonObject> tooltips
   ) {
   }

   public record Tooltip(int x, int y, int w, int h, List<Component> lines, @Nullable List<Component> shiftLines) {

      public List<Component> shown() {
         return this.shiftLines != null && net.minecraft.client.gui.screens.Screen.hasShiftDown() ? this.shiftLines : this.lines;
      }

   }

   public record ClickArea(String screen, int x, int y, int w, int h) {
   }

   public static final class SlotDef {
      final int x;
      final int y;
      final TeiSlot.Role role;
      final String source;
      final boolean large;
      final boolean background;
      final int amount;
      @Nullable
      final JsonElement note;
      final List<ItemStack> fixed;
      final int grid;
      final int gap;

      private SlotDef(
         int x, int y, TeiSlot.Role role, String source, boolean large, boolean background, int amount, @Nullable JsonElement note, List<ItemStack> fixed, int grid, int gap
      ) {
         this.grid = grid;
         this.gap = gap;
         this.x = x;
         this.y = y;
         this.role = role;
         this.source = source;
         this.large = large;
         this.background = background;
         this.amount = amount;
         this.note = note;
         this.fixed = fixed;
      }

      static TeiMenus.SlotDef parse(JsonObject s, int index) {
         TeiSlot.Role role = switch (GsonHelper.getAsString(s, "role", "input")) {
            case "output" -> TeiSlot.Role.OUTPUT;
            case "catalyst" -> TeiSlot.Role.CATALYST;
            default -> TeiSlot.Role.INPUT;
         };
         JsonElement src = s.get("source");
         String source = src == null
            ? (role == TeiSlot.Role.OUTPUT ? "result" : "ingredient:" + Math.max(0, index))
            : src.isJsonPrimitive() ? src.getAsString() : src.toString();
         return new TeiMenus.SlotDef(
            GsonHelper.getAsInt(s, "x"),
            GsonHelper.getAsInt(s, "y"),
            role,
            source,
            GsonHelper.getAsBoolean(s, "large", false),
            GsonHelper.getAsBoolean(s, "background", true),
            GsonHelper.getAsInt(s, "amount", 0),
            s.get("note"),
            s.has("stacks") ? stacks(s.get("stacks")) : List.of(),
            GsonHelper.getAsInt(s, "grid", 0),
            GsonHelper.getAsInt(s, "gap", GsonHelper.getAsBoolean(s, "large", false) ? 26 : 18)
         );
      }

      public String source() {
         return this.source;
      }

      public List<ItemStack> fixed() {
         return this.fixed;
      }

      public List<TeiSlot> expand(List<ItemStack> stacks, @Nullable Function<String, String> values) {
         if (this.grid <= 0) {
            return List.of(this.toSlot(stacks, values));
         }

         Component n = this.note != null ? text(this.note, values) : null;
         List<TeiSlot> out = new ArrayList<>(stacks.size());
         for (int i = 0; i < stacks.size(); i++) {
            int sx = this.x + i % this.grid * this.gap;
            int sy = this.y + i / this.grid * this.gap;
            out.add(new TeiSlot(sx, sy, List.of(stacks.get(i)), this.role, this.large, this.amount, n, this.background));
         }

         return out;
      }

      public TeiSlot toSlot(List<ItemStack> stacks, @Nullable Function<String, String> values) {
         Component n = this.note != null ? text(this.note, values) : null;
         return new TeiSlot(this.x, this.y, stacks, this.role, this.large, this.amount, n, this.background);
      }
   }
}
