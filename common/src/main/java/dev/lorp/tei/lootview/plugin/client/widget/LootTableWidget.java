package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListWidget;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;

public class LootTableWidget extends ListWidget {
   public LootTableWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      super(utils, entry, rect, maxWidth);
   }

   public LootTableWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth, IDataNode tooltipNode) {
      super(utils, entry, rect, maxWidth, tooltipNode);
   }

   @Override
   public IWidget getLootGroupWidget(RelativeRect rect, IDataNode entry) {
      return WidgetUtils.getAllWidget(rect, entry);
   }
}
