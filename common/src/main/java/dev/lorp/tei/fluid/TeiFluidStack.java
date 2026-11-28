package dev.lorp.tei.fluid;

import dev.lorp.tei.platform.Services;
import java.util.Objects;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

public final class TeiFluidStack {
   public static final TeiFluidStack EMPTY = new TeiFluidStack(Fluids.EMPTY, 0L, DataComponentPatch.EMPTY);
   private final Fluid fluid;
   private final long amount;
   private final DataComponentPatch components;

   public TeiFluidStack(Fluid fluid, long amount) {
      this(fluid, amount, DataComponentPatch.EMPTY);
   }

   public TeiFluidStack(Fluid fluid, long amount, DataComponentPatch components) {
      this.fluid = fluid == null ? Fluids.EMPTY : fluid;
      this.amount = amount;
      this.components = components == null ? DataComponentPatch.EMPTY : components;
   }

   public TeiFluidStack(Holder<Fluid> fluid, long amount, DataComponentPatch components) {
      this((Fluid)fluid.value(), amount, components);
   }

   public Fluid getFluid() {
      return this.isEmpty() ? Fluids.EMPTY : this.fluid;
   }

   public int getAmount() {
      return (int)Math.min(2147483647L, Math.max(0L, this.amount));
   }

   public long getAmountLong() {
      return this.amount;
   }

   public DataComponentPatch getComponentsPatch() {
      return this.components;
   }

   public boolean isEmpty() {
      return this.fluid == Fluids.EMPTY || this.amount <= 0L;
   }

   public TeiFluidStack copy() {
      return new TeiFluidStack(this.fluid, this.amount, this.components);
   }

   public TeiFluidStack copyWithAmount(long newAmount) {
      return new TeiFluidStack(this.fluid, newAmount, this.components);
   }

   public Component getHoverName() {
      return Services.PLATFORM.fluidName(this);
   }

   public static boolean isSameFluid(TeiFluidStack a, TeiFluidStack b) {
      return a.getFluid() == b.getFluid();
   }

   public static boolean isSameFluidSameComponents(TeiFluidStack a, TeiFluidStack b) {
      return a.getFluid() == b.getFluid() && Objects.equals(a.components, b.components);
   }

   @Override
   public String toString() {
      return this.amount + " " + BuiltInRegistries.FLUID.getKey(this.fluid);
   }
}
