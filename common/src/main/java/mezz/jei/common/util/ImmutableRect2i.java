package mezz.jei.common.util;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.Rect2i;

public record ImmutableRect2i(int x, int y, int width, int height) {
   public static final ImmutableRect2i EMPTY = new ImmutableRect2i(0, 0, 0, 0);

   public ImmutableRect2i {
      if (width < 0 || height < 0) {
         throw new IllegalArgumentException("width and height must be >= 0");
      }
   }

   public ImmutableRect2i(Rect2i rect) {
      this(rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight());
   }

   public int getX() {
      return this.x;
   }

   public int getY() {
      return this.y;
   }

   public int getWidth() {
      return this.width;
   }

   public int getHeight() {
      return this.height;
   }

   public boolean isEmpty() {
      return this.width == 0 || this.height == 0;
   }

   public boolean contains(double px, double py) {
      return px >= this.x && py >= this.y && px < this.x + this.width && py < this.y + this.height;
   }

   public boolean intersects(ImmutableRect2i rect) {
      return !this.isEmpty()
         && !rect.isEmpty()
         && rect.x + rect.width > this.x
         && rect.y + rect.height > this.y
         && rect.x < this.x + this.width
         && rect.y < this.y + this.height;
   }

   public ImmutableRect2i addOffset(int dx, int dy) {
      return new ImmutableRect2i(this.x + dx, this.y + dy, this.width, this.height);
   }

   public ImmutableRect2i setPosition(int newX, int newY) {
      return new ImmutableRect2i(newX, newY, this.width, this.height);
   }

   public Rect2i toMutable() {
      return new Rect2i(this.x, this.y, this.width, this.height);
   }

   public ScreenRectangle toScreenRectangle() {
      return new ScreenRectangle(this.x, this.y, this.width, this.height);
   }
}
