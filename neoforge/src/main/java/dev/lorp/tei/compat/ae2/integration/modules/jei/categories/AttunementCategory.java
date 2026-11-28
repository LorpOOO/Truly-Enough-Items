package dev.lorp.tei.compat.ae2.integration.modules.jei.categories;

import appeng.core.definitions.AEParts;
import appeng.core.localization.ItemModText;
import dev.lorp.tei.compat.ae2.integration.modules.jei.recipes.AttunementRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public class AttunementCategory extends AbstractRecipeCategory<AttunementRecipe> {
   public static final RecipeType<AttunementRecipe> RECIPE_TYPE = RecipeType.create("ae2", "attunement", AttunementRecipe.class);

   public AttunementCategory(IGuiHelper guiHelper) {
      super(RECIPE_TYPE, ItemModText.P2P_TUNNEL_ATTUNEMENT.text(), guiHelper.createDrawableItemLike(AEParts.ME_P2P_TUNNEL), 130, 36);
   }

   public void setRecipe(IRecipeLayoutBuilder builder, AttunementRecipe recipe, IFocusGroup focuses) {
      int x = this.getWidth() / 2 - 41;
      int y = this.getHeight() / 2 - 13;
      builder.addInputSlot(x + 4, y + 5).setStandardSlotBackground().addIngredients(recipe.inputs()).addRichTooltipCallback((recipeSlotView, tooltip) -> {
         for (Component line : recipe.description()) {
            tooltip.add(line);
         }
      });
      builder.addOutputSlot(x + 61, y + 5).setStandardSlotBackground().addItemLike(recipe.tunnel());
   }

   public void createRecipeExtras(IRecipeExtrasBuilder builder, AttunementRecipe recipe, IFocusGroup focuses) {
      builder.addRecipeArrow().setPosition(this.getWidth() / 2 - 12, this.getHeight() / 2 - 9);
   }

   @Nullable
   public ResourceLocation getRegistryName(AttunementRecipe recipe) {
      return recipe.uid();
   }
}
