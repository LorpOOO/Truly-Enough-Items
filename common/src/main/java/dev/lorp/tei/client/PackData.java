package dev.lorp.tei.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.CategoryIcons;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.core.StackIdentity;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

public final class PackData {
   private static final List<String> NAMESPACES = List.of("emi", "tei");
   private static volatile PackData.Loaded data = PackData.Loaded.EMPTY;
   private static volatile int version;

   private PackData() {
   }

   public static int version() {
      return version;
   }

   public static List<ResourceLocation> defaultRecipes() {
      return data.defaults;
   }

   public static Map<ResourceLocation, List<JsonElement>> defaultResolutions() {
      return data.resolutions;
   }

   public static List<Object> keys(JsonElement el) {
      List<Object> out = new ArrayList<>();
      for (ItemStack s : stacks(el)) {
         Object k = dev.lorp.tei.core.TreeKey.of(s);
         if (k != null) {
            out.add(k);
         }
      }

      return out;
   }

   public static List<ItemStack> stacks(JsonElement el) {
      List<ItemStack> out = new ArrayList<>();
      try {
         EmiIngredient ing = EmiIngredientSerializer.getDeserialized(el);
         if (ing == null || ing.isEmpty()) {
            return out;
         }

         for (EmiStack es : ing.getEmiStacks()) {
            ItemStack s = es.getKey() instanceof Fluid f ? FluidIngredients.stack(f) : es.getItemStack();
            if (s != null && !s.isEmpty()) {
               out.add(s.copyWithCount(1));
            }
         }
      } catch (Throwable t) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Bad stack in pack data {}: {}", el, t.toString());
      }

      return out;
   }

   public static List<TeiCategory> orderCategories(List<TeiCategory> base) {
      PackData.Loaded d = data;
      if (d.categories.isEmpty()) {
         return base;
      }

      PackData.Ordered cached = d.ordered;
      if (cached != null && cached.base == base) {
         return cached.result;
      }

      List<TeiCategory> out = new ArrayList<>(base.size());
      for (TeiCategory c : base) {
         PackData.CategoryProps p = d.categories.get(c.id());
         if (p == null || !p.hidden) {
            out.add(c);
         }
      }

      out.sort(Comparator.comparingInt(c -> {
         PackData.CategoryProps p = d.categories.get(c.id());
         return p == null || p.order == null ? 0 : p.order;
      }));
      List<TeiCategory> result = List.copyOf(out);
      d.ordered = new PackData.Ordered(base, result);
      return result;
   }

   @Nullable
   private static CategoryIcons.Renderer icon(ResourceLocation category) {
      PackData.CategoryProps p = data.categories.get(category);
      if (p == null || p.icon == null) {
         return null;
      }

      if (p.iconRenderer == null) {
         JsonObject icon = p.icon;
         if (GsonHelper.isStringValue(icon, "texture")) {
            ResourceLocation tex = ResourceLocation.tryParse(GsonHelper.getAsString(icon, "texture"));
            p.iconRenderer = tex == null ? NO_ICON : (g, x, y) -> g.blit(tex, x, y, 0.0F, 0.0F, 16, 16, 16, 16);
         } else if (icon.has("stack")) {
            List<ItemStack> st = stacks(icon.get("stack"));
            if (st.isEmpty()) {
               p.iconRenderer = NO_ICON;
            } else {
               ItemStack s = st.getFirst();
               p.iconRenderer = (g, x, y) -> g.renderItem(s, x, y);
            }
         } else {
            p.iconRenderer = NO_ICON;
         }
      }

      return p.iconRenderer == NO_ICON ? null : p.iconRenderer;
   }

   private static final CategoryIcons.Renderer NO_ICON = (g, x, y) -> {
   };

   public static List<ItemStack> addedStacks() {
      List<ItemStack> out = new ArrayList<>();
      for (JsonObject json : data.indexStacks) {
         for (JsonElement el : GsonHelper.getAsJsonArray(json, "added", new com.google.gson.JsonArray())) {
            if (el.isJsonObject() && el.getAsJsonObject().has("stack")) {
               out.addAll(stacks(el.getAsJsonObject().get("stack")));
            }
         }
      }

      return out;
   }

   private static volatile PackData.Hidden hidden;

   static boolean isHidden(ItemStack stack) {
      PackData.Loaded d = data;
      if (d.indexStacks.isEmpty() || stack.isEmpty()) {
         return false;
      }

      RecipeIndex index = IndexManager.get();
      PackData.Hidden h = hidden;
      if (h == null || h.index != index || h.data != d) {
         h = buildHidden(d, index);
         hidden = h;
      }

      if (h.disableAll && !h.added.contains(new PackData.Key(stack))) {
         return true;
      } else if (h.removed.contains(new PackData.Key(stack))) {
         return true;
      } else if (!h.filters.isEmpty()) {
         String id = idOf(stack);
         for (Predicate<String> f : h.filters) {
            if (f.test(id)) {
               return true;
            }
         }
      }

      return false;
   }

   private static String idOf(ItemStack stack) {
      Fluid f = ModIngredientStacks.isCarrier(stack) ? FluidIngredients.fluidOf(stack) : null;
      return f != null ? BuiltInRegistries.FLUID.getKey(f).toString() : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
   }

   private static PackData.Hidden buildHidden(PackData.Loaded d, RecipeIndex index) {
      Set<PackData.Key> removed = new HashSet<>();
      Set<PackData.Key> added = new HashSet<>();
      List<Predicate<String>> filters = new ArrayList<>();
      boolean disable = false;
      for (JsonObject json : d.indexStacks) {
         disable |= GsonHelper.getAsBoolean(json, "disable", false);
         for (JsonElement el : GsonHelper.getAsJsonArray(json, "removed", new com.google.gson.JsonArray())) {
            stacks(el).forEach(s -> removed.add(new PackData.Key(s)));
         }

         for (JsonElement el : GsonHelper.getAsJsonArray(json, "added", new com.google.gson.JsonArray())) {
            if (el.isJsonObject() && el.getAsJsonObject().has("stack")) {
               stacks(el.getAsJsonObject().get("stack")).forEach(s -> added.add(new PackData.Key(s)));
            }
         }

         for (JsonElement el : GsonHelper.getAsJsonArray(json, "filters", new com.google.gson.JsonArray())) {
            if (el.isJsonPrimitive()) {
               String id = el.getAsString();
               try {
                  if (id.length() > 1 && id.startsWith("/") && id.endsWith("/")) {
                     Pattern pat = Pattern.compile(id.substring(1, id.length() - 1));
                     filters.add(s -> pat.matcher(s).find());
                  } else {
                     filters.add(id::equals);
                  }
               } catch (Exception e) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Bad index/stacks filter {}: {}", id, e.toString());
               }
            }
         }
      }

      return new PackData.Hidden(index, d, disable, removed, added, filters);
   }

   private static List<JsonObject> read(ResourceManager manager, String path) {
      List<JsonObject> out = new ArrayList<>();
      for (String ns : NAMESPACES) {
         List<ResourceLocation> ids = new ArrayList<>();
         for (ResourceLocation id : manager.listResources(path, rl -> rl.getPath().endsWith(".json")).keySet()) {
            if (id.getNamespace().equals(ns)) {
               ids.add(id);
            }
         }

         ids.sort(Comparator.comparing(ResourceLocation::toString));
         for (ResourceLocation id : ids) {
            for (Resource resource : manager.getResourceStack(id)) {
               try (Reader reader = resource.openAsReader()) {
                  JsonElement el = JsonParser.parseReader(reader);
                  if (el != null && el.isJsonObject()) {
                     out.add(el.getAsJsonObject());
                  }
               } catch (Exception e) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Error loading pack data {}: {}", id, e.toString());
               }
            }
         }
      }

      return out;
   }

   private static PackData.Loaded parse(ResourceManager manager) {
      List<ResourceLocation> defaults = new ArrayList<>();
      Map<ResourceLocation, List<JsonElement>> resolutions = new LinkedHashMap<>();
      for (JsonObject json : read(manager, "recipe/defaults")) {
         try {
            if (GsonHelper.getAsBoolean(json, "replace", false)) {
               defaults.clear();
               resolutions.clear();
            }

            for (JsonElement el : GsonHelper.getAsJsonArray(json, "disabled", new com.google.gson.JsonArray())) {
               ResourceLocation id = ResourceLocation.tryParse(el.getAsString());
               defaults.remove(id);
               resolutions.remove(id);
            }

            List<JsonElement> added = new ArrayList<>();
            GsonHelper.getAsJsonArray(json, "added", new com.google.gson.JsonArray()).forEach(added::add);
            GsonHelper.getAsJsonArray(json, "recipes", new com.google.gson.JsonArray()).forEach(added::add);
            for (JsonElement el : added) {
               ResourceLocation id = ResourceLocation.tryParse(el.getAsString());
               if (id != null) {
                  defaults.add(id);
               }
            }

            JsonObject res = GsonHelper.getAsJsonObject(json, "resolutions", new JsonObject());
            for (String key : res.keySet()) {
               ResourceLocation id = ResourceLocation.tryParse(key);
               if (id != null && res.get(key).isJsonArray()) {
                  List<JsonElement> list = resolutions.computeIfAbsent(id, k -> new ArrayList<>());
                  res.getAsJsonArray(key).forEach(list::add);
               }
            }
         } catch (Exception e) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Invalid recipe defaults: {}", e.toString());
         }
      }

      Map<ResourceLocation, PackData.CategoryProps> categories = new HashMap<>();
      for (JsonObject json : read(manager, "category/properties")) {
         for (String key : json.keySet()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && json.get(key).isJsonObject()) {
               JsonObject val = json.getAsJsonObject(key);
               PackData.CategoryProps p = categories.computeIfAbsent(id, k -> new PackData.CategoryProps());
               if (GsonHelper.isNumberValue(val, "order")) {
                  p.order = val.get("order").getAsInt();
               }

               if (GsonHelper.isObjectNode(val, "icon")) {
                  p.icon = val.getAsJsonObject("icon");
               }

               if (GsonHelper.isBooleanValue(val, "hidden")) {
                  p.hidden = val.get("hidden").getAsBoolean();
               }
            }
         }
      }

      List<JsonObject> index = read(manager, "index/stacks");
      return new PackData.Loaded(List.copyOf(defaults), Map.copyOf(resolutions), Map.copyOf(categories), List.copyOf(index), index.toString());
   }

   public static final class Loader extends SimplePreparableReloadListener<PackData.Loaded> {
      protected PackData.Loaded prepare(ResourceManager manager, ProfilerFiller profiler) {
         return parse(manager);
      }

      protected void apply(PackData.Loaded loaded, ResourceManager manager, ProfilerFiller profiler) {
         PackData.Loaded old = data;
         data = loaded;
         hidden = null;
         version++;
         CategoryIcons.override = PackData::icon;
         HiddenStacks.setPackHidden(loaded.indexStacks.isEmpty() ? null : PackData::isHidden);
         try {
            IndexManager.get().tree().invalidate();
         } catch (Throwable ignored) {
         }

         if (!old.indexKey.equals(loaded.indexKey) && Minecraft.getInstance().level != null) {
            IndexManager.markDirty();
         }
      }
   }

   private static final class CategoryProps {
      Integer order;
      JsonObject icon;
      boolean hidden;
      CategoryIcons.Renderer iconRenderer;
   }

   private record Ordered(List<TeiCategory> base, List<TeiCategory> result) {
   }

   private record Hidden(
      RecipeIndex index, PackData.Loaded data, boolean disableAll, Set<PackData.Key> removed, Set<PackData.Key> added, List<Predicate<String>> filters
   ) {
   }

   private record Key(ItemStack stack) {
      @Override
      public boolean equals(Object o) {
         return o instanceof PackData.Key k && StackIdentity.same(this.stack, k.stack);
      }

      @Override
      public int hashCode() {
         return StackIdentity.hash(this.stack);
      }
   }

   static final class Loaded {
      static final PackData.Loaded EMPTY = new PackData.Loaded(List.of(), Map.of(), Map.of(), List.of(), "[]");
      final List<ResourceLocation> defaults;
      final Map<ResourceLocation, List<JsonElement>> resolutions;
      final Map<ResourceLocation, PackData.CategoryProps> categories;
      final List<JsonObject> indexStacks;
      final String indexKey;
      volatile PackData.Ordered ordered;

      Loaded(
         List<ResourceLocation> defaults,
         Map<ResourceLocation, List<JsonElement>> resolutions,
         Map<ResourceLocation, PackData.CategoryProps> categories,
         List<JsonObject> indexStacks,
         String indexKey
      ) {
         this.defaults = defaults;
         this.resolutions = resolutions;
         this.categories = categories;
         this.indexStacks = indexStacks;
         this.indexKey = indexKey;
      }
   }
}
