package mezz.jei.library.transfer;

import java.util.List;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

@SuppressWarnings("removal")
public class RecipeTransferErrorTooltip implements IRecipeTransferError {
   private final List<Component> message;

   public RecipeTransferErrorTooltip(Component message) {
      this.message = List.of(message.copy().withStyle(ChatFormatting.RED));
   }

   @Override
   public IRecipeTransferError.Type getType() {
      return IRecipeTransferError.Type.USER_FACING;
   }

   @Override
   public List<Component> getTooltip() {
      return this.message;
   }

   @Override
   public void getTooltip(ITooltipBuilder tooltip) {
      tooltip.addAll(this.message);
   }
}
