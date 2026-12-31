package dev.lorp.tei.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.Favorites;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

final class FolderEditor {
   static final int W = 150;
   static final int H = 148;
   private static final int WHEEL = 64;
   private static final int SWATCH = 12;
   private static final int PANEL = 0xDD000000;
   private static final int LINE = 0xFFFFFFFF;
   private static final int SOFT_LINE = 0xFF808080;
   private static final int HOVER = 0x40FFFFFF;
   private static final ResourceLocation WHEEL_TEXTURE = TrulyEnoughItems.id("dynamic/folder_color_wheel");
   private static boolean wheelReady;
   private static final ChatFormatting[] SWATCHES = {
      ChatFormatting.BLACK,
      ChatFormatting.DARK_GRAY,
      ChatFormatting.GRAY,
      ChatFormatting.WHITE,
      ChatFormatting.DARK_RED,
      ChatFormatting.RED,
      ChatFormatting.GOLD,
      ChatFormatting.YELLOW,
      ChatFormatting.DARK_GREEN,
      ChatFormatting.GREEN,
      ChatFormatting.DARK_AQUA,
      ChatFormatting.AQUA,
      ChatFormatting.DARK_BLUE,
      ChatFormatting.BLUE,
      ChatFormatting.DARK_PURPLE,
      ChatFormatting.LIGHT_PURPLE
   };
   final Favorites.Folder folder;
   private final Font font = Minecraft.getInstance().font;
   private final EditBox name;
   private final EditBox hex;
   private int x;
   private int y;
   private float hue;
   private float sat;
   private float val;
   private int rgb;
   private int dragging;
   private boolean syncingHex;
   private boolean deleting;
   private boolean closed;
   private ItemStack icon;
   private boolean picking;

   FolderEditor(Favorites.Folder folder) {
      this.folder = folder;
      this.icon = folder.icon();
      this.name = new EditBox(this.font, 0, 0, W - 16, 14, Component.translatable("tei.favorites.folder.name"));
      this.name.setMaxLength(64);
      this.name.setValue(folder.name());
      this.name.setHint(Component.translatable("tei.favorites.folder.name").withStyle(ChatFormatting.DARK_GRAY));
      this.name.setHighlightPos(0);
      this.name.setFocused(true);
      this.hex = new EditBox(this.font, 0, 0, 58, 14, Component.translatable("tei.favorites.folder.hex"));
      this.hex.setMaxLength(7);
      this.hex.setResponder(this::onHex);
      this.setColor(folder.color());
      this.syncHex();
      ensureWheel();
   }

   boolean picking() {
      return this.picking && !this.deleting;
   }

   boolean takesIcon(double mx, double my) {
      return !this.deleting && this.contains(mx, my);
   }

   void setIcon(ItemStack stack) {
      this.icon = stack.copyWithCount(1);
      this.picking = false;
      click();
   }

   private int iconX() {
      return this.swatchX() + 15;
   }

   private int iconY() {
      return this.wheelY() + WHEEL + 2;
   }

   private boolean overIcon(double mx, double my) {
      return !this.deleting && mx >= this.iconX() - 1 && mx < this.iconX() + 17 && my >= this.iconY() - 1 && my < this.iconY() + 17;
   }

   boolean closed() {
      return this.closed;
   }

   void moveTo(int x, int y) {
      this.x = x;
      this.y = y;
      this.name.setX(x + 8);
      this.name.setY(y + 21);
      this.hex.setX(x + 8);
      this.hex.setY(this.wheelY() + WHEEL + 4);
   }

   boolean contains(double mx, double my) {
      return mx >= this.x && mx < this.x + W && my >= this.y && my < this.y + H;
   }

   boolean intersects(int x0, int y0, int x1, int y1) {
      return this.x < x1 && this.x + W > x0 && this.y < y1 && this.y + H > y0;
   }

   boolean typing() {
      return !this.deleting && (this.name.isFocused() || this.hex.isFocused());
   }

   void unfocus() {
      this.name.setFocused(false);
      this.hex.setFocused(false);
   }

   private int wheelX() {
      return this.x + 8;
   }

   private int wheelY() {
      return this.y + 40;
   }

   private int barX() {
      return this.wheelX() + WHEEL + 6;
   }

   private int swatchX() {
      return this.x + 94;
   }

   private static void ensureWheel() {
      if (!wheelReady) {
         NativeImage img = new NativeImage(WHEEL, WHEEL, true);
         float r = WHEEL / 2.0F;

         for (int y = 0; y < WHEEL; y++) {
            for (int x = 0; x < WHEEL; x++) {
               float dx = x + 0.5F - r;
               float dy = y + 0.5F - r;
               float d = Mth.sqrt(dx * dx + dy * dy) / r;
               if (d > 1.0F) {
                  img.setPixelRGBA(x, y, 0);
               } else {
                  float h = (float)(Math.atan2(dy, dx) / (Math.PI * 2.0));
                  int rgb = Mth.hsvToRgb(h < 0.0F ? h + 1.0F : h, d, 1.0F);
                  img.setPixelRGBA(x, y, 0xFF000000 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF);
               }
            }
         }

         Minecraft.getInstance().getTextureManager().register(WHEEL_TEXTURE, new DynamicTexture(img));
         wheelReady = true;
      }
   }

   private int color() {
      return this.rgb;
   }

   private void setColor(int rgb) {
      this.rgb = rgb & 0xFFFFFF;
      float[] hsv = java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
      this.hue = hsv[0];
      this.sat = hsv[1];
      this.val = hsv[2];
   }

   private void syncHex() {
      this.syncingHex = true;
      this.hex.setValue(String.format(Locale.ROOT, "#%06X", this.color()));
      this.syncingHex = false;
   }

   private void onHex(String s) {
      if (!this.syncingHex) {
         String v = s.startsWith("#") ? s.substring(1) : s;
         if (v.length() == 6) {
            try {
               this.setColor(Integer.parseInt(v, 16));
            } catch (NumberFormatException ignored) {
            }
         }
      }
   }

   void save() {
      if (!this.closed) {
         this.closed = true;
         String n = this.name.getValue().trim();
         Favorites.editFolder(this.folder, n.isEmpty() ? Component.translatable("tei.favorites.folder.default").getString() : n, this.color(), this.icon);
      }
   }

   private void delete(boolean withContents) {
      this.closed = true;
      Favorites.deleteFolder(this.folder, withContents);
   }

   private static void click() {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   private int[] button(int i) {
      return this.deleting ? new int[]{this.x + 8, this.y + 58 + i * 18, W - 16, 14} : new int[]{this.x + 8 + i * 69, this.y + H - 21, 65, 14};
   }

   private boolean overButton(int i, double mx, double my) {
      int[] b = this.button(i);
      return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
   }

   private boolean overClose(double mx, double my) {
      return mx >= this.x + W - 18 && mx < this.x + W - 4 && my >= this.y + 4 && my < this.y + 18;
   }

   private void drawButton(GuiGraphics g, int i, Component text, int color, int mx, int my) {
      int[] b = this.button(i);
      boolean over = this.overButton(i, mx, my);
      if (over) {
         g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], HOVER);
      }

      g.renderOutline(b[0], b[1], b[2], b[3], over ? LINE : SOFT_LINE);

      TeiDraw.fitCentered(g, this.font, text.copy().withColor(color), b[0] + b[2] / 2, b[1] + 3, b[2] - 6);
   }

   void render(GuiGraphics g, int mx, int my, float pt) {
      g.fill(this.x, this.y, this.x + W, this.y + H, PANEL);
      g.renderOutline(this.x, this.y, W, H, LINE);
      Component title = this.deleting
         ? Component.translatable("tei.favorites.folder.delete_title", this.name.getValue())
         : Component.translatable("tei.favorites.folder.edit");
      TeiDraw.fitCentered(g, this.font, title, this.x + 5 + (W - 25) / 2, this.y + 7, W - 31);
      TeiDraw.tex(g, TeiDraw.WIDGETS, this.x + W - 19, this.y + 3, 112, this.overClose(mx, my) ? 162 : 146, 16, 16);
      if (this.deleting) {
         g.drawWordWrap(this.font, Component.translatable("tei.favorites.folder.delete_question"), this.x + 8, this.y + 24, W - 16, LINE);
         this.drawButton(g, 0, Component.translatable("tei.favorites.folder.delete_keep"), 0xFFFFFF, mx, my);
         this.drawButton(g, 1, Component.translatable("tei.favorites.folder.delete_all", Favorites.pins(this.folder).size()), 0xFF7777, mx, my);
         this.drawButton(g, 2, Component.translatable("gui.cancel"), 0xFFFFFF, mx, my);
      } else {
         this.name.render(g, mx, my, pt);
         this.hex.render(g, mx, my, pt);
         this.renderColors(g, mx, my);
         this.drawButton(g, 0, Component.translatable("gui.done"), 0xFFFFFF, mx, my);
         this.drawButton(g, 1, Component.translatable("tei.favorites.folder.delete"), 0xFF7777, mx, my);
         int s = this.swatchAt(mx, my);
         if (s >= 0) {
            ChatFormatting c = SWATCHES[s];
            g.renderComponentTooltip(
               this.font,
               List.of(
                  Component.translatable("tei.color." + c.getName()).withStyle(c == ChatFormatting.BLACK ? ChatFormatting.GRAY : c),
                  Component.literal(String.format(Locale.ROOT, "#%06X", c.getColor())).withStyle(ChatFormatting.GRAY)
               ),
               mx,
               my
            );
         }
      }

      if (this.overIcon(mx, my)) {
         g.renderTooltip(
            this.font,
            this.font.split(
               Component.translatable("tei.favorites.folder.icon")
                  .append("\n")
                  .append(
                     Component.translatable(this.picking ? "tei.favorites.folder.icon_picking" : "tei.favorites.folder.icon_hint")
                        .withStyle(ChatFormatting.GRAY)
                  ),
               170
            ),
            mx,
            my
         );
      } else if (this.overClose(mx, my)) {
         g.renderTooltip(this.font, Component.translatable("gui.cancel"), mx, my);
      }
   }

   private void renderColors(GuiGraphics g, int mx, int my) {
      int wx = this.wheelX();
      int wy = this.wheelY();
      g.blit(WHEEL_TEXTURE, wx, wy, 0.0F, 0.0F, WHEEL, WHEEL, WHEEL, WHEEL);
      float r = WHEEL / 2.0F;
      double angle = this.hue * Math.PI * 2.0;
      int px = wx + Math.round(r + (float)Math.cos(angle) * this.sat * r);
      int py = wy + Math.round(r + (float)Math.sin(angle) * this.sat * r);
      g.fill(px - 2, py - 2, px + 2, py + 2, -16777216);
      g.fill(px - 1, py - 1, px + 1, py + 1, -1);
      int bx = this.barX();
      g.fill(bx - 1, wy - 1, bx + 9, wy + WHEEL + 1, SOFT_LINE);
      g.fillGradient(bx, wy, bx + 8, wy + WHEEL, Mth.hsvToRgb(this.hue, this.sat, 1.0F) | 0xFF000000, -16777216);
      int vy = wy + Math.round((1.0F - this.val) * (WHEEL - 1));
      g.fill(bx - 1, vy - 1, bx + 9, vy + 1, -1);

      for (int i = 0; i < SWATCHES.length; i++) {
         int sx = this.swatchX() + i % 4 * SWATCH;
         int sy = wy + i / 4 * SWATCH;
         boolean chosen = SWATCHES[i].getColor() == this.color();
         g.fill(sx, sy, sx + 11, sy + 11, chosen ? LINE : SOFT_LINE);
         g.fill(sx + 1, sy + 1, sx + 10, sy + 10, 0xFF000000 | SWATCHES[i].getColor());
      }

      int fx = this.iconX();
      int fy = this.iconY();
      g.fill(fx - 1, fy - 1, fx + 17, fy + 17, HOVER);
      g.renderOutline(fx - 1, fy - 1, 18, 18, this.picking || this.overIcon(mx, my) ? LINE : SOFT_LINE);
      ItemListOverlay.drawFolderIcon(g, fx, fy, this.icon, this.color());
   }

   private int swatchAt(double mx, double my) {
      int c = (int)Math.floor((mx - this.swatchX()) / SWATCH);
      int r = (int)Math.floor((my - this.wheelY()) / SWATCH);
      return c >= 0 && c < 4 && r >= 0 && r < 4 ? r * 4 + c : -1;
   }

   void mouseClicked(double mx, double my, int button) {
      if (this.overIcon(mx, my) && button <= 1) {
         if (button == 0) {
            this.picking = !this.picking;
         } else {
            this.picking = false;
            this.icon = ItemStack.EMPTY;
         }

         click();
         return;
      }

      if (button != 0) {
         return;
      }

      if (this.overClose(mx, my)) {
         click();
         if (this.deleting) {
            this.deleting = false;
         } else {
            this.closed = true;
         }

         return;
      }

      for (int i = 0; i < (this.deleting ? 3 : 2); i++) {
         if (this.overButton(i, mx, my)) {
            click();
            if (this.deleting) {
               if (i == 2) {
                  this.deleting = false;
               } else {
                  this.delete(i == 1);
               }
            } else if (i == 0) {
               this.save();
            } else if (this.folder.items().isEmpty()) {
               this.delete(false);
            } else {
               this.deleting = true;
            }

            return;
         }
      }

      if (!this.deleting) {
         this.name.setFocused(this.name.isMouseOver(mx, my));
         this.hex.setFocused(this.hex.isMouseOver(mx, my));
         if (this.name.isFocused()) {
            this.name.mouseClicked(mx, my, button);
         } else if (this.hex.isFocused()) {
            this.hex.mouseClicked(mx, my, button);
         } else {
            int s = this.swatchAt(mx, my);
            double r = WHEEL / 2.0;
            double dx = mx - this.wheelX() - r;
            double dy = my - this.wheelY() - r;
            if (s >= 0) {
               this.setColor(SWATCHES[s].getColor());
               this.syncHex();
               click();
            } else if (dx * dx + dy * dy <= r * r) {
               this.dragging = 1;
               this.pick(mx, my);
            } else if (mx >= this.barX() - 2 && mx < this.barX() + 10 && my >= this.wheelY() && my < this.wheelY() + WHEEL) {
               this.dragging = 2;
               this.pick(mx, my);
            }
         }
      }
   }

   boolean mouseDragged(double mx, double my) {
      if (this.dragging == 0) {
         return false;
      } else {
         this.pick(mx, my);
         return true;
      }
   }

   boolean mouseReleased() {
      boolean was = this.dragging != 0;
      this.dragging = 0;
      return was;
   }

   private void pick(double mx, double my) {
      if (this.dragging == 1) {
         double r = WHEEL / 2.0;
         double dx = mx - this.wheelX() - r;
         double dy = my - this.wheelY() - r;
         float h = (float)(Math.atan2(dy, dx) / (Math.PI * 2.0));
         this.hue = h < 0.0F ? h + 1.0F : h;
         this.sat = (float)Math.min(1.0, Math.sqrt(dx * dx + dy * dy) / r);
         if (this.val < 0.05F) {
            this.val = 1.0F;
         }
      } else {
         this.val = Mth.clamp(1.0F - (float)((my - this.wheelY()) / (WHEEL - 1)), 0.0F, 1.0F);
      }

      this.rgb = Mth.hsvToRgb(this.hue, this.sat, this.val) & 0xFFFFFF;
      this.syncHex();
   }

   boolean keyPressed(int key, int scan, int mods) {
      if (key == 256) {
         if (this.deleting) {
            this.deleting = false;
         } else if (this.picking) {
            this.picking = false;
         } else {
            this.save();
         }

         return true;
      } else if (!this.typing()) {
         return false;
      } else if (key == 257 || key == 335) {
         this.save();
         return true;
      } else if (key == 258) {
         boolean toHex = this.name.isFocused();
         this.name.setFocused(!toHex);
         this.hex.setFocused(toHex);
         return true;
      } else {
         (this.name.isFocused() ? this.name : this.hex).keyPressed(key, scan, mods);
         return true;
      }
   }

   boolean charTyped(char c, int mods) {
      if (!this.typing()) {
         return false;
      } else {
         (this.name.isFocused() ? this.name : this.hex).charTyped(c, mods);
         return true;
      }
   }
}
