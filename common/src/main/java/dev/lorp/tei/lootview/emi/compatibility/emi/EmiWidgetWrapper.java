package dev.lorp.tei.lootview.emi.compatibility.emi;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public class EmiWidgetWrapper extends Widget {
   private final IWidget widget;
   private final Bounds bounds;

   public EmiWidgetWrapper(IWidget widget) {
      RelativeRect rect = widget.getRect();
      this.widget = widget;
      this.bounds = new Bounds(rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight());
   }

   @Override
   public Bounds getBounds() {
      return this.bounds;
   }

   @Override
   public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float v) {
      this.widget.render(guiGraphics, mouseX, mouseY);
   }

   @Override
   public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
      return this.widget.getTooltipComponents(mouseX, mouseY).stream().map(t -> ClientTooltipComponent.create(t.getVisualOrderText())).toList();
   }
}
