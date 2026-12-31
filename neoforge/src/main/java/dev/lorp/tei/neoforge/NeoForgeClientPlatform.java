package dev.lorp.tei.neoforge;

import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientPlatform;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public final class NeoForgeClientPlatform implements ClientPlatform {
   private static final Map<ResourceLocation, ModelResourceLocation> STANDALONE = new ConcurrentHashMap<>();

   private static final net.minecraft.world.item.TooltipFlag SEARCH_FLAG = new NeoForgeClientPlatform.SearchFlag();

   @Override
   public net.minecraft.world.item.TooltipFlag searchTooltipFlag() {
      return SEARCH_FLAG;
   }

   private record SearchFlag() implements net.minecraft.world.item.TooltipFlag {
      @Override
      public boolean isAdvanced() {
         return false;
      }

      @Override
      public boolean isCreative() {
         return false;
      }

      @Override
      public boolean shouldDisplayAllInformation() {
         return true;
      }
   }

   @Nullable
   @Override
   public TextureAtlasSprite fluidSprite(TeiFluidStack fluid) {
      FluidStack stack = NeoForgePlatform.toNeo(fluid);
      ResourceLocation still = IClientFluidTypeExtensions.of(fluid.getFluid()).getStillTexture(stack);
      return still == null ? null : (TextureAtlasSprite)Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(still);
   }

   @Override
   public int fluidTint(TeiFluidStack fluid) {
      return IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(NeoForgePlatform.toNeo(fluid));
   }

   @Override
   public void renderTooltip(GuiGraphics g, Font font, List<Component> lines, Optional<TooltipComponent> image, ItemStack stack, int x, int y) {
      g.renderTooltip(font, lines, image, stack, x, y);
   }

   @Override
   public boolean shouldRenderEffect(MobEffectInstance effect) {
      return ClientHooks.shouldRenderEffect(effect);
   }

   @Override
   public List<ClientTooltipComponent> itemTooltipComponents(ItemStack stack) {
      Minecraft mc = Minecraft.getInstance();
      return ClientHooks.gatherTooltipComponents(
         stack, Screen.getTooltipFromItem(mc, stack), stack.getTooltipImage(), 0, Integer.MAX_VALUE, Integer.MAX_VALUE, mc.font
      );
   }

   @Override
   public void tesselateBlock(
      net.minecraft.world.level.block.state.BlockState state,
      net.minecraft.core.BlockPos pos,
      net.minecraft.world.level.BlockAndTintGetter level,
      com.mojang.blaze3d.vertex.PoseStack pose,
      java.util.function.Function<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.VertexConsumer> buffers,
      net.minecraft.util.RandomSource random
   ) {
      var blocks = Minecraft.getInstance().getBlockRenderer();
      BakedModel model = blocks.getBlockModel(state);
      var entity = level.getBlockEntity(pos);
      var data = entity == null ? net.neoforged.neoforge.client.model.data.ModelData.EMPTY : entity.getModelData();
      data = model.getModelData(level, pos, state, data);
      random.setSeed(state.getSeed(pos));
      for (var type : model.getRenderTypes(state, random, data)) {
         pose.pushPose();
         blocks.renderBatched(state, pos, level, pose, buffers.apply(type), true, random, data, type);
         pose.popPose();
      }
   }

   @Override
   public BakedModel standaloneModel(ResourceLocation id) {
      return Minecraft.getInstance().getModelManager().getModel(STANDALONE.computeIfAbsent(id, k -> new ModelResourceLocation(k, "standalone")));
   }

   @Override
   public void updateCreativeSearch(
      net.minecraft.client.multiplayer.SessionSearchTrees trees,
      net.minecraft.core.RegistryAccess access,
      net.minecraft.world.item.CreativeModeTab tab,
      List<ItemStack> items
   ) {
      if (!tab.hasSearchBar()) {
         return;
      }

      trees.updateCreativeTooltips(access, items, net.neoforged.neoforge.client.CreativeModeTabSearchRegistry.getNameSearchKey(tab));
      trees.updateCreativeTags(items, net.neoforged.neoforge.client.CreativeModeTabSearchRegistry.getTagSearchKey(tab));
   }

   @Override
   public void loadVillagerTrades(net.minecraft.core.RegistryAccess registries) {
      try {
         dev.lorp.tei.lootview.neoforge.mixin.MixinVillagerTradingManager.loadTrades(
            new net.neoforged.neoforge.event.TagsUpdatedEvent(registries, false, false)
         );
      } catch (Throwable t) {
         dev.lorp.tei.TrulyEnoughItems.LOGGER.warn("[TEI] Could not collect the villager trades of mods: {}", t.toString());
      }
   }
}
