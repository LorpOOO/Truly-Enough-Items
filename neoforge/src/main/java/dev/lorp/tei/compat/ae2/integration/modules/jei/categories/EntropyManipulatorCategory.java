package dev.lorp.tei.compat.ae2.integration.modules.jei.categories;

import appeng.core.AELog;
import appeng.core.AppEng;
import appeng.core.definitions.AEItems;
import appeng.core.localization.ItemModText;
import appeng.items.tools.powered.EntropyManipulatorItem;
import appeng.recipes.AERecipeTypes;
import appeng.recipes.entropy.EntropyRecipe;
import appeng.recipes.entropy.EntropyRecipe.BlockInput;
import appeng.recipes.entropy.EntropyRecipe.BlockOutput;
import appeng.recipes.entropy.EntropyRecipe.FluidInput;
import appeng.recipes.entropy.EntropyRecipe.FluidOutput;
import dev.lorp.tei.compat.ae2.integration.modules.jei.JEIPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

public class EntropyManipulatorCategory extends AbstractRecipeCategory<RecipeHolder<EntropyRecipe>> {
   public static final RecipeType<RecipeHolder<EntropyRecipe>> RECIPE_TYPE = RecipeType.createFromVanilla(AERecipeTypes.ENTROPY);
   private static final int RECIPE_WIDTH = 130;
   private final IDrawable blockDestroyOverlay;
   private final int centerX;
   private final EntropyManipulatorCategory.ModeExtension heatExtension;
   private final EntropyManipulatorCategory.ModeExtension coolExtension;

   public EntropyManipulatorCategory(IGuiHelper guiHelper) {
      super(
         RECIPE_TYPE,
         ((EntropyManipulatorItem)AEItems.ENTROPY_MANIPULATOR.asItem()).getDescription(),
         guiHelper.drawableBuilder(AppEng.makeId("textures/item/entropy_manipulator.png"), 0, 0, 16, 16).setTextureSize(16, 16).build(),
         130,
         50
      );
      this.blockDestroyOverlay = guiHelper.createDrawable(JEIPlugin.TEXTURE, 0, 52, 16, 16);
      IDrawableStatic iconHeat = guiHelper.createDrawable(JEIPlugin.TEXTURE, 0, 68, 6, 6);
      IDrawableStatic iconCool = guiHelper.createDrawable(JEIPlugin.TEXTURE, 6, 68, 6, 6);
      this.centerX = 65;
      this.heatExtension = new EntropyManipulatorCategory.ModeExtension(
         iconHeat, ItemModText.ENTROPY_MANIPULATOR_HEAT.text(new Object[]{1600}), ItemModText.RIGHT_CLICK, 130
      );
      this.coolExtension = new EntropyManipulatorCategory.ModeExtension(
         iconCool, ItemModText.ENTROPY_MANIPULATOR_COOL.text(new Object[]{1600}), ItemModText.SHIFT_RIGHT_CLICK, 130
      );
   }

   public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<EntropyRecipe> holder, IFocusGroup focuses) {
      EntropyRecipe recipe = (EntropyRecipe)holder.value();
      IRecipeSlotBuilder input = builder.addInputSlot(this.centerX - 36, 15).setStandardSlotBackground();
      Block inputBlock = recipe.getInput().block().<Block>map(BlockInput::block).orElse(null);
      Fluid inputFluid = recipe.getInput().fluid().<Fluid>map(FluidInput::fluid).orElse(null);
      this.setFluidOrBlockSlot(input, inputBlock, inputFluid);
      int x = this.centerX + 20;
      Block outputBlock = recipe.getOutput().block().<Block>map(BlockOutput::block).orElse(null);
      Fluid outputFluid = recipe.getOutput().fluid().<Fluid>map(FluidOutput::fluid).orElse(null);
      if (outputBlock != Blocks.AIR || outputFluid != null && outputFluid != Fluids.EMPTY) {
         if (outputBlock != null || outputFluid != null) {
            IRecipeSlotBuilder output = builder.addOutputSlot(x, 15).setStandardSlotBackground();
            this.setFluidOrBlockSlot(output, outputBlock, outputFluid);
            x += 18;
         }
      } else {
         IRecipeSlotBuilder destroyed = builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x, 15).setStandardSlotBackground();
         this.setFluidOrBlockSlot(destroyed, inputBlock, inputFluid);
         destroyed.setOverlay(this.blockDestroyOverlay, 0, 0);
         destroyed.addRichTooltipCallback(
            (recipeSlotView, tooltip) -> tooltip.add(ItemModText.CONSUMED.text().withStyle(new ChatFormatting[]{ChatFormatting.RED, ChatFormatting.BOLD}))
         );
         x += 18;
      }

      for (ItemStack drop : recipe.getDrops()) {
         IRecipeSlotBuilder output = builder.addOutputSlot(x, 15).setStandardSlotBackground();
         output.addItemStack(drop);
         x += 18;
      }
   }

   public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<EntropyRecipe> holder, IFocusGroup focuses) {
      EntropyRecipe recipe = (EntropyRecipe)holder.value();

      EntropyManipulatorCategory.ModeExtension extension = switch (recipe.getMode()) {
         case HEAT -> this.heatExtension;
         case COOL -> this.coolExtension;
         default -> throw new MatchException(null, null);
      };
      extension.createRecipeExtras(builder);
   }

   private void setFluidOrBlockSlot(IRecipeSlotBuilder slot, @Nullable Block block, @Nullable Fluid fluid) {
      if (fluid != null) {
         if (!fluid.isSource(fluid.defaultFluidState())) {
            if (fluid instanceof FlowingFluid flowingFluid) {
               slot.addFluidStack(flowingFluid.getSource());
            } else {
               slot.addFluidStack(fluid);
               AELog.warn("Don't know how to get the source fluid for %s", new Object[]{fluid});
            }
         } else {
            slot.addFluidStack(fluid);
         }
      } else if (block != null) {
         slot.addItemLike(block);
      }
   }

   public ResourceLocation getRegistryName(RecipeHolder<EntropyRecipe> holder) {
      return holder.id();
   }

   private static class ModeExtension {
      private final IDrawableStatic icon;
      private final int width;
      private final Component modeText;
      private final ItemModText interaction;
      private final int centerX;

      public ModeExtension(IDrawableStatic icon, Component modeText, ItemModText interaction, int width) {
         this.modeText = modeText;
         this.interaction = interaction;
         this.centerX = width / 2;
         this.icon = icon;
         this.width = width;
      }

      public void createRecipeExtras(IRecipeExtrasBuilder builder) {
         builder.addRecipeArrow().setPosition(this.centerX - 12, 14);
         int modeLabelX = this.centerX - 36;
         builder.addText(this.modeText, this.width - modeLabelX, 10).setPosition(modeLabelX, 0).setColor(8289918);
         int iconX = modeLabelX - 9;
         builder.addDrawable(this.icon, iconX, 1);
         builder.addText(this.interaction.text(), this.width, 10).setPosition(0, 38).setTextAlignment(HorizontalAlignment.CENTER).setColor(8289918);
      }
   }
}
