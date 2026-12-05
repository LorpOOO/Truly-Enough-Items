package dev.lorp.tei.client;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.gui.DisplayRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

public record RecipeTooltip(TeiDisplay display) implements TooltipComponent {
   public static final class Client implements ClientTooltipComponent {
      private final TeiDisplay d;

      public Client(RecipeTooltip data) {
         this.d = data.display;
      }

      public int getHeight() {
         return this.d.height() + 8 + 2;
      }

      public int getWidth(Font font) {
         return this.d.width() + 8;
      }

      public void renderImage(Font font, int x, int y, GuiGraphics g) {
         // The tooltip's text is still batched here; the recipe below clips itself with a scissor and flushes, which
         // drew that text clipped away (a tooltip frame with no item name). Draw the text first.
         g.flush();
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 100.0F);
         DisplayRenderer.render(g, this.d, x + 4, y + 4, -1000, -1000, System.currentTimeMillis() / 50L);
         g.pose().popPose();
      }
   }
}
