package mezz.jei.api.recipe.vanilla;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IJeiBrewingRecipe {
   @Unmodifiable
   List<ItemStack> getPotionInputs();

   @Unmodifiable
   List<ItemStack> getIngredients();

   ItemStack getPotionOutput();

   int getBrewingSteps();

   @Nullable
   ResourceLocation getUid();
}
