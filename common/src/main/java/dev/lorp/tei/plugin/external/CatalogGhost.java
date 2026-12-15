package dev.lorp.tei.plugin.external;

import dev.lorp.tei.client.ModIngredientStacks;
import java.util.List;
import java.util.Map.Entry;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.ItemStack;

public final class CatalogGhost {
   private CatalogGhost() {
   }

   /** The ingredient a JEI handler gets for a TEI entry: fluids as the platform fluid, mod ingredients as themselves. */
   private static Object ingredient(ItemStack stack) {
      net.minecraft.world.level.material.Fluid fluid = dev.lorp.tei.client.FluidIngredients.fluidOf(stack);
      if (fluid != null) {
         return dev.lorp.tei.platform.Services.PLATFORM.toJeiFluid(new dev.lorp.tei.fluid.TeiFluidStack(fluid, 1000L));
      } else {
         ModIngredientStacks.Entry mod = ModIngredientStacks.entry(stack);
         return mod != null ? mod.ingredient() : stack.copy();
      }
   }

   private static List<IGhostIngredientHandler.Target<Object>> targets(IGhostIngredientHandler h, Screen screen, ItemStack stack, boolean start) {
      ModIngredientStacks.Entry mod = ModIngredientStacks.entry(stack);
      ITypedIngredient<?> typed = dev.lorp.tei.client.FluidIngredients.fluidOf(stack) != null
         ? CatalogTransfer.typed((IIngredientType)dev.lorp.tei.platform.Services.PLATFORM.jeiFluidType(), ingredient(stack))
         : mod != null && mod.type() instanceof IIngredientType t
         ? CatalogTransfer.typed(t, mod.ingredient())
         : CatalogTransfer.typed(VanillaTypes.ITEM_STACK, stack.copy());
      List list = h.getTargetsTyped(screen, typed, start);
      return list == null ? List.of() : list;
   }

   @SuppressWarnings({"rawtypes", "unchecked"})
   public static boolean drop(Screen screen, ItemStack stack, int mx, int my) {
      return ScreenHandlers.any(CatalogHandlers.ghost, screen, (IGhostIngredientHandler<?> hh) -> {
         IGhostIngredientHandler h = hh;
         for (IGhostIngredientHandler.Target<Object> t : targets(h, screen, stack, false)) {
            Rect2i a = t.getArea();
            if (a != null && a.contains(mx, my)) {
               t.accept(ingredient(stack));
               h.onComplete();
               return true;
            }
         }

         h.onComplete();
         return false;
      });
   }

   /** Into the first target a handler offers for the stack (shift-click quick move). */
   @SuppressWarnings({"rawtypes", "unchecked"})
   public static boolean dropFirst(Screen screen, ItemStack stack) {
      return ScreenHandlers.any(CatalogHandlers.ghost, screen, (IGhostIngredientHandler<?> hh) -> {
         IGhostIngredientHandler h = hh;
         List<IGhostIngredientHandler.Target<Object>> targets = targets(h, screen, stack, false);
         if (!targets.isEmpty()) {
            targets.getFirst().accept(ingredient(stack));
            h.onComplete();
            return true;
         }

         h.onComplete();
         return false;
      });
   }

   @SuppressWarnings({"rawtypes", "unchecked"})
   public static void render(Screen screen, ItemStack stack, GuiGraphics g, int mx, int my) {
      ScreenHandlers.any(CatalogHandlers.ghost, screen, (IGhostIngredientHandler<?> hh) -> {
         IGhostIngredientHandler h = hh;
         if (h.shouldHighlightTargets()) {
            for (IGhostIngredientHandler.Target<Object> t : targets(h, screen, stack, true)) {
               Rect2i a = t.getArea();
               if (a != null) {
                  int color = a.contains(mx, my) ? -1440564429 : -2010989773;
                  g.fill(a.getX(), a.getY(), a.getX() + a.getWidth(), a.getY() + a.getHeight(), color);
               }
            }
         }

         return false;
      });
   }
}
