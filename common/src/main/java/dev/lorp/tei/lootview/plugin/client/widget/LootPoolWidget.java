package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListWidget;

public class LootPoolWidget extends ListWidget {
   public LootPoolWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      super(utils, entry, rect, maxWidth);
   }

   @Override
   public IWidget getLootGroupWidget(RelativeRect rect, IDataNode entry) {
      // No "?" in front of a pool: what it picks and how often is already on its items.
      return null;
   }
}
