package dev.lorp.tei.lootview.core.api;

public record Rect(int x, int y, int width, int height) {
   public int right() {
      return this.x + this.width;
   }

   public int bottom() {
      return this.y + this.height;
   }

   public boolean contains(int x, int y) {
      return x >= this.x && x < this.x + this.width && y >= this.y && y < this.y + this.height;
   }
}
