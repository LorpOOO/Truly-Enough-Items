package mezz.jei.api.recipe.category.extensions.vanilla.crafting;

import net.minecraft.world.item.crafting.CraftingRecipe;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IExtendableCraftingRecipeCategory {
   <R extends CraftingRecipe> void addExtension(Class<? extends R> var1, ICraftingCategoryExtension<R> var2);
}
