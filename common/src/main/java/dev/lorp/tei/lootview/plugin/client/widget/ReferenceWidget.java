package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListNode;
import dev.lorp.tei.lootview.plugin.common.nodes.ReferenceNode;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class ReferenceWidget implements IWidget {
   private final RelativeRect bounds;
   private final IWidget widget;

   public ReferenceWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      if (entry instanceof ListNode listNode && !listNode.nodes().isEmpty()) {
         this.widget = new LootTableWidget(utils, ((ReferenceNode)entry).nodes().getFirst(), rect, maxWidth, entry);
      } else {
         this.widget = new MissingWidget(rect);
      }

      this.bounds = this.widget.getRect();
   }

   @NotNull
   @Override
   public RelativeRect getRect() {
      return this.bounds;
   }

   @NotNull
   @Override
   public WidgetDirection getDirection() {
      return WidgetDirection.VERTICAL;
   }

   @Override
   public void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
      this.widget.render(guiGraphics, mouseX, mouseY);
   }

   @NotNull
   @Override
   public List<Component> getTooltipComponents(int mouseX, int mouseY) {
      return this.widget.getTooltipComponents(mouseX, mouseY);
   }
}
