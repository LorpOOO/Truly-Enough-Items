package mezz.jei.api.recipe.transfer;

import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IRecipeTransferContext<R, C extends AbstractContainerMenu> {
   int getTransferId();

   void completeRecipeTransfer(RecipeTransferResult var1);

   R getRecipe();

   RecipeType<R> getRecipeType();

   C getContainer();

   AbstractContainerScreen<C> getScreen();

   IRecipeSlotsView getRecipeSlots();

   Player getPlayer();

   boolean isMaxTransfer();
}
