package dev.lorp.tei.lootview.plugin.client.widget.trades;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListWidget;
import org.jetbrains.annotations.Nullable;

public class TradeLevelWidget extends ListWidget {
   public TradeLevelWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      super(utils, entry, rect, maxWidth);
   }

   @Nullable
   @Override
   public IWidget getLootGroupWidget(RelativeRect rect, IDataNode entry) {
      // No marker: the trades hang straight off the parent line.
      return null;
   }
}
