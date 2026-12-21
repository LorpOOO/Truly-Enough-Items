package dev.emi.emi.api.recipe;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * EMI API base for a page that shows one ingredient and every stack it stands for (Kiwi's block-family switch groups use
 * it). The ingredient sits at the top left, the stacks in rows of eight below it.
 */
public abstract class EmiIngredientRecipe implements EmiRecipe {
   private static final int COLUMNS = 8;

   protected abstract EmiIngredient getIngredient();

   protected abstract List<EmiStack> getStacks();

   @Nullable
   protected abstract EmiRecipe getRecipeContext(EmiStack stack, int offset);

   @Override
   public List<EmiIngredient> getInputs() {
      return List.of(this.getIngredient());
   }

   @Override
   public List<EmiStack> getOutputs() {
      return this.getStacks();
   }

   @Override
   public boolean supportsRecipeTree() {
      return false;
   }

   @Override
   public int getDisplayWidth() {
      return COLUMNS * 18;
   }

   @Override
   public int getDisplayHeight() {
      int n = this.getStacks().size();
      return 22 + Math.max(1, (n + COLUMNS - 1) / COLUMNS) * 18;
   }

   @Override
   public void addWidgets(WidgetHolder widgets) {
      widgets.addSlot(this.getIngredient(), 0, 0);
      List<EmiStack> stacks = this.getStacks();

      for (int i = 0; i < stacks.size(); i++) {
         EmiStack s = stacks.get(i);
         SlotWidget w = widgets.addSlot(s, i % COLUMNS * 18, 22 + i / COLUMNS * 18);
         EmiRecipe context = this.getRecipeContext(s, i);
         if (context != null) {
            w.recipeContext(context);
         }
      }
   }
}
