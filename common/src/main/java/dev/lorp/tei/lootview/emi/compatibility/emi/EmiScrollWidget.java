package dev.lorp.tei.lootview.emi.compatibility.emi;

import dev.lorp.tei.lootview.core.api.Rect;
import dev.lorp.tei.lootview.compatibility.common.AbstractScrollWidget;
import dev.lorp.tei.lootview.emi.compatibility.IMouseEvents;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public class EmiScrollWidget extends Widget implements IMouseEvents {
   private final AbstractScrollWidget scrollWidget;
   private final List<Widget> widgets;
   private final Bounds bounds;

   public EmiScrollWidget(Rect rect, int contentHeight, final List<Widget> widgets) {
      this.widgets = widgets;
      this.bounds = new Bounds(rect.x(), rect.y(), rect.width(), rect.height());
      this.scrollWidget = new AbstractScrollWidget(rect, contentHeight) {
         @Override
         public void renderWidgets(GuiGraphics guiGraphics, double mouseX, double mouseY) {
            for (Widget widget : widgets) {
               widget.render(guiGraphics, (int)mouseX, (int)mouseY, 0.0F);
            }
         }
      };
   }

   @Override
   public boolean onMouseScrolled(double mouseX, double mouseY, double scrollDeltaY) {
      return this.scrollWidget.onMouseScrolled(mouseX, mouseY, scrollDeltaY);
   }

   @Override
   public boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
      return this.scrollWidget.onMouseDragged(mouseX, mouseY, button);
   }

   @Override
   public boolean mouseClicked(int mouseX, int mouseY, int button) {
      if (this.scrollWidget.onScrollbarClicked((double)mouseX, (double)mouseY, button)) {
         return true;
      } else {
         if (this.bounds.contains(mouseX, mouseY)) {
            float scrollAmount = this.scrollWidget.getScrollAmount();

            for (Widget widget : this.widgets) {
               Bounds b = widget.getBounds();
               if (b.contains(mouseX, (int)((float)mouseY + scrollAmount)) && widget.mouseClicked(mouseX, (int)((float)mouseY + scrollAmount), button)) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   @Override
   public Bounds getBounds() {
      return this.bounds;
   }

   @Override
   public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      this.scrollWidget.render(draw, (double)mouseX, (double)mouseY);
   }

   @Override
   public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
      List<ClientTooltipComponent> components = new LinkedList<>();
      float scrollAmount = this.scrollWidget.getScrollAmount();

      for (Widget widget : this.widgets) {
         Bounds b = widget.getBounds();
         if (b.contains(mouseX, (int)((float)mouseY + scrollAmount))) {
            components.addAll(widget.getTooltip(mouseX, (int)((float)mouseY + scrollAmount)));
         }
      }

      return components;
   }
}
