package dev.lorp.tei.plugin.generic;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.external.WidgetPlugin;
import dev.lorp.tei.plugin.external.CatalogPlugin;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

@TeiPlugin
public final class GenericRecipePlugin implements ITeiPlugin {
   private static final Set<ResourceLocation> HANDLED = Set.of(
      ResourceLocation.withDefaultNamespace("crafting"),
      ResourceLocation.withDefaultNamespace("smelting"),
      ResourceLocation.withDefaultNamespace("blasting"),
      ResourceLocation.withDefaultNamespace("smoking"),
      ResourceLocation.withDefaultNamespace("campfire_cooking"),
      ResourceLocation.withDefaultNamespace("stonecutting"),
      ResourceLocation.withDefaultNamespace("smithing")
   );
   private static final Map<Class<?>, List<Field>> INGREDIENT_FIELDS = new ConcurrentHashMap<>();

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("generic");
   }

   @Override
   public int priority() {
      return 1000;
   }

   @Override
   public void register(TeiRegistry r) {
      RegistryAccess access = r.registryAccess();
      int order = 200;

      for (RecipeType<?> type : BuiltInRegistries.RECIPE_TYPE) {
         ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(type);
         if (typeId != null
            && !HANDLED.contains(typeId)
            && !dev.lorp.tei.plugin.data.DataMenuPlugin.covers(typeId)
            && !CatalogPlugin.covered.contains(typeId)
            && !CatalogPlugin.viewerPluginMods().contains(typeId.getNamespace())
            && !WidgetPlugin.covered.contains(typeId)
            && !WidgetPlugin.emiMods.contains(typeId.getNamespace())) {
            List<? extends RecipeHolder<?>> recipes;
            try {
               recipes = getAll(r, type);
            } catch (Throwable var10) {
               continue;
            }

            if (!recipes.isEmpty()) {
               try {
                  addType(r, access, typeId, recipes, order++);
               } catch (Throwable var9) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Generic recipe type {} failed", typeId, var9);
               }
            }
         }
      }
   }

   private static List<? extends RecipeHolder<?>> getAll(TeiRegistry r, RecipeType<?> type) {
      return r.recipeManager().getAllRecipesFor((RecipeType)type);
   }

   private static final java.util.concurrent.atomic.AtomicInteger RECIPE_FAILURES = new java.util.concurrent.atomic.AtomicInteger();

   private static void addType(TeiRegistry r, RegistryAccess access, ResourceLocation typeId, List<? extends RecipeHolder<?>> recipes, int order) {
      ItemStack icon = ItemStack.EMPTY;

      for (RecipeHolder<?> h : recipes) {
         try {
            ItemStack s = h.value().getToastSymbol();
            if (!s.isEmpty() && !s.is(Items.CRAFTING_TABLE)) {
               icon = s.copyWithCount(1);
               break;
            }
         } catch (Throwable var29) {
         }
      }

      if (icon.isEmpty()) {
         Item item = BuiltInRegistries.ITEM.getOptional(typeId).orElse(Items.AIR);
         if (item != Items.AIR) {
            icon = new ItemStack(item);
         }
      }

      List<ItemStack> workstations = icon.isEmpty() ? List.of() : List.of(icon);
      List<SimpleDisplay> displays = new ArrayList<>();
      int maxInputs = 1;

      for (RecipeHolder<?> h : recipes) {
         maxInputs = Math.max(maxInputs, ingredients(h.value()).size());
      }

      int cols = Math.min(3, maxInputs);
      int rows = Math.max(1, (Math.min(maxInputs, 9) + cols - 1) / cols);
      int gridW = cols * 18;
      int h = Math.max(26, rows * 18);
      int arrowX = gridW + 6;
      int outX = arrowX + 30;
      int w = outX + 26;
      Component title = Component.translatableWithFallback(
         "tei.category." + typeId.getNamespace() + "." + typeId.getPath(),
         Component.translatableWithFallback("recipe_type." + typeId.getNamespace() + "." + typeId.getPath(), pretty(typeId)).getString()
      );
      ItemStack catIcon = icon;
      if (icon.isEmpty()) {
         for (RecipeHolder<?> holder : recipes) {
            ItemStack out = result(holder.value(), access);
            if (!out.isEmpty()) {
               catIcon = out.copyWithCount(1);
               break;
            }
         }
      }

      if (catIcon.isEmpty()) {
         catIcon = new ItemStack(Items.BOOK);
      }

      TeiCategory cat = new TeiCategory(typeId, title, catIcon, w, h, workstations, order);

      for (RecipeHolder<?> holderx : recipes) {
         try {
            if (!CatalogPlugin.coveredRecipes.contains(holderx.id()) && !WidgetPlugin.coveredRecipes.contains(holderx.id())) {
               Recipe<?> recipe = holderx.value();
               ItemStack out = result(recipe, access);
               List<Ingredient> ings = ingredients(recipe);
               if (!out.isEmpty() || !ings.isEmpty()) {
                  SimpleDisplay.Builder b = SimpleDisplay.builder(cat, holderx.id());
                  int n = Math.min(ings.size(), 9);
                  int top = (h - rows * 18) / 2;

                  for (int i = 0; i < n; i++) {
                     Ingredient ing = ings.get(i);
                     b.slot(
                        TeiSlot.input(
                           i % cols * 18, top + i / cols * 18, Arrays.stream(ing.getItems()).filter(s -> !s.isEmpty()).<ItemStack>map(ItemStack::copy).toList()
                        )
                     );
                  }

                  if (!out.isEmpty()) {
                     b.slot(TeiSlot.largeOutput(outX, (h - 26) / 2, List.of(out)));
                  }

                  b.decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + arrowX, y + (h - 17) / 2));
                  displays.add(b.build());
               }
            }
         } catch (Throwable t) {
            if (RECIPE_FAILURES.getAndIncrement() < 10) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Skipping generic recipe {}: {}", holderx.id(), t.toString());
            }
         }
      }

      if (!displays.isEmpty()) {
         if (Boolean.getBoolean("tei.debug")) {
            TrulyEnoughItems.LOGGER.info("[TEI-DEBUG] generic {} -> {} recipes", typeId, displays.size());
         }

         r.addCategory(cat);
         r.addDisplays(displays);
      }
   }

   public static List<Ingredient> ingredients(Recipe<?> recipe) {
      List<Ingredient> ings;
      try {
         ings = recipe.getIngredients().stream().filter(ix -> ix != null && !ix.isEmpty()).toList();
      } catch (Throwable var12) {
         ings = List.of();
      }

      if (!ings.isEmpty()) {
         return ings;
      } else {
         List<Ingredient> out = new ArrayList<>();

         for (Field f : INGREDIENT_FIELDS.computeIfAbsent(recipe.getClass(), GenericRecipePlugin::ingredientFields)) {
            try {
               Object v = f.get(recipe);
               if (v instanceof Ingredient i) {
                  out.add(i);
               } else if (v instanceof Ingredient[] arr) {
                  out.addAll(Arrays.asList(arr));
               } else if (v instanceof Collection) {
                  for (Object o : (Collection)v) {
                     if (o instanceof Ingredient i) {
                        out.add(i);
                     }
                  }
               }
            } catch (Throwable var13) {
            }
         }

         out.removeIf(ix -> ix == null || ix.isEmpty());
         return out;
      }
   }

   private static List<Field> ingredientFields(Class<?> cls) {
      List<Field> out = new ArrayList<>();

      for (Class<?> c = cls; c != null && c != Object.class && !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
         for (Field f : c.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
               boolean match = f.getType() == Ingredient.class || f.getType() == Ingredient[].class;
               if (!match && Collection.class.isAssignableFrom(f.getType())) {
                  Type var9 = f.getGenericType();
                  if (var9 instanceof ParameterizedType) {
                     ParameterizedType pt = (ParameterizedType)var9;
                     if (pt.getActualTypeArguments().length == 1 && pt.getActualTypeArguments()[0] == Ingredient.class) {
                        match = true;
                     }
                  }
               }

               if (match) {
                  try {
                     f.setAccessible(true);
                     out.add(f);
                  } catch (Throwable var10) {
                  }
               }
            }
         }
      }

      return out;
   }

   public static ItemStack result(Recipe<?> recipe, RegistryAccess access) {
      try {
         return recipe.getResultItem(access).copy();
      } catch (Throwable var3) {
         return ItemStack.EMPTY;
      }
   }

   private static String pretty(ResourceLocation id) {
      String[] words = id.getPath().replace('/', ' ').replace('_', ' ').split(" ");
      StringBuilder sb = new StringBuilder();

      for (String w : words) {
         if (!w.isEmpty()) {
            if (!sb.isEmpty()) {
               sb.append(' ');
            }

            sb.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
         }
      }

      String mod = Services.PLATFORM.modName(id.getNamespace()).orElse(id.getNamespace());
      return sb + " (" + mod + ")";
   }
}
