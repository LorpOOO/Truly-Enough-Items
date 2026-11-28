package dev.lorp.tei.fabric;

import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientPlatform;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class FabricClientPlatform implements ClientPlatform {
   private static FluidVariant variant(TeiFluidStack f) {
      return FluidVariant.of(f.getFluid(), f.getComponentsPatch());
   }

   @Nullable
   @Override
   public TextureAtlasSprite fluidSprite(TeiFluidStack fluid) {
      return FluidVariantRendering.getSprite(variant(fluid));
   }

   @Override
   public int fluidTint(TeiFluidStack fluid) {
      return FluidVariantRendering.getColor(variant(fluid)) | 0xFF000000;
   }

   @Override
   public boolean shouldRenderEffect(MobEffectInstance effect) {
      return true;
   }

   @Override
   public void renderTooltip(GuiGraphics g, Font font, List<Component> lines, Optional<TooltipComponent> image, ItemStack stack, int x, int y) {
      g.renderTooltip(font, lines, image, x, y);
   }

   @Override
   public List<ClientTooltipComponent> itemTooltipComponents(ItemStack stack) {
      List<ClientTooltipComponent> out = new ArrayList<>();

      for (Component line : Screen.getTooltipFromItem(Minecraft.getInstance(), stack)) {
         out.add(ClientTooltipComponent.create(line.getVisualOrderText()));
      }

      // Vanilla puts the image right under the name; Fabric's TooltipComponentCallback is consulted by create().
      stack.getTooltipImage().ifPresent(img -> out.add(Math.min(1, out.size()), ClientTooltipComponent.create(img)));
      return out;
   }

   @Override
   public BakedModel standaloneModel(ResourceLocation id) {
      return Minecraft.getInstance().getModelManager().getModel(id);
   }

   @Override
   public void updateCreativeSearch(SessionSearchTrees trees, RegistryAccess access, CreativeModeTab tab, List<ItemStack> items) {
      // Vanilla has one search tree, fed by the search tab.
      if (tab.getType() == CreativeModeTab.Type.SEARCH) {
         trees.updateCreativeTooltips(access, items);
         trees.updateCreativeTags(items);
      }
   }
}
