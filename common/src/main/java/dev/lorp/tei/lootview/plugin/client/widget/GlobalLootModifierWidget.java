package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.api.ListWidget;
import dev.lorp.tei.lootview.plugin.common.nodes.GlobalLootModifierNode;
import com.mojang.datafixers.util.Either;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class GlobalLootModifierWidget implements IWidget {
   private static final net.minecraft.world.item.ItemStack RULE_ICON = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WRITABLE_BOOK);
   private final RelativeRect bounds;
   private final IWidget widget;

   public GlobalLootModifierWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      this.bounds = rect;
      List<net.minecraft.world.item.Item> items = entry instanceof GlobalLootModifierNode glm ? glm.items() : List.of();
      if (!items.isEmpty()) {
         // The rule's items as ordinary slots, the rule in their tooltip.
         GlobalLootModifierNode glm = (GlobalLootModifierNode)entry;
         int cols = Math.max(1, Math.min(items.size(), maxWidth / 18));

         for (int i = 0; i < items.size(); i++) {
            net.minecraft.world.item.Item item = items.get(i);
            utils.addSlotWidget(
               Either.left(new net.minecraft.world.item.ItemStack(item)), glm.itemNode(item), new RelativeRect(i % cols * 18, i / cols * 18, 18, 18, rect)
            );
         }

         this.widget = null;
         this.bounds.setDimensions(cols * 18, (items.size() + cols - 1) / cols * 18);
      } else {
         this.widget = getGlobalLootModifierWidget(this.bounds, entry);
         this.bounds.setDimensions(this.widget.getRect().getWidth(), this.widget.getRect().getHeight());
      }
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
      if (this.widget != null) {
         this.widget.render(guiGraphics, mouseX, mouseY);
      }
   }

   @NotNull
   @Override
   public List<Component> getTooltipComponents(int mouseX, int mouseY) {
      return this.widget != null ? this.widget.getTooltipComponents(mouseX, mouseY) : List.of();
   }

   @NotNull
   private static IWidget getGlobalLootModifierWidget(RelativeRect rect, IDataNode node) {
      // A rule with no item of its own: a written book (a mod's rule, explained in the tooltip) rather than "GLM".
      TextureWidget widget = new TextureWidget(ListWidget.TEXTURE_LOC, new RelativeRect(0, 0, 18, 18, rect), 0, 0) {
         @Override
         public void render(GuiGraphics draw, int mouseX, int mouseY) {
            draw.renderFakeItem(RULE_ICON, this.rect.getX() + 1, this.rect.getY() + 1);
         }
      };
      widget.tooltipText(node.getTooltip());
      return widget;
   }
}
