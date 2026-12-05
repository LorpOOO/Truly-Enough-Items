package mezz.jei.api.recipe.category.extensions.vanilla.cooking;

import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

@FunctionalInterface
public interface ICookingCategoryExtension<R> {
   void setRecipe(R var1, IRecipeLayoutBuilder var2, IRecipeSlotBuilder var3, IRecipeSlotBuilder var4, IFocusGroup var5);

   @Nullable
   default Ingredient getFuel(R recipe, @Nullable Ingredient fuel) {
      return fuel;
   }

   default ItemStack getFuelOutput(R recipe, ItemStack fuelOutput) {
      return fuelOutput;
   }

   default int getCookingTime(R recipe, int cookingTime) {
      return cookingTime;
   }

   default float getExperience(R recipe, float experience) {
      return experience;
   }

   default boolean isHandled(R recipe) {
      return true;
   }

   default void createRecipeExtras(R recipe, IRecipeExtrasBuilder builder, IFocusGroup focuses) {
   }

   default void onDisplayedIngredientsUpdate(R recipe, List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
   }

   @Nullable
   default List<ResourceLocation> getSourceRecipeIds(R recipe) {
      return null;
   }
}
