package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.core.tooltip.CoreTooltipUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.language.Lang;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class MissingWidget implements IWidget {
   private final List<Component> components;
   private final RelativeRect bounds;
   private final IWidget widget;

   public MissingWidget(IWidgetUtils ignoredUtils, IDataNode entry, RelativeRect rect, int ignoredMaxWidth) {
      this.bounds = rect;
      this.bounds.setDimensions(18, 18);
      this.components = new ArrayList<>();
      this.widget = WidgetUtils.getMissingWidget(rect);
      this.components.add(Component.translatable(Lang.Group.MISSING.singular()));
      this.components.addAll(CoreTooltipUtils.toComponents(entry.getTooltip(), 0, false));
   }

   public MissingWidget(RelativeRect rect) {
      this.bounds = rect;
      this.bounds.setDimensions(18, 18);
      this.components = List.of(Component.translatable(Lang.Group.MISSING.singular()));
      this.widget = WidgetUtils.getMissingWidget(rect);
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

   @NotNull
   @Override
   public List<Component> getTooltipComponents(int mouseX, int mouseY) {
      return this.components;
   }

   @Override
   public void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
      this.widget.render(guiGraphics, mouseX, mouseY);
   }
}
