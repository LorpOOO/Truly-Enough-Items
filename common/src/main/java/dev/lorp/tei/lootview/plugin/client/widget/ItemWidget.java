package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.plugin.common.nodes.ItemNode;
import org.jetbrains.annotations.NotNull;

public class ItemWidget implements IWidget {
   private final RelativeRect bounds;

   public ItemWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int ignoredMaxWidth) {
      ItemNode node = (ItemNode)entry;
      utils.addSlotWidget(node.getModifiedItem(), node, rect);
      this.bounds = rect;
      this.bounds.setDimensions(18, 18);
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
}
