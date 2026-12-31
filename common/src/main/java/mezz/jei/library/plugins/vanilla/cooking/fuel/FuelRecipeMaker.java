package mezz.jei.library.plugins.vanilla.cooking.fuel;

import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import mezz.jei.api.recipe.vanilla.IJeiFuelingRecipe;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.world.item.ItemStack;

public final class FuelRecipeMaker {
   private FuelRecipeMaker() {
   }

   public static List<IJeiFuelingRecipe> getFuelRecipes(IIngredientManager ingredientManager) {
      List<IJeiFuelingRecipe> out = new ArrayList<>();

      for (ItemStack stack : ingredientManager.getAllItemStacks()) {
         int time = Services.PLATFORM.burnTime(stack);
         if (time > 0) {
            out.add(new FuelingRecipe(List.of(stack), time));
         }
      }

      out.sort(Comparator.comparingInt(IJeiFuelingRecipe::getBurnTime));
      return out;
   }
}
