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
import org.jetbrains.annotations.Nullable;

public class MissingWidget implements IWidget {
   // A "missing" entry's tooltip is the server's dump of a loot entry the client has no widget for; some are thousands of
   // lines. Built when hovered (the node is kept anyway) and cut to a readable length: building them all up front held
   // about 3 million text components on the Fallen Eden TEST server.
   private static final int MAX_LINES = 40;
   @Nullable
   private final IDataNode entry;
   @Nullable
   private List<Component> components;
   private final RelativeRect bounds;
   private final IWidget widget;

   public MissingWidget(IWidgetUtils ignoredUtils, IDataNode entry, RelativeRect rect, int ignoredMaxWidth) {
      this.bounds = rect;
      this.bounds.setDimensions(18, 18);
      this.entry = entry;
      this.widget = WidgetUtils.getMissingWidget(rect);
   }

   public MissingWidget(RelativeRect rect) {
      this.bounds = rect;
      this.bounds.setDimensions(18, 18);
      this.entry = null;
      this.widget = WidgetUtils.getMissingWidget(rect);
   }

   private List<Component> build() {
      List<Component> out = new ArrayList<>();
      out.add(Component.translatable(Lang.Group.MISSING.singular()));
      if (this.entry != null) {
         List<Component> lines = CoreTooltipUtils.toComponents(this.entry.getTooltip(), 0, false);
         if (lines.size() > MAX_LINES) {
            out.addAll(lines.subList(0, MAX_LINES));
            out.add(Component.literal("… +" + (lines.size() - MAX_LINES)).withStyle(net.minecraft.ChatFormatting.GRAY));
         } else {
            out.addAll(lines);
         }
      }

      return out;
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
      List<Component> c = this.components;
      if (c == null) {
         c = this.build();
         this.components = c;
      }

      return c;
   }

   @Override
   public void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
      this.widget.render(guiGraphics, mouseX, mouseY);
   }
}
