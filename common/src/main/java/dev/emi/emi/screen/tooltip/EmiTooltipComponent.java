package dev.emi.emi.screen.tooltip;

import dev.emi.emi.EmiPort;
import dev.emi.emi.runtime.EmiDrawContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

public interface EmiTooltipComponent extends ClientTooltipComponent {
   default void drawTooltip(EmiDrawContext context, EmiTooltipComponent.TooltipRenderData tooltip) {
   }

   default void drawTooltipText(EmiTooltipComponent.TextRenderData text) {
   }

   default void renderImage(Font textRenderer, int x, int y, GuiGraphics raw) {
      EmiDrawContext context = EmiDrawContext.wrap(raw);
      context.push();
      context.matrices().translate((float)x, (float)y, 0.0F);
      Minecraft client = Minecraft.getInstance();
      this.drawTooltip(context, new EmiTooltipComponent.TooltipRenderData(textRenderer, client.getItemRenderer(), x, y));
      context.pop();
   }

   default void renderText(Font textRenderer, int x, int y, Matrix4f matrix, BufferSource vertexConsumers) {
      this.drawTooltipText(new EmiTooltipComponent.TextRenderData(textRenderer, x, y, matrix, vertexConsumers));
   }

   public static class TextRenderData {
      private final Matrix4f matrix;
      private final BufferSource vertexConsumers;
      public final Font renderer;
      public final int x;
      public final int y;

      public TextRenderData(Font renderer, int x, int y, Matrix4f matrix, BufferSource vertexConsumers) {
         this.renderer = renderer;
         this.x = x;
         this.y = y;
         this.matrix = matrix;
         this.vertexConsumers = vertexConsumers;
      }

      public void draw(String text, int x, int y, int color, boolean shadow) {
         this.draw(EmiPort.literal(text), x, y, color, shadow);
      }

      public void draw(Component text, int x, int y, int color, boolean shadow) {
         this.renderer
            .drawInBatch(text, (float)(x + this.x), (float)(y + this.y), color, shadow, this.matrix, this.vertexConsumers, DisplayMode.NORMAL, 0, 15728880);
      }
   }

   public static class TooltipRenderData {
      public final Font text;
      public final ItemRenderer item;
      public final int x;
      public final int y;

      public TooltipRenderData(Font text, ItemRenderer item, int x, int y) {
         this.text = text;
         this.item = item;
         this.x = x;
         this.y = y;
      }
   }
}
