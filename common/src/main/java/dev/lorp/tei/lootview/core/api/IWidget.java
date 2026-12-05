package dev.lorp.tei.lootview.core.api;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public interface IWidget {
   int PADDING = 2;

   @NotNull
   RelativeRect getRect();

   @NotNull
   WidgetDirection getDirection();

   default void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
   }

   @NotNull
   default List<Component> getTooltipComponents(int mouseX, int mouseY) {
      return List.of();
   }
}
