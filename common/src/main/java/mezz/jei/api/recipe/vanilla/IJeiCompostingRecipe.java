package mezz.jei.api.recipe.vanilla;

import java.util.List;
import javax.annotation.Nonnegative;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Unmodifiable;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IJeiCompostingRecipe {
   @Unmodifiable
   List<ItemStack> getInputs();

   @Nonnegative
   float getChance();

   ResourceLocation getUid();
}
