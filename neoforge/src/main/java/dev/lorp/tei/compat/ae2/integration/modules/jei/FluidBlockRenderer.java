package dev.lorp.tei.compat.ae2.integration.modules.jei;

import appeng.integration.modules.itemlists.FluidBlockRendering;
import java.util.List;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.ingredients.IIngredientRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public class FluidBlockRenderer implements IIngredientRenderer<FluidStack> {
   public void render(GuiGraphics guiGraphics, FluidStack ingredient) {
      Fluid fluid = ingredient.getFluid();
      FluidBlockRendering.render(guiGraphics, fluid, 0, 0, 16, 16);
   }

   public List<Component> getTooltip(FluidStack ingredient, TooltipFlag tooltipFlag) {
      return List.of(ingredient.getHoverName());
   }

   public void getTooltip(ITooltipBuilder tooltip, FluidStack ingredient, TooltipFlag tooltipFlag) {
      tooltip.add(ingredient.getHoverName());
   }
}
