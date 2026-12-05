package dev.lorp.tei.lootview.emi.compatibility.emi;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lorp.tei.lootview.mixin.MixinBushBlock;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

public class EmiBlockSlotWidget extends SlotWidget {
   private final ClientLevel level;
   private final BlockState blockState;
   private final Block block;
   private final boolean isPlant;

   public EmiBlockSlotWidget(Block block, int x, int y) {
      super(EmiStack.of(block), x, y);
      this.block = block;
      this.blockState = block.defaultBlockState();
      this.isPlant = block instanceof BushBlock;
      this.level = Minecraft.getInstance().level;
      this.large(true);
   }

   @Override
   public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
      this.drawBackground(guiGraphics, mouseX, mouseY, delta);
      this.drawOverlay(guiGraphics, mouseX, mouseY, delta);
      BlockRenderDispatcher blockRenderer = Minecraft.getInstance().getBlockRenderer();
      PoseStack poseStack = guiGraphics.pose();
      Vector3f light0 = new Vector3f(0.6F, -1.0F, 0.8F).normalize();
      Vector3f light1 = new Vector3f(-0.6F, 1.0F, -0.8F).normalize();
      RenderSystem.setShaderLights(light0, light1);
      poseStack.pushPose();
      poseStack.translate((float)this.x, (float)this.y, 0.0F);
      if (this.isPlant) {
         BlockState base;
         label15: {
            poseStack.translate(19.0, 12.5, 300.0);
            poseStack.scale(9.0F, -9.0F, 9.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(30.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(225.0F));
            blockRenderer.renderSingleBlock(this.blockState, poseStack, guiGraphics.bufferSource(), 15728880, OverlayTexture.NO_OVERLAY);
            BlockState farmland = Blocks.FARMLAND.defaultBlockState();
            if (this.block instanceof MixinBushBlock bushBlock && bushBlock.invokeMayPlaceOn(farmland, this.level, BlockPos.ZERO)) {
               base = farmland;
               break label15;
            }

            base = Blocks.GRASS_BLOCK.defaultBlockState();
         }

         poseStack.translate(0.0F, -1.0F, 0.0F);
         blockRenderer.renderSingleBlock(base, poseStack, guiGraphics.bufferSource(), 15728880, OverlayTexture.NO_OVERLAY);
      } else {
         poseStack.translate(25.5, 21.0, 100.0);
         poseStack.scale(18.0F, -18.0F, 18.0F);
         poseStack.mulPose(Axis.XP.rotationDegrees(30.0F));
         poseStack.mulPose(Axis.YP.rotationDegrees(225.0F));
         blockRenderer.renderSingleBlock(this.blockState, poseStack, guiGraphics.bufferSource(), 15728880, OverlayTexture.NO_OVERLAY);
         poseStack.translate(0.0F, -1.0F, 0.0F);
      }

      guiGraphics.bufferSource().endBatch();
      poseStack.popPose();
   }

   @Override
   public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
      return this.block.asItem() == Items.AIR
         ? List.of(ClientTooltipComponent.create(Component.translatable(this.block.getDescriptionId()).getVisualOrderText()))
         : super.getTooltip(mouseX, mouseY);
   }
}
