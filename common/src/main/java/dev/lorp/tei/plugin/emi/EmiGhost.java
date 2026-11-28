package dev.lorp.tei.plugin.emi;

import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.stack.EmiStack;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

public final class EmiGhost {
   static volatile List<Entry<Class<?>, EmiDragDropHandler<?>>> handlers = List.of();

   private EmiGhost() {
   }

   public static boolean drop(Screen screen, ItemStack stack, int mx, int my) {
      for (Entry<Class<?>, EmiDragDropHandler<?>> e : handlers) {
         if (e.getKey().isInstance(screen)) {
            try {
               if (((EmiDragDropHandler<Screen>)e.getValue()).dropStack(screen, EmiStack.of(stack), mx, my)) {
                  return true;
               }
            } catch (Throwable var7) {
            }
         }
      }

      return false;
   }

   public static void render(Screen screen, ItemStack stack, GuiGraphics g, int mx, int my, float delta) {
      for (Entry<Class<?>, EmiDragDropHandler<?>> e : handlers) {
         if (e.getKey().isInstance(screen)) {
            try {
               ((EmiDragDropHandler<Screen>)e.getValue()).render(screen, EmiStack.of(stack), g, mx, my, delta);
            } catch (Throwable var9) {
            }
         }
      }
   }
}
