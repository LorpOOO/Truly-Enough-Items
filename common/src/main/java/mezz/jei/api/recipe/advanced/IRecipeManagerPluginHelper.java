package mezz.jei.api.recipe.advanced;

import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeType;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IRecipeManagerPluginHelper {
   boolean isRecipeCatalyst(RecipeType<?> var1, IFocus<?> var2);
}
