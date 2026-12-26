package dev.lorp.tei.client;

import dev.lorp.tei.platform.Services;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.joml.Vector2ic;

public final class PatchouliBookSpot {
   private static final int FROM_MOUSE_X = -40;
   private static final int FROM_MOUSE_Y = -10;
   private static final int WIDTH = 28;
   private static final int HEIGHT = 34;
   private static final int BORDER = 5;
   private static int[] tooltip;
   private static int screenWidth;
   private static int screenHeight;

   private PatchouliBookSpot() {
   }

   public static void capture(GuiGraphics g, Font font, List<ClientTooltipComponent> lines, int x, int y, ClientTooltipPositioner positioner) {
      if (!Services.PLATFORM.isModLoaded("patchouli")) {
         return;
      }

      if (lines.isEmpty()) {
         tooltip = null;
         return;
      }

      int width = 0;
      int height = lines.size() == 1 ? -2 : 0;
      for (ClientTooltipComponent c : lines) {
         width = Math.max(width, c.getWidth(font));
         height += c.getHeight();
      }

      Vector2ic at = positioner.positionTooltip(g.guiWidth(), g.guiHeight(), x, y, width, height);
      tooltip = new int[]{at.x() - BORDER, at.y() - BORDER, at.x() + width + BORDER, at.y() + height + BORDER};
      screenWidth = g.guiWidth();
      screenHeight = g.guiHeight();
   }

   public static int[] mouseFor(int mouseX, int mouseY) {
      return tooltip == null ? new int[]{mouseX, mouseY} : mouseFor(mouseX, mouseY, tooltip, screenWidth, screenHeight);
   }

   static int[] mouseFor(int mouseX, int mouseY, int[] box, int width, int height) {
      int x = mouseX + FROM_MOUSE_X;
      int y = mouseY + FROM_MOUSE_Y;
      boolean covers = x < box[2] && x + WIDTH > box[0] && y < box[3] && y + HEIGHT > box[1];
      if (!covers && x >= 0 && y >= 0 && y + HEIGHT <= height) {
         return new int[]{mouseX, mouseY};
      }

      int side = Math.max(0, Math.min(box[1], height - HEIGHT));
      if (box[0] >= WIDTH) {
         x = box[0] - WIDTH;
         y = side;
      } else if (box[2] + WIDTH <= width) {
         x = box[2];
         y = side;
      } else {
         x = Math.max(0, box[0]);
         y = box[1] >= HEIGHT ? box[1] - HEIGHT : Math.min(box[3], height - HEIGHT);
      }

      return new int[]{x - FROM_MOUSE_X, y - FROM_MOUSE_Y};
   }
}
