package dev.lorp.tei.plugin.external;

import dev.lorp.tei.client.gui.TeiDraw;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.drawable.IDrawableBuilder;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.drawable.IScalableDrawable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class CatalogDrawables {
   /** For JEI internal classes some plugins construct directly (mezz.jei.library.gui.elements.DrawableBuilder). */
   public static IDrawableBuilder builder(ResourceLocation texture, int u, int v, int width, int height) {
      return new CatalogDrawables.Builder(texture, u, v, width, height);
   }

   /** For mezz.jei.common.gui.elements.DrawableAnimated. */
   public static IDrawableAnimated animatedPublic(IDrawableStatic d, int ticksPerCycle, IDrawableAnimated.StartDirection dir, boolean inverted) {
      return animated(d, ticksPerCycle, dir, inverted);
   }

   private CatalogDrawables() {
   }

   static IDrawableStatic widget(int u, int v, int w, int h) {
      return new CatalogDrawables.Tex(TeiDraw.WIDGETS, u, v, w, h, 0, 0, 0, 0, 256, 256);
   }

   static IDrawableAnimated animated(IDrawableStatic d, int ticksPerCycle, IDrawableAnimated.StartDirection dir, boolean inverted) {
      int max = dir != IDrawableAnimated.StartDirection.TOP && dir != IDrawableAnimated.StartDirection.BOTTOM ? d.getWidth() : d.getHeight();
      return new CatalogDrawables.Animated(d, new CatalogDrawables.Timer(ticksPerCycle, max, !inverted), dir);
   }

   static final class Animated implements IDrawableAnimated {
      final IDrawableStatic drawable;
      final ITickTimer timer;
      final IDrawableAnimated.StartDirection dir;

      Animated(IDrawableStatic drawable, ITickTimer timer, IDrawableAnimated.StartDirection dir) {
         this.drawable = drawable;
         this.timer = timer;
         this.dir = dir;
      }

      @Override
      public int getWidth() {
         return this.drawable.getWidth();
      }

      @Override
      public int getHeight() {
         return this.drawable.getHeight();
      }

      @Override
      public void draw(GuiGraphics g, int x, int y) {
         int value = this.timer.getValue();
         int top = 0;
         int bottom = 0;
         int left = 0;
         int right = 0;
         switch (this.dir) {
            case TOP:
               bottom = value;
               break;
            case BOTTOM:
               top = value;
               break;
            case LEFT:
               right = value;
               break;
            case RIGHT:
               left = value;
         }

         this.drawable.draw(g, x, y, top, bottom, left, right);
      }
   }

   static final class Blank implements IDrawableStatic {
      final int width;
      final int height;

      Blank(int width, int height) {
         this.width = width;
         this.height = height;
      }

      @Override
      public int getWidth() {
         return this.width;
      }

      @Override
      public int getHeight() {
         return this.height;
      }

      @Override
      public void draw(GuiGraphics g, int x, int y) {
      }

      @Override
      public void draw(GuiGraphics g, int x, int y, int maskTop, int maskBottom, int maskLeft, int maskRight) {
      }
   }

   static final class Builder implements IDrawableBuilder {
      private final ResourceLocation texture;
      private int u;
      private int v;
      private int width;
      private int height;
      private int padTop;
      private int padBottom;
      private int padLeft;
      private int padRight;
      private int texW = 256;
      private int texH = 256;

      Builder(ResourceLocation texture, int u, int v, int width, int height) {
         this.texture = texture;
         this.u = u;
         this.v = v;
         this.width = width;
         this.height = height;
      }

      @Override
      public IDrawableBuilder setTextureSize(int width, int height) {
         this.texW = width;
         this.texH = height;
         return this;
      }

      @Override
      public IDrawableBuilder addPadding(int top, int bottom, int left, int right) {
         this.padTop += top;
         this.padBottom += bottom;
         this.padLeft += left;
         this.padRight += right;
         return this;
      }

      @Override
      public IDrawableBuilder trim(int top, int bottom, int left, int right) {
         this.u += left;
         this.v += top;
         this.width -= left + right;
         this.height -= top + bottom;
         return this;
      }

      @Override
      public IDrawableStatic build() {
         return new CatalogDrawables.Tex(
            this.texture, this.u, this.v, this.width, this.height, this.padTop, this.padBottom, this.padLeft, this.padRight, this.texW, this.texH
         );
      }

      @Override
      public IDrawableAnimated buildAnimated(int ticksPerCycle, IDrawableAnimated.StartDirection dir, boolean inverted) {
         return CatalogDrawables.animated(this.build(), ticksPerCycle, dir, inverted);
      }

      @Override
      public IDrawableAnimated buildAnimated(ITickTimer timer, IDrawableAnimated.StartDirection dir) {
         return new CatalogDrawables.Animated(this.build(), timer, dir);
      }
   }

   static final class Item implements IDrawable {
      final ItemStack stack;

      Item(ItemStack stack) {
         this.stack = stack;
      }

      @Override
      public int getWidth() {
         return 16;
      }

      @Override
      public int getHeight() {
         return 16;
      }

      @Override
      public void draw(GuiGraphics g, int x, int y) {
         g.renderFakeItem(this.stack, x, y);
      }
   }

   static final class Sprite implements IDrawableStatic, IScalableDrawable {
      final ResourceLocation sprite;
      final int width;
      final int height;

      Sprite(ResourceLocation sprite, int width, int height) {
         this.sprite = sprite;
         this.width = width;
         this.height = height;
      }

      @Override
      public int getWidth() {
         return this.width;
      }

      @Override
      public int getHeight() {
         return this.height;
      }

      @Override
      public void draw(GuiGraphics g, int x, int y) {
         g.blitSprite(this.sprite, x, y, this.width, this.height);
      }

      @Override
      public void draw(GuiGraphics g, int x, int y, int maskTop, int maskBottom, int maskLeft, int maskRight) {
         int w = this.width - maskLeft - maskRight;
         int h = this.height - maskTop - maskBottom;
         if (w > 0 && h > 0) {
            g.blitSprite(this.sprite, this.width, this.height, maskLeft, maskTop, x + maskLeft, y + maskTop, w, h);
         }
      }

      @Override
      public void draw(GuiGraphics g, int x, int y, int w, int h) {
         g.blitSprite(this.sprite, x, y, w, h);
      }
   }

   static final class Tex implements IDrawableStatic {
      final ResourceLocation texture;
      final int u;
      final int v;
      final int width;
      final int height;
      final int padTop;
      final int padBottom;
      final int padLeft;
      final int padRight;
      final int texW;
      final int texH;

      Tex(ResourceLocation texture, int u, int v, int width, int height, int padTop, int padBottom, int padLeft, int padRight, int texW, int texH) {
         this.texture = texture;
         this.u = u;
         this.v = v;
         this.width = width;
         this.height = height;
         this.padTop = padTop;
         this.padBottom = padBottom;
         this.padLeft = padLeft;
         this.padRight = padRight;
         this.texW = texW;
         this.texH = texH;
      }

      @Override
      public int getWidth() {
         return this.width + this.padLeft + this.padRight;
      }

      @Override
      public int getHeight() {
         return this.height + this.padTop + this.padBottom;
      }

      @Override
      public void draw(GuiGraphics g, int x, int y) {
         this.draw(g, x, y, 0, 0, 0, 0);
      }

      @Override
      public void draw(GuiGraphics g, int x, int y, int maskTop, int maskBottom, int maskLeft, int maskRight) {
         int w = this.width - maskLeft - maskRight;
         int h = this.height - maskTop - maskBottom;
         if (w > 0 && h > 0) {
            g.blit(
               this.texture,
               x + this.padLeft + maskLeft,
               y + this.padTop + maskTop,
               (float)(this.u + maskLeft),
               (float)(this.v + maskTop),
               w,
               h,
               this.texW,
               this.texH
            );
         }
      }
   }

   static final class Timer implements ITickTimer {
      final int ticksPerCycle;
      final int maxValue;
      final boolean countDown;

      Timer(int ticksPerCycle, int maxValue, boolean countDown) {
         this.ticksPerCycle = Math.max(1, ticksPerCycle);
         this.maxValue = maxValue;
         this.countDown = countDown;
      }

      @Override
      public int getValue() {
         long ticks = System.currentTimeMillis() / 50L;
         int value = (int)(ticks % (long)this.ticksPerCycle * (long)(this.maxValue + 1) / (long)this.ticksPerCycle);
         value = Math.min(value, this.maxValue);
         return this.countDown ? this.maxValue - value : value;
      }

      @Override
      public int getMaxValue() {
         return this.maxValue;
      }
   }
}
