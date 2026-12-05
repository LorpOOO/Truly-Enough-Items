package dev.lorp.tei.lootview.plugin.client.widget.trades;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListWidget;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;
import org.jetbrains.annotations.Nullable;

public class TradeWidget extends ListWidget {
   public TradeWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      super(utils, entry, rect, maxWidth);
   }

   @Nullable
   @Override
   public IWidget getLootGroupWidget(RelativeRect rect, IDataNode entry) {
      return WidgetUtils.getAllWidget(rect, entry);
   }
}
