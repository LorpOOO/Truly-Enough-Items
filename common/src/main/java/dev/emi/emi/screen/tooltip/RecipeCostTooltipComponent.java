package dev.emi.emi.screen.tooltip;

import dev.emi.emi.api.recipe.EmiRecipe;
import net.minecraft.client.gui.Font;

public class RecipeCostTooltipComponent implements EmiTooltipComponent {
   private final EmiRecipe recipe;

   public RecipeCostTooltipComponent(EmiRecipe recipe) {
      this.recipe = recipe;
   }

   public EmiRecipe getRecipe() {
      return this.recipe;
   }

   public boolean shouldDisplay() {
      return false;
   }

   public int getHeight() {
      return 0;
   }

   public int getWidth(Font textRenderer) {
      return 0;
   }
}
