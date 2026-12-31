package mezz.jei.library.plugins.vanilla.anvil;

import java.util.List;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.recipe.category.extensions.vanilla.smithing.ISmithingCategoryExtension;
import mezz.jei.common.platform.IPlatformRecipeHelper;
import mezz.jei.library.util.RecipeUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;

public abstract class SmithingCategoryExtension<R extends SmithingRecipe> implements ISmithingCategoryExtension<R> {
   private final IPlatformRecipeHelper recipeHelper;

   public SmithingCategoryExtension(IPlatformRecipeHelper recipeHelper) {
      this.recipeHelper = recipeHelper;
   }

   @Override
   public <T extends IIngredientAcceptor<T>> void setTemplate(R recipe, T ingredientAcceptor) {
      ingredientAcceptor.addIngredients(this.recipeHelper.getTemplate(recipe));
   }

   @Override
   public <T extends IIngredientAcceptor<T>> void setBase(R recipe, T ingredientAcceptor) {
      ingredientAcceptor.addIngredients(this.recipeHelper.getBase(recipe));
   }

   @Override
   public <T extends IIngredientAcceptor<T>> void setAddition(R recipe, T ingredientAcceptor) {
      ingredientAcceptor.addIngredients(this.recipeHelper.getAddition(recipe));
   }

   @Override
   public <T extends IIngredientAcceptor<T>> void setOutput(R recipe, T ingredientAcceptor) {
      ItemStack addition = stacks(this.recipeHelper.getAddition(recipe)).getFirst();

      for (ItemStack template : stacks(this.recipeHelper.getTemplate(recipe))) {
         for (ItemStack base : stacks(this.recipeHelper.getBase(recipe))) {
            if (!base.isEmpty()) {
               ingredientAcceptor.addItemStack(RecipeUtil.assembleResultItem(new SmithingRecipeInput(template, base, addition), recipe));
            }
         }
      }
   }

   private static List<ItemStack> stacks(Ingredient ingredient) {
      ItemStack[] items = ingredient.getItems();
      return items.length == 0 ? List.of(ItemStack.EMPTY) : List.of(items);
   }
}
