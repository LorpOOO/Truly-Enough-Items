package dev.lorp.tei.client.transfer;

import dev.lorp.tei.api.TeiDisplay;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jetbrains.annotations.Nullable;

public interface TransferHandler {
   @Nullable
   Transfer find(AbstractContainerScreen<?> var1, TeiDisplay var2);

   default boolean alwaysShows(TeiDisplay display) {
      return false;
   }
}
