package mezz.jei.api.recipe.category.extensions.vanilla.smithing;

import net.minecraft.world.item.crafting.SmithingRecipe;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IExtendableSmithingRecipeCategory {
   <R extends SmithingRecipe> void addExtension(Class<? extends R> var1, ISmithingCategoryExtension<R> var2);
}
