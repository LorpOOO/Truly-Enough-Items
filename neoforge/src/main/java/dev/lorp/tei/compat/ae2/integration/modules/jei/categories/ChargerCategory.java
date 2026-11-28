package dev.lorp.tei.compat.ae2.integration.modules.jei.categories;

import appeng.core.definitions.AEBlocks;
import appeng.recipes.AERecipeTypes;
import appeng.recipes.handlers.ChargerRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;

public class ChargerCategory extends AbstractRecipeCategory<RecipeHolder<ChargerRecipe>> {
   public static final RecipeType<RecipeHolder<ChargerRecipe>> RECIPE_TYPE = RecipeType.createFromVanilla(AERecipeTypes.CHARGER);

   public ChargerCategory(IGuiHelper guiHelper) {
      super(RECIPE_TYPE, AEBlocks.CHARGER.stack().getHoverName(), guiHelper.createDrawableItemLike(AEBlocks.CHARGER), 130, 50);
   }

   public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<ChargerRecipe> holder, IFocusGroup focuses) {
      ChargerRecipe recipe = (ChargerRecipe)holder.value();
      builder.addInputSlot(31, 8).setStandardSlotBackground().addIngredients(recipe.getIngredient());
      builder.addOutputSlot(81, 8).setStandardSlotBackground().addItemStack(recipe.getResultItem());
      builder.addSlot(RecipeIngredientRole.RENDER_ONLY, 3, 30).addItemLike(AEBlocks.CRANK);
   }

   public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<ChargerRecipe> recipe, IFocusGroup focuses) {
      builder.addRecipeArrow().setPosition(52, 8);
      int turnCount = 10;
      MutableComponent turnsText = Component.literal(turnCount + " turns or 1600 AE");
      builder.addText(turnsText, this.getWidth() - 20, 10).setPosition(20, 35).setColor(8289918);
   }

   public ResourceLocation getRegistryName(RecipeHolder<ChargerRecipe> holder) {
      return holder.id();
   }
}
