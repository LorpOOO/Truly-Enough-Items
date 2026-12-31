package dev.lorp.tei.plugin.external;

import dev.lorp.tei.TrulyEnoughItems;
import java.lang.reflect.Method;
import net.minecraft.world.item.crafting.RecipeHolder;

final class CreateAssemblyPages {
   private static final String MANAGER = "com.starion.createjeicompat.SequencedAssemblyPageManager";
   private static final String RECIPE = "com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe";
   private static boolean looked;
   private static Class<?> recipeClass;
   private static Method total;
   private static Method current;
   private static Method scroll;

   private CreateAssemblyPages() {
   }

   private static boolean ready() {
      if (!looked) {
         looked = true;
         if (dev.lorp.tei.platform.Services.PLATFORM.isModLoaded("createjeicompat")) {
            try {
               Class<?> manager = Class.forName(MANAGER);
               recipeClass = Class.forName(RECIPE);
               total = manager.getMethod("getTotalPages", recipeClass);
               current = manager.getMethod("getCurrentPage", recipeClass);
               scroll = manager.getMethod("handleScroll", recipeClass, double.class);
            } catch (Throwable t) {
               scroll = null;
               TrulyEnoughItems.LOGGER.warn("[TEI] Create JEI Compat pages are not available: {}", t.toString());
            }
         }
      }

      return scroll != null;
   }

   private static Object unwrap(Object recipe) {
      Object value = recipe instanceof RecipeHolder<?> holder ? holder.value() : recipe;
      return recipeClass.isInstance(value) ? value : null;
   }

   static int page(Object recipe) {
      try {
         Object r = ready() ? unwrap(recipe) : null;
         return r == null || (Integer)total.invoke(null, r) < 2 ? -1 : (Integer)current.invoke(null, r);
      } catch (Throwable t) {
         return -1;
      }
   }

   static void scroll(Object recipe, double delta) {
      try {
         scroll.invoke(null, unwrap(recipe), delta);
      } catch (Throwable ignored) {
      }
   }
}
