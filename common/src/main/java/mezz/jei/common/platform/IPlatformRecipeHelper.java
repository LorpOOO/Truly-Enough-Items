package mezz.jei.common.platform;

import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.SmithingRecipe;

public interface IPlatformRecipeHelper {
   Ingredient getBase(SmithingRecipe recipe);

   Ingredient getAddition(SmithingRecipe recipe);

   Ingredient getTemplate(SmithingRecipe recipe);
}
