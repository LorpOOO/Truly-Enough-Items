package dev.lorp.tei.lootview.display;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.lorp.tei.client.HiddenStacks;
import dev.emi.emi.api.widget.SlotWidget;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public class LootSlotWidget extends SlotWidget {
   @Nullable
   private Component count;
   private boolean isRange = false;
   private final IDataNode entry;

   @Override
   protected void addSlotTooltip(List<ClientTooltipComponent> list) {
      WidgetUtils.tooltipLines(this.entry.getTooltip()).forEach(c -> list.add(ClientTooltipComponent.create(c.getVisualOrderText())));
      super.addSlotTooltip(list);
   }

   public LootSlotWidget(IDataNode entry, EmiIngredient ingredient, int x, int y, RangeValue count) {
      super(ingredient, x, y);
      this.entry = entry;
      this.setCount(count);
   }

   private boolean hidden;
   private int checkedAt = Integer.MIN_VALUE;

   private boolean hidden() {
      int stamp = HiddenStacks.stamp();
      if (stamp != this.checkedAt) {
         List<EmiStack> stacks = this.getStack().getEmiStacks();
         this.hidden = !stacks.isEmpty() && stacks.stream().allMatch(s -> HiddenStacks.absentFromRecipes(s.getItemStack()));
         this.checkedAt = stamp;
      }

      return this.hidden;
   }

   @Override
   public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      if (!this.hidden()) {
         super.render(draw, mouseX, mouseY, delta);
      }
   }

   @Override
   public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
      return this.hidden() ? List.of() : super.getTooltip(mouseX, mouseY);
   }

   @Override
   public boolean mouseClicked(int mouseX, int mouseY, int button) {
      return !this.hidden() && super.mouseClicked(mouseX, mouseY, button);
   }

   @Override
   public void drawOverlay(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      if (this.count != null) {
         Font font = Minecraft.getInstance().font;
         PoseStack stack = draw.pose();
         stack.pushPose();
         if (this.isRange) {
            stack.translate((float)(this.x + 17), (float)(this.y + 13), 200.0F);
            stack.pushPose();
            stack.scale(0.5F, 0.5F, 0.5F);
            draw.drawString(font, this.count, -font.width(this.count), 0, 16777215, false);
            stack.popPose();
         } else {
            stack.translate((float)(this.x + 18), (float)(this.y + 10), 200.0F);
            draw.drawString(font, this.count, -font.width(this.count), 0, 16777215, true);
         }

         stack.popPose();
      }

      super.drawOverlay(draw, mouseX, mouseY, delta);
   }

   private void setCount(RangeValue count) {
      if (count.isRange() || count.min() > 1.0F) {
         this.count = Component.literal(count.toIntString());
         this.isRange = count.isRange();
      }
   }
}
