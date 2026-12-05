package mezz.jei.api.recipe.transfer;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IRecipeTransferHandlerHelper {
   IRecipeTransferError createInternalError();

   IRecipeTransferError createUserErrorWithTooltip(Component var1);

   IRecipeTransferError createUserErrorForMissingSlots(Component var1, Collection<IRecipeSlotView> var2);

   <C extends AbstractContainerMenu, R> IRecipeTransferInfo<C, R> createBasicRecipeTransferInfo(
      Class<? extends C> var1, @Nullable MenuType<C> var2, RecipeType<R> var3, int var4, int var5, int var6, int var7
   );

   <C extends AbstractContainerMenu, R> IRecipeTransferHandler<C, R> createUnregisteredRecipeTransferHandler(IRecipeTransferInfo<C, R> var1);

   @Nullable
   <C extends AbstractContainerMenu, R> IRecipeTransferError transferRecipeWithInputAlternatives(
      IRecipeTransferHandler<C, R> var1, IRecipeTransferContext<R, C> var2, List<IRecipeSlotsView> var3, boolean var4
   );

   IRecipeSlotsView createRecipeSlotsView(List<IRecipeSlotView> var1);

   IRecipeSlotView copyWithIngredients(IRecipeSlotView var1, List<ItemStack> var2);

   boolean recipeTransferHasServerSupport();

   Map<Integer, Ingredient> getGuiSlotIndexToIngredientMap(RecipeHolder<CraftingRecipe> var1);
}
