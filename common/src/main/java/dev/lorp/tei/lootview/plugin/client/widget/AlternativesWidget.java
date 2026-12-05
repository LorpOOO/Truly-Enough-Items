package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListWidget;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;

public class AlternativesWidget extends ListWidget {
   public AlternativesWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      super(utils, entry, rect, maxWidth);
   }

   @Override
   public IWidget getLootGroupWidget(RelativeRect rect, IDataNode entry) {
      return WidgetUtils.getAlternativesWidget(rect, entry);
   }
}
