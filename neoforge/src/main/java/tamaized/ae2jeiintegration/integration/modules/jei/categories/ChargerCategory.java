package tamaized.ae2jeiintegration.integration.modules.jei.categories;

import appeng.recipes.handlers.ChargerRecipe;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.world.item.crafting.RecipeHolder;

public final class ChargerCategory {
   public static final RecipeType<RecipeHolder<ChargerRecipe>> RECIPE_TYPE = dev.lorp.tei.compat.ae2.integration.modules.jei.categories.ChargerCategory.RECIPE_TYPE;

   private ChargerCategory() {
   }
}
