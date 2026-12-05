package dev.lorp.tei.compat.ae2jei.integration.modules.jei.categories;

import appeng.recipes.transform.TransformRecipe;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.world.item.crafting.RecipeHolder;

public final class TransformCategory {
   public static final RecipeType<RecipeHolder<TransformRecipe>> RECIPE_TYPE = dev.lorp.tei.compat.ae2.integration.modules.jei.categories.TransformCategory.RECIPE_TYPE;

   private TransformCategory() {
   }
}
