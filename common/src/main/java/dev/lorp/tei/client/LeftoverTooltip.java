package dev.lorp.tei.client;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.core.Reuse;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public record LeftoverTooltip(List<LeftoverTooltip.Row> rows) implements ClientTooltipComponent {
   private static final int ROW = 18;
   private static final int RESULT_X = 36;
   private static final int MAX_ROWS = 4;
   private static final int MAX_STACKS = 64;
   private static final int RED = 0xFFFF5555;

   public record Row(List<ItemStack> used, ItemStack left, int wear) {
   }

   @Nullable
   public static LeftoverTooltip of(TeiDisplay d, TeiSlot slot, List<ItemStack> stacks) {
      List<LeftoverTooltip.Row> rows = new ArrayList<>();
      for (ItemStack st : stacks.subList(0, Math.min(MAX_STACKS, stacks.size()))) {
         ItemStack used = Reuse.fresh(st);
         Reuse tool = Reuse.tool(d, slot, st);
         ItemStack left = tool != null ? used : Reuse.remainder(d, slot, st);
         if (!used.isEmpty() && !left.isEmpty()) {
            Reuse reuse = tool != null ? tool : Reuse.between(used, left);
            add(rows, used, left.copy(), reuse == null ? 0 : reuse.wear());
         }
      }

      return rows.isEmpty() ? null : new LeftoverTooltip(List.copyOf(rows.subList(0, Math.min(MAX_ROWS, rows.size()))));
   }

   private static void add(List<LeftoverTooltip.Row> rows, ItemStack used, ItemStack left, int wear) {
      for (LeftoverTooltip.Row r : rows) {
         if (r.wear() == wear && (wear > 0 || ItemStack.isSameItemSameComponents(r.left(), left))) {
            r.used().add(used);
            return;
         }
      }

      rows.add(new LeftoverTooltip.Row(new ArrayList<>(List.of(used)), left, wear));
   }

   @Override
   public int getHeight() {
      return ROW * this.rows.size();
   }

   @Override
   public int getWidth(Font font) {
      return RESULT_X + ROW;
   }

   @Override
   public void renderText(Font font, int x, int y, Matrix4f matrix, BufferSource buffer) {
      for (int i = 0; i < this.rows.size(); i++) {
         font.drawInBatch("->", x + 20, y + 5 + i * ROW, -1, true, matrix, buffer, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
      }
   }

   @Override
   public void renderImage(Font font, int x, int y, GuiGraphics g) {
      for (int i = 0; i < this.rows.size(); i++) {
         LeftoverTooltip.Row r = this.rows.get(i);
         int top = y + i * ROW;
         ItemStack used = r.used().get((int)(CycleClock.seconds() % r.used().size()));
         g.renderItem(used, x, top);
         ItemStack left = r.left();
         if (r.wear() > 0) {
            left = used.copy();
            left.setDamageValue(left.getDamageValue() + r.wear());
         }

         g.renderItem(left, x + RESULT_X, top);
         g.renderItemDecorations(font, left, x + RESULT_X, top);
         if (r.wear() > 0) {
            String text = "-" + r.wear();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            g.drawString(font, text, x + RESULT_X + 6 - font.width(text), top, RED, true);
            g.pose().popPose();
         }
      }
   }
}
