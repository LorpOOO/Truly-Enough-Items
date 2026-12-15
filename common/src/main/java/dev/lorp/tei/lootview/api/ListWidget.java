package dev.lorp.tei.lootview.api;

import com.mojang.math.Divisor;
import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import it.unimi.dsi.fastutil.ints.IntIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class ListWidget implements IWidget {
   public static final ResourceLocation TEXTURE_LOC = ResourceLocation.fromNamespaceAndPath("tei", "textures/gui/widgets.png");
   public static final int GROUP_WIDGET_WIDTH = 7;
   public static final int GROUP_WIDGET_HEIGHT = 18;
   private final List<IWidget> widgets;
   private final RelativeRect bounds;
   private final int groupWidgetWidth;

   public ListWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      this(utils, entry, rect, maxWidth, entry);
   }

   public ListWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth, IDataNode tooltipNode) {
      IWidget groupWidget = this.getLootGroupWidget(rect, tooltipNode);
      boolean hasGroupWidget = groupWidget != null;
      List<IWidget> children = null;
      this.groupWidgetWidth = hasGroupWidget ? groupWidget.getRect().getWidth() : 0;
      this.bounds = rect;
      if (hasGroupWidget) {
         children = new ArrayList<>();
         children.add(groupWidget);
      }

      if (entry instanceof ListNode listNode) {
         int gap = hasGroupWidget ? 2 : 0;
         int offset = this.groupWidgetWidth + gap;
         RelativeRect subRect = new RelativeRect(offset, 0, rect.getWidth() - offset, 0, rect);
         List<IDataNode> nodes = listNode.nodes();
         if (!nodes.isEmpty()) {
            List<IWidget> widgetList = utils.createWidgets(utils, nodes, subRect, maxWidth);
            if (children != null) {
               children.addAll(widgetList);
            } else {
               children = new ArrayList<>(widgetList);
            }

            this.bounds.setDimensions(subRect.getWidth() + offset, subRect.getHeight());
         } else {
            this.bounds.setDimensions(subRect.getWidth() + offset, 18);
         }
      } else {
         this.bounds.setDimensions(7, 18);
      }

      this.widgets = children != null ? children : Collections.emptyList();
   }

   @Nullable
   public abstract IWidget getLootGroupWidget(RelativeRect var1, IDataNode var2);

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
      int lastY = 0;
      WidgetDirection lastDirection = null;

      for (IWidget widget : this.widgets) {
         widget.render(guiGraphics, mouseX, mouseY);
         WidgetDirection direction = widget.getDirection();
         if (direction == WidgetDirection.VERTICAL || lastDirection != null && direction != lastDirection) {
            lastY = Math.max(lastY, widget.getRect().getY());
         }

         lastDirection = direction;
      }

      if (this.groupWidgetWidth <= 0) {
         // No group marker (pools): its entries hang straight off the parent's line.
         return;
      }

      int top = this.bounds.getY() + 18;
      int height = lastY - this.bounds.getY() - 9;
      blitRepeating(guiGraphics, this.bounds.getX() + this.groupWidgetWidth / 2, top, 2, height, 0, 0, 2, 18);
      lastDirection = null;

      for (IWidget widget : this.widgets) {
         WidgetDirection direction = widget.getDirection();
         if ((direction == WidgetDirection.VERTICAL || lastDirection != null && direction != lastDirection) && widget.getRect().getOffsetY() > 0) {
            blitRepeating(
               guiGraphics,
               (int)((double)this.bounds.getX() + Math.floor((double)this.groupWidgetWidth / 2.0) + 1.0),
               widget.getRect().getY() + 8,
               (int)(Math.ceil((double)this.groupWidgetWidth / 2.0) - 1.0),
               2,
               2,
               0,
               18,
               2
            );
         }

         lastDirection = direction;
      }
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

   private static void blitRepeating(
      GuiGraphics guiGraphics, int pTargetX, int pTargetY, int pTargetWidth, int pTargetHeight, int pSourceX, int pSourceY, int pSourceWidth, int pSourceHeight
   ) {
      int i = pTargetX;
      IntIterator intiterator = slices(pTargetWidth, pSourceWidth);

      while (intiterator.hasNext()) {
         int j = intiterator.nextInt();
         int k = (pSourceWidth - j) / 2;
         int l = pTargetY;
         IntIterator iterator = slices(pTargetHeight, pSourceHeight);

         while (iterator.hasNext()) {
            int i1 = iterator.nextInt();
            int j1 = (pSourceHeight - i1) / 2;
            guiGraphics.blit(TEXTURE_LOC, i, l, pSourceX + k + 112, pSourceY + j1, j, i1);
            l += i1;
         }

         i += j;
      }
   }

   @NotNull
   private static IntIterator slices(int p_282197_, int p_282161_) {
      int i = Mth.positiveCeilDiv(p_282197_, p_282161_);
      return new Divisor(p_282197_, i);
   }
}
