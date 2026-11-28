package dev.lorp.tei.plugin.jei;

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

public final class JeiGhost {
   private JeiGhost() {
   }

   private static List<IGhostIngredientHandler.Target<Object>> targets(IGhostIngredientHandler h, Screen screen, ItemStack stack, boolean start) {
      ModIngredientStacks.Entry mod = ModIngredientStacks.entry(stack);
      ITypedIngredient<?> typed = mod != null && mod.type() instanceof IIngredientType t
         ? JeiTransfer.typed(t, mod.ingredient())
         : JeiTransfer.typed(VanillaTypes.ITEM_STACK, stack.copy());
      List list = h.getTargetsTyped(screen, typed, start);
      return list == null ? List.of() : list;
   }

   public static boolean drop(Screen screen, ItemStack stack, int mx, int my) {
      for (Entry<Class<?>, IGhostIngredientHandler<?>> e : JeiHandlers.ghost) {
         if (e.getKey().isInstance(screen)) {
            IGhostIngredientHandler h = e.getValue();

            try {
               for (IGhostIngredientHandler.Target<Object> t : targets(h, screen, stack, false)) {
                  Rect2i a = t.getArea();
                  if (a != null && a.contains(mx, my)) {
                     ModIngredientStacks.Entry mod = ModIngredientStacks.entry(stack);
                     t.accept(mod != null ? mod.ingredient() : stack.copy());
                     h.onComplete();
                     return true;
                  }
               }

               h.onComplete();
            } catch (Throwable var11) {
            }
         }
      }

      return false;
   }

   public static void render(Screen screen, ItemStack stack, GuiGraphics g, int mx, int my) {
      for (Entry<Class<?>, IGhostIngredientHandler<?>> e : JeiHandlers.ghost) {
         if (e.getKey().isInstance(screen)) {
            IGhostIngredientHandler h = e.getValue();

            try {
               if (h.shouldHighlightTargets()) {
                  for (IGhostIngredientHandler.Target<Object> t : targets(h, screen, stack, true)) {
                     Rect2i a = t.getArea();
                     if (a != null) {
                        int color = a.contains(mx, my) ? -1440564429 : -2010989773;
                        g.fill(a.getX(), a.getY(), a.getX() + a.getWidth(), a.getY() + a.getHeight(), color);
                     }
                  }
               }
            } catch (Throwable var12) {
            }
         }
      }
   }
}
