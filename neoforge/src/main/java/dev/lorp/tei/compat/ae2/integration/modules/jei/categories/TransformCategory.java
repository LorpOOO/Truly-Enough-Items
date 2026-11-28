package dev.lorp.tei.compat.ae2.integration.modules.jei.categories;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.localization.ItemModText;
import appeng.recipes.AERecipeTypes;
import appeng.recipes.transform.TransformRecipe;
import dev.lorp.tei.compat.ae2.integration.modules.jei.FluidBlockRenderer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;

public class TransformCategory extends AbstractRecipeCategory<RecipeHolder<TransformRecipe>> {
   public static final RecipeType<RecipeHolder<TransformRecipe>> RECIPE_TYPE = RecipeType.createFromVanilla(AERecipeTypes.TRANSFORM);
   private final FluidBlockRenderer fluidRenderer = new FluidBlockRenderer();

   public TransformCategory(IGuiHelper guiHelper) {
      super(RECIPE_TYPE, ItemModText.TRANSFORM_CATEGORY.text(), guiHelper.createDrawableItemLike(AEItems.CERTUS_QUARTZ_CRYSTAL_CHARGED), 130, 62);
   }

   public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<TransformRecipe> holder, IFocusGroup focuses) {
      TransformRecipe recipe = (TransformRecipe)holder.value();
      int yOffset = 23;
      int y = 5;
      int x = 5;
      if (recipe.getIngredients().size() < 3) {
         y += (3 - recipe.getIngredients().size()) * 18 / 2;
      }

      for (Ingredient input : recipe.getIngredients()) {
         builder.addInputSlot(x + 1, y + 1).setStandardSlotBackground().addIngredients(input);
         y += 18;
         if (y >= 54) {
            y -= 54;
            x += 18;
         }
      }

      if (recipe.circumstance.isFluid()) {
         IRecipeSlotBuilder slot = builder.addSlot(RecipeIngredientRole.CATALYST, 56, yOffset + 1);

         for (Fluid fluid : recipe.circumstance.getFluidsForRendering()) {
            if (fluid.isSource(fluid.defaultFluidState())) {
               slot.addFluidStack(fluid);
            }
         }

         slot.setCustomRenderer(NeoForgeTypes.FLUID_STACK, this.fluidRenderer);
      } else if (recipe.circumstance.isExplosion()) {
         builder.addSlot(RecipeIngredientRole.CATALYST, 56, yOffset + 1).addItemLike(Blocks.TNT).addItemLike(AEBlocks.TINY_TNT);
      }

      builder.addOutputSlot(106, yOffset + 1).setStandardSlotBackground().addItemStack(recipe.getResultItem());
   }

   public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<TransformRecipe> holder, IFocusGroup focuses) {
      TransformRecipe recipe = (TransformRecipe)holder.value();
      builder.addRecipeArrow().setPosition(27, 23);
      builder.addRecipeArrow().setPosition(80, 23);
      Component circumstance;
      if (recipe.circumstance.isExplosion()) {
         circumstance = ItemModText.EXPLOSION.text();
      } else {
         circumstance = ItemModText.SUBMERGE_IN.text();
      }

      builder.addText(circumstance, this.getWidth() - 48, 20)
         .setPosition(24, 0)
         .setTextAlignment(HorizontalAlignment.CENTER)
         .setTextAlignment(VerticalAlignment.CENTER)
         .setColor(8289918);
   }

   public ResourceLocation getRegistryName(RecipeHolder<TransformRecipe> holder) {
      return holder.id();
   }
}
