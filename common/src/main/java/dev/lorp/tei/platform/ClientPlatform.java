package dev.lorp.tei.platform;

import dev.lorp.tei.fluid.TeiFluidStack;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public interface ClientPlatform {
   @Nullable
   TextureAtlasSprite fluidSprite(TeiFluidStack var1);

   int fluidTint(TeiFluidStack var1);

   boolean shouldRenderEffect(MobEffectInstance var1);

   void renderTooltip(GuiGraphics var1, Font var2, List<Component> var3, Optional<TooltipComponent> var4, ItemStack var5, int var6, int var7);

   List<ClientTooltipComponent> itemTooltipComponents(ItemStack var1);

   BakedModel standaloneModel(ResourceLocation var1);

   void tesselateBlock(
      net.minecraft.world.level.block.state.BlockState state,
      net.minecraft.core.BlockPos pos,
      net.minecraft.world.level.BlockAndTintGetter level,
      com.mojang.blaze3d.vertex.PoseStack pose,
      java.util.function.Function<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.VertexConsumer> buffers,
      net.minecraft.util.RandomSource random
   );

   void updateCreativeSearch(
      net.minecraft.client.multiplayer.SessionSearchTrees trees,
      net.minecraft.core.RegistryAccess access,
      net.minecraft.world.item.CreativeModeTab tab,
      List<ItemStack> items
   );

   default net.minecraft.world.item.TooltipFlag searchTooltipFlag() {
      return net.minecraft.world.item.TooltipFlag.Default.NORMAL;
   }

   default void loadVillagerTrades(net.minecraft.core.RegistryAccess registries) {
   }
}
