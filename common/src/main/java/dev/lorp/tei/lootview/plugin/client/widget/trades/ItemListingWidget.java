package dev.lorp.tei.lootview.plugin.client.widget.trades;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListNode;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;
import dev.lorp.tei.lootview.plugin.client.widget.ItemWidget;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class ItemListingWidget implements IWidget {
   private final List<IWidget> widgets;
   private final RelativeRect bounds;

   public ItemListingWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      ListNode node = (ListNode)entry;
      this.widgets = new ArrayList<>();
      this.addWidget(utils, rect, node.nodes().get(0), 0, maxWidth);
      this.addWidget(utils, rect, node.nodes().get(1), 20, maxWidth);
      this.widgets.add(WidgetUtils.getArrowWidget(new RelativeRect(40, 0, 24, 18, rect), entry));
      this.addWidget(utils, rect, node.nodes().get(2), 66, maxWidth);
      this.bounds = rect;
      this.bounds.setDimensions(maxWidth, 18);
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

   @NotNull
   @Override
   public List<Component> getTooltipComponents(int mouseX, int mouseY) {
      List<Component> components = new LinkedList<>();

      for (IWidget widget : this.widgets) {
         RelativeRect b = widget.getRect();
         if (b.contains(mouseX, mouseY)) {
            components.addAll(widget.getTooltipComponents(mouseX, mouseY));
         }
      }

      return components;
   }

   @Override
   public void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
      for (IWidget widget : this.widgets) {
         widget.render(guiGraphics, mouseX, mouseY);
      }
   }

   private void addWidget(IWidgetUtils utils, RelativeRect rect, IDataNode node, int offsetX, int maxWidth) {
      this.widgets.add(new ItemWidget(utils, node, new RelativeRect(offsetX, 0, 18, 18, rect), maxWidth));
   }
}
