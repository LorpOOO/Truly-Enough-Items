package mezz.jei.api.recipe.category.extensions.vanilla.cooking;

import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IExtendableCookingRecipeCategory {
   <R> void addExtension(Class<? extends R> var1, ICookingCategoryExtension<R> var2);
}
