package dev.lorp.tei.client;

import java.text.DecimalFormat;
import net.minecraft.network.chat.Component;

public final class FluidAmounts {
   private static final DecimalFormat FORMAT = new DecimalFormat("0.##");
   private static final int DROPLETS_PER_MB = 81;

   private FluidAmounts() {
   }

   public static Component text(long millibuckets) {
      return text((double)millibuckets);
   }

   public static Component text(double millibuckets) {
      TeiConfig.FluidUnit unit = TeiConfig.FLUID_UNIT.get();

      return switch (unit) {
         case LITERS -> Component.translatable("tei.fluid.amount.liters", new Object[]{FORMAT.format((long)millibuckets)});
         case MILLIBUCKETS -> Component.translatable("tei.fluid.amount.millibuckets", new Object[]{FORMAT.format((long)millibuckets)});
         case DROPLETS -> Component.translatable("tei.fluid.amount.droplets", new Object[]{FORMAT.format((long)(millibuckets * 81.0))});
      };
   }

   public static String string(long millibuckets) {
      return text(millibuckets).getString();
   }
}
