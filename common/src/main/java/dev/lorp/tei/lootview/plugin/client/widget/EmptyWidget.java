package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class EmptyWidget implements IWidget {
   private final RelativeRect bounds;
   private final IWidget widget;

   public EmptyWidget(IWidgetUtils ignoredUtils, IDataNode entry, RelativeRect rect, int ignoredMaxWidth) {
      this.bounds = rect;
      // The chest has no slot frame of its own: 2px of air keep it off the framed slots that follow it.
      this.bounds.setDimensions(20, 18);
      this.widget = WidgetUtils.getEmptyWidget(rect, entry);
   }

   @NotNull
   @Override
   public RelativeRect getRect() {
      return this.bounds;
   }

   @NotNull
   @Override
   public WidgetDirection getDirection() {
      return WidgetDirection.HORIZONTAL;
   }

   @NotNull
   @Override
   public List<Component> getTooltipComponents(int mouseX, int mouseY) {
      return this.widget.getTooltipComponents(mouseX, mouseY);
   }

   @Override
   public void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
      this.widget.render(guiGraphics, mouseX, mouseY);
   }
}
