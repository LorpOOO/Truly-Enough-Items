package dev.lorp.tei.api;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

public class ScrollingDisplay extends SimpleDisplay {
   public static final int STEP = 18;
   private final int top;
   private final int content;
   @Nullable
   private final ScrollingDisplay.Body body;
   private int scroll;
   @Nullable
   private List<TeiSlot> shown;
   @Nullable
   private List<TeiSlot> shownFrom;
   private int shownScroll = -1;

   public ScrollingDisplay(SimpleDisplay.Builder b, int top, int content, @Nullable ScrollingDisplay.Body body) {
      super(b);
      this.top = top;
      this.content = content;
      this.body = body;
   }

   public static int height(int top, int content, int maxVisible) {
      return top + Math.max(0, Math.min(content, maxVisible));
   }

   protected final int scroll() {
      return this.scroll;
   }

   private int maxScroll() {
      int view = this.height() - this.top;
      int max = Math.max(0, this.content - view);
      return max == 0 ? 0 : (max + STEP - 1) / STEP * STEP;
   }

   @Override
   public List<TeiSlot> renderSlots() {
      List<TeiSlot> base = this.slots();
      if (this.maxScroll() == 0) {
         return base;
      } else {
         List<TeiSlot> s = this.shown;
         if (s != null && this.shownFrom == base && this.shownScroll == this.scroll) {
            return s;
         } else {
            List<TeiSlot> out = new ArrayList<>();

            for (TeiSlot t : base) {
               if (t.y() < this.top) {
                  out.add(t);
               } else {
                  int y = t.y() - this.scroll;
                  if (y >= this.top && y + 18 <= this.height()) {
                     out.add(new TeiSlot(t.x(), y, t.stacks(), t.role(), t.large(), t.amount(), t.note(), t.drawBack()));
                  }
               }
            }

            this.shown = out;
            this.shownFrom = base;
            this.shownScroll = this.scroll;
            return out;
         }
      }
   }

   @Override
   public boolean mouseScrolled(double relX, double relY, double delta) {
      int max = this.maxScroll();
      if (relY >= (double)this.top && max != 0) {
         int next = Mth.clamp(this.scroll + (delta < 0.0 ? STEP : -STEP), 0, max);
         if (next == this.scroll) {
            return false;
         } else {
            this.scroll = next;
            return true;
         }
      } else {
         return false;
      }
   }

   @Override
   public void render(GuiGraphics g, Font font, int x, int y, int mx, int my, long tick) {
      super.render(g, font, x, y, mx, my, tick);
      if (this.body != null) {
         g.enableScissor(x, y + this.top, x + this.width(), y + this.height());
         this.body.render(g, font, x, y - this.scroll, this.top + this.scroll, this.height() + this.scroll);
         g.disableScissor();
      }

      int max = this.maxScroll();
      if (max != 0) {
         int trackTop = this.top;
         int trackBottom = this.height() - 1;
         int track = trackBottom - trackTop;
         int view = this.height() - this.top;
         int thumb = Math.max(8, track * view / (view + max));
         int ty = y + trackTop + (track - thumb) * this.scroll / max;
         int bx = x + this.width() - 4;
         g.fill(bx, y + trackTop, bx + 2, y + trackBottom, 1426063360);
         g.fill(bx, ty, bx + 2, ty + thumb, -1);
      }
   }

   @Override
   public boolean usableForRecipeTree() {
      return false;
   }

   @FunctionalInterface
   public interface Body {
      void render(GuiGraphics var1, Font var2, int var3, int var4, int var5, int var6);
   }
}
