package dev.lorp.tei.client.gui;

final class PageAnchor {
   private static final int ROW = 18;
   private int item;
   private double wanted;
   private int wantedColumns;
   private double last;
   private int lastColumns;

   void reset() {
      this.item = 0;
      this.wanted = 0.0;
      this.last = 0.0;
   }

   void hold(int item) {
      this.item = Math.max(0, item);
   }

   int item() {
      return this.item;
   }

   int page(int perPage, int pages) {
      return Math.max(0, Math.min(this.item / Math.max(1, perPage), pages - 1));
   }

   double scroll(double target, int columns, int maxScroll) {
      if (target != this.last || this.lastColumns == 0) {
         this.wanted = target;
         this.wantedColumns = this.lastColumns == 0 ? columns : this.lastColumns;
      }

      double now = columns == this.wantedColumns ? this.wanted : (double)((long)(this.wanted / ROW) * this.wantedColumns / columns * ROW);
      this.last = Math.max(0.0, Math.min(maxScroll, now));
      this.lastColumns = columns;
      return this.last;
   }
}
