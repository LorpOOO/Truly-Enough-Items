package dev.lorp.tei.compat.ae2jei.integration.modules.jei;

import appeng.api.stacks.GenericStack;
import appeng.client.gui.StackWithBounds;
import java.util.List;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IIngredientManager;
import org.jetbrains.annotations.Nullable;

public final class GenericEntryStackHelper {
   private GenericEntryStackHelper() {
   }

   @Nullable
   public static <T> GenericStack ingredientToStack(IIngredientType<T> type, T ingredient) {
      return dev.lorp.tei.compat.ae2.integration.modules.jei.GenericEntryStackHelper.ingredientToStack(type, ingredient);
   }

   @Nullable
   public static <T> GenericStack ingredientToStack(ITypedIngredient<T> ingredient) {
      return dev.lorp.tei.compat.ae2.integration.modules.jei.GenericEntryStackHelper.ingredientToStack(ingredient);
   }

   @Nullable
   public static IClickableIngredient<?> stackToClickableIngredient(IIngredientManager manager, StackWithBounds stack) {
      return dev.lorp.tei.compat.ae2.integration.modules.jei.GenericEntryStackHelper.stackToClickableIngredient(manager, stack);
   }

   public static List<List<GenericStack>> ofInputs(IRecipeSlotsView recipeLayout) {
      return dev.lorp.tei.compat.ae2.integration.modules.jei.GenericEntryStackHelper.ofInputs(recipeLayout);
   }

   public static List<GenericStack> ofOutputs(IRecipeSlotsView recipeLayout) {
      return dev.lorp.tei.compat.ae2.integration.modules.jei.GenericEntryStackHelper.ofOutputs(recipeLayout);
   }
}
