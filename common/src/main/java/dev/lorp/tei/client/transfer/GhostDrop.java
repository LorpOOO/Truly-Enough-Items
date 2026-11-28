package dev.lorp.tei.client.transfer;

import dev.lorp.tei.plugin.emi.EmiGhost;
import dev.lorp.tei.plugin.jei.JeiGhost;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

public final class GhostDrop {
   private GhostDrop() {
   }

   public static boolean tryDrop(Screen screen, ItemStack stack, double mx, double my) {
      if (screen != null && stack != null && !stack.isEmpty()) {
         int x = (int)mx;
         int y = (int)my;
         return EmiGhost.drop(screen, stack, x, y) || JeiGhost.drop(screen, stack, x, y);
      } else {
         return false;
      }
   }

   public static void render(GuiGraphics g, Screen screen, ItemStack stack, int mx, int my) {
      if (screen != null && stack != null && !stack.isEmpty()) {
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 300.0F);
         EmiGhost.render(screen, stack, g, mx, my, 0.0F);
         JeiGhost.render(screen, stack, g, mx, my);
         g.pose().popPose();
      }
   }
}
