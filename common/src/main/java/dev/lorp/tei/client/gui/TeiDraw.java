package dev.lorp.tei.client.gui;

import dev.lorp.tei.TrulyEnoughItems;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;

public final class TeiDraw {
   public static final ResourceLocation BACKGROUND = TrulyEnoughItems.id("textures/gui/background.png");
   public static final ResourceLocation WIDGETS = TrulyEnoughItems.id("textures/gui/widgets.png");
   public static final ResourceLocation BUTTONS = TrulyEnoughItems.id("textures/gui/buttons.png");
   public static final int ARROW_U = 232;
   public static final int ARROW_V = 68;
   public static final int TEXT = -1;
   public static final ResourceLocation FLUID_SLOT = WIDGETS;
   @Nullable
   private static Component truncatedHover;

   private TeiDraw() {
   }

   public static void tex(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int u, int v, int rw, int rh) {
      if (w > 0 && h > 0 && rw > 0 && rh > 0) {
         g.blit(t, x, y, w, h, (float)u, (float)v, rw, rh, 256, 256);
      }
   }

   public static void tex(GuiGraphics g, ResourceLocation t, int x, int y, int u, int v, int w, int h) {
      tex(g, t, x, y, w, h, u, v, w, h);
   }

   public static void button13(GuiGraphics g, ResourceLocation t, int x, int y, int u, int v, int texW, int texH) {
      g.blit(t, x, y, (float)u, (float)v, 12, 12, texW, texH);
   }

   private static final float PANEL_GRAY = 198.0F;

   public static void ninePatch(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int u, int v, int cor, int cen) {
      int corcen = cor + cen;
      int iw = w - cor * 2;
      int ih = h - cor * 2;
      int coriw = cor + iw;
      int corih = cor + ih;
      tex(g, t, x, y, cor, cor, u, v, cor, cor);
      tex(g, t, x + cor, y, iw, cor, u + cor, v, cen, cor);
      tex(g, t, x + coriw, y, cor, cor, u + corcen, v, cor, cor);
      tex(g, t, x, y + cor, cor, ih, u, v + cor, cor, cen);
      tex(g, t, x + cor, y + cor, iw, ih, u + cor, v + cor, cen, cen);
      tex(g, t, x + coriw, y + cor, cor, ih, u + corcen, v + cor, cor, cen);
      tex(g, t, x, y + corih, cor, cor, u, v + corcen, cor, cor);
      tex(g, t, x + cor, y + corih, iw, cor, u + cor, v + corcen, cen, cor);
      tex(g, t, x + coriw, y + corih, cor, cor, u + corcen, v + corcen, cor, cor);
   }

   public static void panel(GuiGraphics g, int x, int y, int w, int h, int color) {
      if (color != 0) {
         g.setColor((color >> 16 & 0xFF) / PANEL_GRAY, (color >> 8 & 0xFF) / PANEL_GRAY, (color & 0xFF) / PANEL_GRAY, 1.0F);
      }

      ninePatch(g, BACKGROUND, x, y, w, h, 27, 0, 4, 1);
      if (color != 0) {
         g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   public static void slot(GuiGraphics g, int x, int y, int size) {
      if (size >= 26) {
         tex(g, WIDGETS, x, y, 18, 0, 26, 26);
      } else {
         tex(g, WIDGETS, x, y, 0, 0, 18, 18);
      }
   }

   public static void effectSlot(GuiGraphics g, int x, int y) {
      ninePatch(g, WIDGETS, x - 1, y - 1, 20, 20, 0, 0, 1, 16);
   }

   public static void fluidDroplet(GuiGraphics g, int x, int y, int w, int h) {
      g.blit(FLUID_SLOT, x + (w - 8) / 2, y + (h - 11) / 2, 32.0F, 72.0F, 8, 11, 256, 256);
   }

   public static void slotHighlight(GuiGraphics g, int x, int y, int w, int h) {
      slotHighlight(g, x, y, w, h, -2130706433);
   }

   public static void slotHighlight(GuiGraphics g, int x, int y, int w, int h, int color) {
      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 200.0F);
      g.fill(x, y, x + w, y + h, color);
      g.pose().popPose();
   }

   public static void emptyArrow(GuiGraphics g, int x, int y) {
      tex(g, WIDGETS, x, y, 44, 0, 24, 17);
   }

   public static void fullArrow(GuiGraphics g, int x, int y) {
      tex(g, WIDGETS, x, y, 44, 17, 24, 17);
   }

   public static void fillingArrow(GuiGraphics g, int x, int y, int timeMs) {
      emptyArrow(g, x, y);
      int t = (int)(System.currentTimeMillis() % (long)Math.max(1, timeMs));
      int w = 24 * t / Math.max(1, timeMs);
      tex(g, WIDGETS, x, y, w, 17, 44, 17, w, 17);
   }

   public static void animated(
      GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int u, int v, int timeMs, boolean horizontal, boolean endToStart, boolean fullToEmpty
   ) {
      int time = Math.max(1, timeMs);
      int sub = (int)(System.currentTimeMillis() % (long)time);
      if (endToStart ^ fullToEmpty) {
         sub = time - sub;
      }

      int mx = x;
      int my = y;
      int mw = w;
      int mh = h;
      int mu = u;
      int mv = v;
      int mrw = w;
      int mrh = h;
      if (horizontal) {
         if (endToStart) {
            mx = x + w * sub / time;
            mu = u + w * sub / time;
            mw = w - (mx - x);
            mrw = w - (mu - u);
         } else {
            mw = w * sub / time;
            mrw = w * sub / time;
         }
      } else if (endToStart) {
         my = y + h * sub / time;
         mv = v + h * sub / time;
         mh = h - (my - y);
         mrh = h - (mv - v);
      } else {
         mh = h * sub / time;
         mrh = h * sub / time;
      }

      tex(g, t, mx, my, mw, mh, mu, mv, mrw, mrh);
   }

   public static void emptyFlame(GuiGraphics g, int x, int y) {
      tex(g, WIDGETS, x, y, 68, 0, 14, 14);
   }

   public static void fullFlame(GuiGraphics g, int x, int y) {
      tex(g, WIDGETS, x, y, 68, 14, 14, 14);
   }

   public static void burningFlame(GuiGraphics g, int x, int y, int timeMs) {
      emptyFlame(g, x, y);
      int time = Math.max(1, timeMs);
      int sub = (int)(System.currentTimeMillis() % (long)time);
      int my = y + 14 * sub / time;
      int mv = 14 + 14 * sub / time;
      tex(g, WIDGETS, x, my, 14, 14 - (my - y), 68, mv, 14, 14 - (mv - 14));
   }

   public static void plus(GuiGraphics g, int x, int y) {
      tex(g, WIDGETS, x, y, 82, 0, 13, 13);
   }

   public static void shapeless(GuiGraphics g, int x, int y) {
      tex(g, WIDGETS, x, y, 95, 0, 16, 13);
   }

   public static void button(GuiGraphics g, int x, int y, int w, int h, int u, int v, boolean hovered, boolean active) {
      int vv = v + (!active ? h * 2 : (hovered ? h : 0));
      tex(g, BUTTONS, x, y, u, vv, w, h);
   }

   public static void text(GuiGraphics g, Font font, Component text, int x, int y) {
      g.drawString(font, text, x, y, -1, true);
   }

   public static void centered(GuiGraphics g, Font font, Component text, int cx, int y, int color) {
      g.drawString(font, text, cx - font.width(text) / 2, y, color, true);
   }

   public static void fit(GuiGraphics g, Font font, Component text, int x, int y, int maxWidth) {
      fit(g, font, text, x, y, maxWidth, -1, false);
   }

   public static void fitCentered(GuiGraphics g, Font font, Component text, int cx, int y, int maxWidth) {
      fit(g, font, text, cx - Math.min(maxWidth, font.width(text)) / 2, y, maxWidth, -1, false);
   }

   public static void fit(GuiGraphics g, Font font, Component text, int x, int y, int maxWidth, int color, boolean plain) {
      int w = font.width(text);
      if (w > maxWidth && maxWidth > 0) {
         String dots = "...";
         FormattedText cut = font.substrByWidth(text, Math.max(0, maxWidth - font.width(dots)));
         FormattedCharSequence shown = Language.getInstance().getVisualOrder(FormattedText.composite(new FormattedText[]{cut, FormattedText.of(dots)}));
         g.drawString(font, shown, x, y, color, !plain);
         Minecraft mc = Minecraft.getInstance();
         double mx = mc.mouseHandler.xpos() * (double)mc.getWindow().getGuiScaledWidth() / (double)mc.getWindow().getScreenWidth();
         double my = mc.mouseHandler.ypos() * (double)mc.getWindow().getGuiScaledHeight() / (double)mc.getWindow().getScreenHeight();
         Vector4f a = new Vector4f((float)x, (float)(y - 1), 0.0F, 1.0F).mul(g.pose().last().pose());
         Vector4f b = new Vector4f((float)(x + maxWidth), (float)(y + 9), 0.0F, 1.0F).mul(g.pose().last().pose());
         if (mx >= (double)Math.min(a.x, b.x) && mx < (double)Math.max(a.x, b.x) && my >= (double)Math.min(a.y, b.y) && my < (double)Math.max(a.y, b.y)) {
            truncatedHover = text;
         }
      } else {
         g.drawString(font, text, x, y, color, !plain);
      }
   }

   public static void renderTruncatedTooltip(GuiGraphics g, int mx, int my) {
      Component t = truncatedHover;
      truncatedHover = null;
      if (t != null) {
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 500.0F);
         g.renderTooltip(Minecraft.getInstance().font, t, mx, my);
         g.pose().popPose();
      }
   }

   public static void amount(GuiGraphics g, int x, int y, String amount) {
      Font font = Minecraft.getInstance().font;
      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 200.0F);
      int tx = x + 17 - Math.min(14, font.width(amount));
      g.drawString(font, amount, tx, y + 9, -1, true);
      g.pose().popPose();
   }

   public static int amountOverflow(String amount) {
      int w = Minecraft.getInstance().font.width(amount);
      return w > 14 ? w - 14 : 0;
   }

   public static Component pageText(int page, int total, int maxWidth) {
      Font font = Minecraft.getInstance().font;
      Component t = Component.translatable("tei.page", new Object[]{page, total});
      if (font.width(t) > maxWidth) {
         t = Component.translatable("tei.page.short", new Object[]{page, total});
      }

      if (font.width(t) > maxWidth) {
         t = Component.literal(String.valueOf(page));
      }

      if (font.width(t) > maxWidth) {
         t = Component.empty();
      }

      return t;
   }

   public static void scroll(GuiGraphics g, int x, int y, int width, int height, int progress, int total, int color) {
      if (total > 1) {
         int start = x + width * progress / total;
         int end = start + Math.max(width / total, 1);
         if (progress == total - 1) {
            end = x + width;
            start = end - Math.max(width / total, 1);
         }

         g.fill(start, y, end, y + height, color);
      }
   }

   public static Component time(int ticks) {
      return Component.translatable("tei.time", new Object[]{seconds(ticks), ticks});
   }

   public static String seconds(int ticks) {
      return number((double)ticks / 20.0);
   }

   public static String number(double v) {
      String s = String.format(Locale.ROOT, "%.2f", v);
      if (s.contains(".")) {
         s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
      }

      return s;
   }
}
