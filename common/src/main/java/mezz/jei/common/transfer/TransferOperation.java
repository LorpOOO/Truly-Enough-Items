package mezz.jei.common.transfer;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

public record TransferOperation(int inventorySlotId, int craftingSlotId, int count) {
   public TransferOperation {
      if (count < 1) {
         throw new IllegalArgumentException("Transfer operation count must be positive");
      }
   }

   public TransferOperation(int inventorySlotId, int craftingSlotId) {
      this(inventorySlotId, craftingSlotId, 1);
   }

   public Slot inventorySlot(AbstractContainerMenu container) {
      return container.getSlot(this.inventorySlotId);
   }

   public Slot craftingSlot(AbstractContainerMenu container) {
      return container.getSlot(this.craftingSlotId);
   }
}
