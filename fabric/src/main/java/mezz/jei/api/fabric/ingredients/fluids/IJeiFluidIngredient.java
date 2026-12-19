package mezz.jei.api.fabric.ingredients.fluids;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.NonExtendable
public interface IJeiFluidIngredient {
	FluidVariant getFluidVariant();

	long getAmount();
}
