package tamaized.ae2jeiintegration.api.integrations.jei;

import appeng.api.stacks.GenericStack;
import mezz.jei.api.ingredients.IIngredientType;
import org.jetbrains.annotations.Nullable;

public interface IngredientConverter<T> {
   IIngredientType<T> getIngredientType();

   @Nullable
   T getIngredientFromStack(GenericStack var1);

   @Nullable
   GenericStack getStackFromIngredient(T var1);
}
