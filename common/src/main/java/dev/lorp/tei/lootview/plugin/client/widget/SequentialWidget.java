package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListWidget;

public class SequentialWidget extends ListWidget {
   public SequentialWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      super(utils, entry, rect, maxWidth);
   }

   @Override
   public IWidget getLootGroupWidget(RelativeRect rect, IDataNode entry) {
      // No marker: the entries hang straight off the parent line.
      return null;
   }
}
