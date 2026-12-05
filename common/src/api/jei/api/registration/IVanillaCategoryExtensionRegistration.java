package mezz.jei.api.registration;

import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.recipe.category.extensions.vanilla.brewing.IExtendableBrewingRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.cooking.ICookingCategoryExtension;
import mezz.jei.api.recipe.category.extensions.vanilla.cooking.IExtendableCookingRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.IExtendableCraftingRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.smithing.IExtendableSmithingRecipeCategory;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IVanillaCategoryExtensionRegistration {
   IJeiHelpers getJeiHelpers();

   IExtendableCraftingRecipeCategory getCraftingCategory();

   IExtendableSmithingRecipeCategory getSmithingCategory();

   IExtendableBrewingRecipeCategory getBrewingCategory();

   IExtendableCookingRecipeCategory getSmeltingCategory();

   IExtendableCookingRecipeCategory getBlastingCategory();

   IExtendableCookingRecipeCategory getSmokingCategory();

   IExtendableCookingRecipeCategory getCampfireCookingCategory();

   default <R> void addCookingCategoryExtension(Class<? extends R> recipeClass, ICookingCategoryExtension<R> extension) {
      this.getSmeltingCategory().addExtension(recipeClass, extension);
      this.getBlastingCategory().addExtension(recipeClass, extension);
      this.getSmokingCategory().addExtension(recipeClass, extension);
      this.getCampfireCookingCategory().addExtension(recipeClass, extension);
   }
}
