package mezz.jei.api.runtime;

import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeType;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IBookmarkManager {
   boolean contains(ITypedIngredient<?> var1);

   boolean add(ITypedIngredient<?> var1);

   boolean remove(ITypedIngredient<?> var1);

   default <R> boolean contains(RecipeType<R> recipeType, R recipe) {
      return false;
   }

   default <R> boolean add(RecipeType<R> recipeType, R recipe) {
      return false;
   }

   default <R> boolean remove(RecipeType<R> recipeType, R recipe) {
      return false;
   }
}
