package mezz.jei.api.runtime;

import java.util.Collection;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IIngredientVisibility {
   <V> void hideIngredients(IIngredientType<V> var1, Collection<V> var2, Collection<UidContext> var3);

   <V> void unhideIngredients(IIngredientType<V> var1, Collection<V> var2, Collection<UidContext> var3);

   <V> boolean isIngredientVisible(IIngredientType<V> var1, V var2);

   <V> boolean isIngredientVisible(IIngredientType<V> var1, V var2, UidContext var3);

   <V> boolean isIngredientVisible(ITypedIngredient<V> var1);

   <V> boolean isIngredientVisible(ITypedIngredient<V> var1, UidContext var2);

   void registerListener(IIngredientVisibility.IListener var1);

   public interface IListener {
      <V> void onIngredientVisibilityChanged(ITypedIngredient<V> var1, boolean var2);

      default <V> void onIngredientsVisibilityChanged(Collection<ITypedIngredient<V>> ingredients, boolean visible) {
         for (ITypedIngredient<V> ingredient : ingredients) {
            this.onIngredientVisibilityChanged(ingredient, visible);
         }
      }

      default <V> void onIngredientsVisibilityChanged(Collection<ITypedIngredient<V>> ingredients, Collection<UidContext> contexts, boolean visible) {
         if (contexts.contains(UidContext.Ingredient)) {
            this.onIngredientsVisibilityChanged(ingredients, visible);
         }
      }
   }
}
