package dev.lorp.tei.client.transfer;

import dev.lorp.tei.plugin.external.WidgetGhost;
import dev.lorp.tei.plugin.external.CatalogGhost;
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
         return WidgetGhost.drop(screen, stack, x, y) || CatalogGhost.drop(screen, stack, x, y);
      } else {
         return false;
      }
   }

   /** Last click inside the screen itself (not on TEI): the ghost slot the player is working with, if it was one. */
   private static java.lang.ref.WeakReference<Screen> clickScreen = new java.lang.ref.WeakReference<>(null);
   private static int clickX;
   private static int clickY;

   public static void noteClick(Screen screen, double mx, double my) {
      clickScreen = new java.lang.ref.WeakReference<>(screen);
      clickX = (int)mx;
      clickY = (int)my;
   }

   /**
    * Shift-click on a TEI stack: into the ghost slot last clicked in this screen, else the first ghost target a JEI
    * handler offers (JEI's quick move onto ghost targets).
    */
   public static boolean quickMove(Screen screen, ItemStack stack) {
      if (screen == null || stack == null || stack.isEmpty()) {
         return false;
      } else if (clickScreen.get() == screen && (WidgetGhost.drop(screen, stack, clickX, clickY) || CatalogGhost.drop(screen, stack, clickX, clickY))) {
         return true;
      } else {
         return CatalogGhost.dropFirst(screen, stack);
      }
   }

   public static void render(GuiGraphics g, Screen screen, ItemStack stack, int mx, int my) {
      if (screen != null && stack != null && !stack.isEmpty()) {
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 300.0F);
         WidgetGhost.render(screen, stack, g, mx, my, 0.0F);
         CatalogGhost.render(screen, stack, g, mx, my);
         g.pose().popPose();
      }
   }
}
