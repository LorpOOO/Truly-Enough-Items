package mezz.jei.api.ingredients;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.ingredients.rendering.BatchRenderElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.TooltipContext;
import org.jetbrains.annotations.Nullable;

public interface IIngredientRenderer<T> {
   void render(GuiGraphics var1, T var2);

   default void render(GuiGraphics guiGraphics, T ingredient, int posX, int posY) {
      PoseStack poseStack = guiGraphics.pose();
      poseStack.pushPose();

      try {
         poseStack.translate((float)posX, (float)posY, 0.0F);
         this.render(guiGraphics, ingredient);
      } finally {
         poseStack.popPose();
      }
   }

   default void renderBatch(GuiGraphics guiGraphics, List<BatchRenderElement<T>> elements) {
      for (BatchRenderElement<T> element : elements) {
         this.render(guiGraphics, element.ingredient(), element.x(), element.y());
      }
   }

   @Deprecated(
      since = "19.49.0",
      forRemoval = true
   )
   List<Component> getTooltip(T var1, TooltipFlag var2);

   default List<Component> getTooltip(T ingredient, TooltipContext tooltipContext, @Nullable Player player, TooltipFlag tooltipFlag) {
      return this.getTooltip(ingredient, tooltipFlag);
   }

   @Deprecated(
      since = "19.49.0",
      forRemoval = true
   )
   default void getTooltip(ITooltipBuilder tooltip, T ingredient, TooltipFlag tooltipFlag) {
      List<Component> components = this.getTooltip(ingredient, tooltipFlag);
      tooltip.addAll(components);
   }

   default void getTooltip(ITooltipBuilder tooltip, T ingredient, TooltipContext tooltipContext, @Nullable Player player, TooltipFlag tooltipFlag) {
      List<Component> components = this.getTooltip(ingredient, tooltipContext, player, tooltipFlag);
      tooltip.addAll(components);
   }

   default Font getFontRenderer(Minecraft minecraft, T ingredient) {
      return minecraft.font;
   }

   default int getWidth() {
      return 16;
   }

   default int getHeight() {
      return 16;
   }
}
