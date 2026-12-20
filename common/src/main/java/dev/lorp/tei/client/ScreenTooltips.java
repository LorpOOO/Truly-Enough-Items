package dev.lorp.tei.client;

import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public final class ScreenTooltips {
   private static boolean capturing = true;
   private static boolean replaying;
   private static GuiGraphics owner;
   private static Font font;
   private static List<ClientTooltipComponent> lines;
   private static int x;
   private static int y;
   private static ClientTooltipPositioner positioner;
   private static ItemStack stack = ItemStack.EMPTY;
   private static final Matrix4f POSE = new Matrix4f();
   private static final Field STACK_FIELD = stackField();

   private ScreenTooltips() {
   }

   public static void captured(GuiGraphics g, Font f, List<ClientTooltipComponent> l, int tx, int ty, ClientTooltipPositioner p) {
      if (capturing && !replaying && l != null && !l.isEmpty()) {
         owner = g;
         font = f;
         lines = List.copyOf(l);
         x = tx;
         y = ty;
         positioner = p;
         stack = readStack(g);
         POSE.set(g.pose().last().pose());
      }
   }

   public static void overlayStarts() {
      capturing = false;
   }

   public static void replay(GuiGraphics g, TooltipInvoker invoker) {
      try {
         if (lines != null && owner == g) {
            replaying = true;
            g.pose().pushPose();
            g.pose().last().pose().set(POSE);
            g.pose().translate(0.0F, 0.0F, 500.0F);
            writeStack(g, stack);

            try {
               List<ClientTooltipComponent> l = lines;
               ClientTooltipComponent craft = dev.lorp.tei.client.gui.ItemListOverlay.INSTANCE.showCraftTooltip();
               if (craft != null) {
                  l = new java.util.ArrayList<>(l);
                  l.add(craft);
               }

               invoker.tei$renderTooltip(font, l, x, y, positioner);
            } finally {
               writeStack(g, ItemStack.EMPTY);
               g.pose().popPose();
            }
         }
      } catch (Throwable ignored) {
      } finally {
         reset();
      }
   }

   public static void reset() {
      capturing = true;
      replaying = false;
      owner = null;
      font = null;
      lines = null;
      positioner = null;
      stack = ItemStack.EMPTY;
   }

   public interface TooltipInvoker {
      void tei$renderTooltip(Font font, List<ClientTooltipComponent> lines, int x, int y, ClientTooltipPositioner positioner);
   }

   private static Field stackField() {
      try {
         Field f = GuiGraphics.class.getDeclaredField("tooltipStack");
         f.setAccessible(true);
         return f;
      } catch (Throwable t) {
         return null;
      }
   }

   private static ItemStack readStack(GuiGraphics g) {
      try {
         return STACK_FIELD != null && STACK_FIELD.get(g) instanceof ItemStack s ? s : ItemStack.EMPTY;
      } catch (Throwable t) {
         return ItemStack.EMPTY;
      }
   }

   private static void writeStack(GuiGraphics g, ItemStack s) {
      try {
         if (STACK_FIELD != null) {
            STACK_FIELD.set(g, s);
         }
      } catch (Throwable ignored) {
      }
   }
}
