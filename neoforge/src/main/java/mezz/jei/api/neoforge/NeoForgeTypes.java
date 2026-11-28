package mezz.jei.api.neoforge;

import java.util.Optional;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class NeoForgeTypes {
   public static final IIngredientTypeWithSubtypes<Fluid, FluidStack> FLUID_STACK = new IIngredientTypeWithSubtypes<Fluid, FluidStack>() {
      @Override
      public String getUid() {
         return "fluid_stack";
      }

      @Override
      public Class<? extends FluidStack> getIngredientClass() {
         return FluidStack.class;
      }

      @Override
      public Optional<FluidStack> getRepresentativeIngredient() {
         return Optional.of(new FluidStack(Fluids.WATER, 1000));
      }

      @Override
      public Class<? extends Fluid> getIngredientBaseClass() {
         return Fluid.class;
      }

      public Fluid getBase(FluidStack ingredient) {
         return ingredient.getFluid();
      }

      public FluidStack getDefaultIngredient(Fluid base) {
         return new FluidStack(base, 1000);
      }
   };

   private NeoForgeTypes() {
   }
}
