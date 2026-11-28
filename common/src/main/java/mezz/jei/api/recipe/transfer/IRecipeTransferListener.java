package mezz.jei.api.recipe.transfer;

public interface IRecipeTransferListener {
   default void beforeRecipeTransfer(IRecipeTransferContext<?, ?> context) {
   }

   default void afterRecipeTransfer(IRecipeTransferContext<?, ?> context, RecipeTransferResult result) {
   }
}
