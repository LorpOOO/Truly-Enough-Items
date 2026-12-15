package dev.lorp.tei.plugin.external;

import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.stack.EmiStack;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

public final class WidgetGhost {
   static volatile List<Entry<Class<?>, EmiDragDropHandler<?>>> handlers = List.of();

   private WidgetGhost() {
   }

   /** TEI's fluid entries are carrier items: hand them over as the fluid itself (MI locks a tank slot to it). */
   private static EmiStack ghostStack(ItemStack stack) {
      EmiStack s = WidgetPlugin.indexStack(stack);
      return s != null ? s : EmiStack.of(stack);
   }

   public static boolean drop(Screen screen, ItemStack stack, int mx, int my) {
      return ScreenHandlers.any(handlers, screen, h -> ((EmiDragDropHandler<Screen>)h).dropStack(screen, ghostStack(stack), mx, my));
   }

   public static void render(Screen screen, ItemStack stack, GuiGraphics g, int mx, int my, float delta) {
      ScreenHandlers.any(handlers, screen, h -> {
         ((EmiDragDropHandler<Screen>)h).render(screen, ghostStack(stack), g, mx, my, delta);
         return false;
      });
   }
}
