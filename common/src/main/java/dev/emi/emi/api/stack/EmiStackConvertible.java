package dev.emi.emi.api.stack;

import org.jetbrains.annotations.ApiStatus.Experimental;

@Experimental
public interface EmiStackConvertible {
   @Experimental
   default EmiStack emi() {
      throw new IllegalStateException();
   }

   @Experimental
   default EmiStack emi(long amount) {
      throw new IllegalStateException();
   }
}
