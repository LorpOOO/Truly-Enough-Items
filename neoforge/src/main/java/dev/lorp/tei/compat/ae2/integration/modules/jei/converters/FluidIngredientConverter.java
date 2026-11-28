package dev.lorp.tei.compat.ae2.integration.modules.jei.converters;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.GenericStack;
import com.google.common.primitives.Ints;
import dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverter;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.neoforge.NeoForgeTypes;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public class FluidIngredientConverter implements IngredientConverter<FluidStack> {
   @Override
   public IIngredientType<FluidStack> getIngredientType() {
      return NeoForgeTypes.FLUID_STACK;
   }

   @Nullable
   public FluidStack getIngredientFromStack(GenericStack stack) {
      return stack.what() instanceof AEFluidKey fluidKey ? fluidKey.toStack(Math.max(1, Ints.saturatedCast(stack.amount()))) : null;
   }

   @Nullable
   public GenericStack getStackFromIngredient(FluidStack ingredient) {
      return GenericStack.fromFluidStack(ingredient);
   }
}
