package dev.lorp.tei.client.gui;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.UnaryOperator;

public final class RegionOutline<T> {
   public static final int CELL = 18;
   private final UnaryOperator<T> parent;
   private long[] keys = new long[32];
   private Object[] regions = new Object[32];
   private int count;
   private long[] builtKeys = new long[0];
   private Object[] builtRegions = new Object[0];
   private Object builtFor;
   private final Long2ObjectOpenHashMap<T> cells = new Long2ObjectOpenHashMap<>();
   private List<RegionOutline.Rect<T>> fills = List.of();
   private List<RegionOutline.Rect<T>> lines = List.of();

   public RegionOutline(UnaryOperator<T> parent) {
      this.parent = parent;
   }

   private static long key(int x, int y) {
      return (long)x << 32 | y & 0xFFFFFFFFL;
   }

   public void begin() {
      this.count = 0;
   }

   public boolean isEmpty() {
      return this.count == 0;
   }

   public void put(int x, int y, T region) {
      if (this.count == this.keys.length) {
         this.keys = Arrays.copyOf(this.keys, this.count * 2);
         this.regions = Arrays.copyOf(this.regions, this.count * 2);
      }

      this.keys[this.count] = key(x, y);
      this.regions[this.count++] = region;
   }

   public void finish(Object version) {
      if (this.builtFor != version
         || !Arrays.equals(this.keys, 0, this.count, this.builtKeys, 0, this.builtKeys.length)
         || !this.sameRegions()) {
         this.builtFor = version;
         this.builtKeys = Arrays.copyOf(this.keys, this.count);
         this.builtRegions = Arrays.copyOf(this.regions, this.count);
         Arrays.fill(this.regions, null);
         System.arraycopy(this.builtRegions, 0, this.regions, 0, this.count);
         this.build();
      }
   }

   private boolean sameRegions() {
      for (int i = 0; i < this.count; i++) {
         if (this.regions[i] != this.builtRegions[i]) {
            return false;
         }
      }

      return true;
   }

   public void fills(RegionOutline.Sink<T> sink) {
      this.fills.forEach(r -> sink.rect(r.x0, r.y0, r.x1, r.y1, r.region));
   }

   public void lines(RegionOutline.Sink<T> sink) {
      this.lines.forEach(r -> sink.rect(r.x0, r.y0, r.x1, r.y1, r.region));
   }

   private void build() {
      this.cells.clear();
      List<RegionOutline.Rect<T>> squares = new ArrayList<>(this.count);
      List<List<RegionOutline.Rect<T>>> levels = new ArrayList<>();

      for (int i = 0; i < this.count; i++) {
         this.cells.put(this.builtKeys[i], (T)this.builtRegions[i]);
      }

      for (int i = 0; i < this.count; i++) {
         int x = (int)(this.builtKeys[i] >> 32);
         int y = (int)this.builtKeys[i];
         T region = (T)this.builtRegions[i];
         squares.add(new RegionOutline.Rect<>(x, y, x + CELL, y + CELL, region));
         int depth = this.depth(region);

         while (levels.size() <= depth) {
            levels.add(new ArrayList<>());
         }

         for (int d = depth; d >= 0; d--) {
            this.cellLines(x, y, region, levels.get(d));
            region = this.parent.apply(region);
         }
      }

      this.fills = merged(squares);
      List<RegionOutline.Rect<T>> all = new ArrayList<>();
      levels.forEach(l -> all.addAll(merged(l)));
      this.lines = List.copyOf(all);
   }

   private boolean inside(int x, int y, T region) {
      for (T t = this.cells.get(key(x, y)); t != null; t = this.parent.apply(t)) {
         if (t == region) {
            return true;
         }
      }

      return false;
   }

   private int depth(T region) {
      int d = 0;

      for (T t = this.parent.apply(region); t != null; t = this.parent.apply(t)) {
         d++;
      }

      return d;
   }

   private void cellLines(int x, int y, T region, List<RegionOutline.Rect<T>> out) {
      boolean up = this.inside(x, y - CELL, region);
      boolean down = this.inside(x, y + CELL, region);
      boolean left = this.inside(x - CELL, y, region);
      boolean right = this.inside(x + CELL, y, region);
      int x1 = x + CELL;
      int y1 = y + CELL;
      if (!up) {
         out.add(new RegionOutline.Rect<>(x, y, x1, y + 1, region));
      }

      if (!down) {
         out.add(new RegionOutline.Rect<>(x, y1 - 1, x1, y1, region));
      }

      if (!left) {
         out.add(new RegionOutline.Rect<>(x, y, x + 1, y1, region));
      }

      if (!right) {
         out.add(new RegionOutline.Rect<>(x1 - 1, y, x1, y1, region));
      }

      if (up && left && !this.inside(x - CELL, y - CELL, region)) {
         out.add(new RegionOutline.Rect<>(x, y, x + 1, y + 1, region));
      }

      if (up && right && !this.inside(x + CELL, y - CELL, region)) {
         out.add(new RegionOutline.Rect<>(x1 - 1, y, x1, y + 1, region));
      }

      if (down && left && !this.inside(x - CELL, y + CELL, region)) {
         out.add(new RegionOutline.Rect<>(x, y1 - 1, x + 1, y1, region));
      }

      if (down && right && !this.inside(x + CELL, y + CELL, region)) {
         out.add(new RegionOutline.Rect<>(x1 - 1, y1 - 1, x1, y1, region));
      }
   }

   private static <T> List<RegionOutline.Rect<T>> merged(List<RegionOutline.Rect<T>> rects) {
      List<RegionOutline.Rect<T>> rows = new ArrayList<>(rects);
      rows.sort(Comparator.<RegionOutline.Rect<T>>comparingInt(r -> r.y0).thenComparingInt(r -> r.y1).thenComparingInt(r -> r.x0));
      List<RegionOutline.Rect<T>> wide = new ArrayList<>();

      for (RegionOutline.Rect<T> r : rows) {
         RegionOutline.Rect<T> last = wide.isEmpty() ? null : wide.getLast();
         if (last != null && last.region == r.region && last.y0 == r.y0 && last.y1 == r.y1 && last.x1 == r.x0) {
            wide.set(wide.size() - 1, new RegionOutline.Rect<>(last.x0, last.y0, r.x1, last.y1, last.region));
         } else {
            wide.add(r);
         }
      }

      wide.sort(Comparator.<RegionOutline.Rect<T>>comparingInt(r -> r.x0).thenComparingInt(r -> r.x1).thenComparingInt(r -> r.y0));
      List<RegionOutline.Rect<T>> out = new ArrayList<>();

      for (RegionOutline.Rect<T> r : wide) {
         RegionOutline.Rect<T> last = out.isEmpty() ? null : out.getLast();
         if (last != null && last.region == r.region && last.x0 == r.x0 && last.x1 == r.x1 && last.y1 == r.y0) {
            out.set(out.size() - 1, new RegionOutline.Rect<>(last.x0, last.y0, last.x1, r.y1, last.region));
         } else {
            out.add(r);
         }
      }

      return List.copyOf(out);
   }

   private record Rect<T>(int x0, int y0, int x1, int y1, T region) {
   }

   public interface Sink<T> {
      void rect(int x0, int y0, int x1, int y1, T region);
   }
}
