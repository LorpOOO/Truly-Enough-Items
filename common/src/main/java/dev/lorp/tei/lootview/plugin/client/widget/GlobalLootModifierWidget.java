package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListWidget;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class GlobalLootModifierWidget implements IWidget {
   private final RelativeRect bounds;
   private final IWidget widget;

   public GlobalLootModifierWidget(IWidgetUtils ignoredUtils, IDataNode entry, RelativeRect rect, int ignoredMaxWidth) {
      this.bounds = rect;
      this.widget = getGlobalLootModifierWidget(this.bounds, entry);
      this.bounds.setDimensions(this.widget.getRect().getWidth(), this.widget.getRect().getHeight());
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

   @NotNull
   private static IWidget getGlobalLootModifierWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(ListWidget.TEXTURE_LOC, new RelativeRect(0, 0, 18, 18, rect), 84, 0);
      widget.tooltipText(node.getTooltip());
      return widget;
   }
}
