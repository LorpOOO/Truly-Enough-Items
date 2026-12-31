package mezz.jei.library.transfer;

import java.util.Collection;
import java.util.List;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public class RecipeTransferErrorMissingSlots extends RecipeTransferErrorTooltip {
   private static final int HIGHLIGHT = 0x66FF0000;
   private final List<IRecipeSlotView> slots;

   public RecipeTransferErrorMissingSlots(Component message, Collection<IRecipeSlotView> slots) {
      super(message);
      this.slots = List.copyOf(slots);
   }

   @Override
   public void showError(GuiGraphics g, int mouseX, int mouseY, IRecipeSlotsView view, int recipeX, int recipeY) {
      g.pose().pushPose();
      g.pose().translate((float)recipeX, (float)recipeY, 0.0F);
      this.slots.forEach(s -> s.drawHighlight(g, HIGHLIGHT));
      g.pose().popPose();
   }

   @Override
   public int getMissingCountHint() {
      return this.slots.size();
   }
}
