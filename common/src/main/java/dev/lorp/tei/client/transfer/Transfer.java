package dev.lorp.tei.client.transfer;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public interface Transfer {
   boolean canCraft();

   List<Component> tooltip();

   default void renderFeedback(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
   }

   default int buttonColor() {
      return 0;
   }

   boolean craft(int var1, Transfer.Destination var2);

   default long batches() {
      return -1L;
   }

   public static enum Destination {
      NONE,
      CURSOR,
      INVENTORY;
   }
}
