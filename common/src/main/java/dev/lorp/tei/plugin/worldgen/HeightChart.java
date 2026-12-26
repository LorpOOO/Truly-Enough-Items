package dev.lorp.tei.plugin.worldgen;

import dev.lorp.tei.worldgen.OreInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntToDoubleFunction;
import org.jetbrains.annotations.Nullable;

record HeightChart(List<HeightChart.Bar> bars, int from, int to, int bestFrom, int bestTo, double part) {
   static final int MAX_BARS = 8;
   private static final double SAME = 1.0E-9;
   private static final double NEARLY_BEST = 0.9;

   record Bar(int from, int to, double height, double share, double odds, boolean best, boolean mountain) {
      int middle() {
         return Math.floorDiv(this.from + this.to, 2);
      }
   }

   @Nullable
   static HeightChart of(OreInfo.Height h, int bottom, int top, int surface, IntToDoubleFunction present) {
      if (h.type() == OreInfo.Height.NONE) {
         return null;
      }

      int min = h.min().resolve(bottom, top);
      double[] odds = odds(h.type(), h.max().resolve(bottom, top) - min, h.plateau());
      int from = min;
      int to = min + odds.length - 1;
      if (from <= top && to >= bottom) {
         from = Math.max(from, bottom);
         to = Math.min(to, top);
      }

      double total = 0.0;
      for (int y = from; y <= to; y++) {
         total += odds[y - min];
         odds[y - min] *= present.applyAsDouble(y);
      }

      while (from <= to && odds[from - min] <= 0.0) {
         from++;
      }

      while (to >= from && odds[to - min] <= 0.0) {
         to--;
      }

      if (from > to) {
         return null;
      }

      int reach = from <= surface ? Math.min(to, surface) : to;
      double most = 0.0;
      for (int y = from; y <= reach; y++) {
         most = Math.max(most, odds[y - min]);
      }

      int bestFrom = to;
      int bestTo = from;
      for (int y = from; y <= reach; y++) {
         if (odds[y - min] >= most - SAME) {
            bestFrom = Math.min(bestFrom, y);
            bestTo = Math.max(bestTo, y);
         }
      }

      int levels = to - from + 1;
      int count = Math.min(MAX_BARS, levels);
      double[] sums = new double[count];
      double tallest = 0.0;
      double bestReachable = 0.0;
      double all = 0.0;
      for (int i = 0; i < count; i++) {
         sums[i] = between(odds, from - min, (double)i * levels / count, (double)(i + 1) * levels / count);
         tallest = Math.max(tallest, sums[i]);
         all += sums[i];
         if (edge(from, levels, i, count) <= reach) {
            bestReachable = Math.max(bestReachable, sums[i]);
         }
      }

      List<HeightChart.Bar> bars = new ArrayList<>();
      for (int i = 0; i < count; i++) {
         int start = edge(from, levels, i, count);
         bars.add(
            new HeightChart.Bar(
               start,
               edge(from, levels, i + 1, count) - 1,
               sums[i] / tallest,
               sums[i] / all,
               sums[i],
               start <= reach && sums[i] >= bestReachable * NEARLY_BEST,
               start > surface
            )
         );
      }

      return new HeightChart(List.copyOf(bars), from, to, bestFrom, bestTo, all / total);
   }

   private static int edge(int from, int levels, int bar, int count) {
      return from + Math.round((float)bar * levels / count);
   }

   private static double between(double[] odds, int first, double from, double to) {
      double sum = 0.0;
      for (int i = (int)from; i < to; i++) {
         sum += odds[first + i] * Math.max(0.0, Math.min(to, i + 1.0) - Math.max(from, i));
      }

      return sum;
   }

   static double[] odds(int type, int span, int extra) {
      if (span <= 0 || type == OreInfo.Height.CONSTANT) {
         return new double[]{1.0};
      }

      double[] out = new double[type == OreInfo.Height.VERY_BIASED ? Math.max(span + 1, span + extra - 1) : span + 1];
      switch (type) {
         case OreInfo.Height.TRIANGLE, OreInfo.Height.TRAPEZOID -> {
            int small = extra >= span ? 0 : (span - extra) / 2;
            int large = span - small;
            double each = 1.0 / ((large + 1.0) * (small + 1.0));
            for (int y = 0; y <= span; y++) {
               out[y] = Math.max(0, Math.min(y, large) - Math.max(0, y - small) + 1) * each;
            }
         }
         case OreInfo.Height.BIASED -> {
            int choices = span - extra + 1;
            if (choices <= 0) {
               return new double[]{1.0};
            }

            for (int k = 0; k < choices; k++) {
               spread(out, 0, k + extra, 1.0 / choices);
            }
         }
         case OreInfo.Height.VERY_BIASED -> {
            if (span - extra + 1 <= 0) {
               return new double[]{1.0};
            }

            double[] middle = new double[span + 1];
            int choices = span - extra + 1;
            for (int k = extra; k <= span; k++) {
               spread(middle, 0, k, 1.0 / choices);
            }

            for (int l = 0; l <= span; l++) {
               if (middle[l] > 0.0) {
                  spread(out, 0, l + extra, middle[l]);
               }
            }
         }
         default -> spread(out, 0, span + 1, 1.0);
      }

      return out;
   }

   private static void spread(double[] out, int from, int count, double chance) {
      int n = Math.max(1, count);
      for (int y = from; y < from + n && y < out.length; y++) {
         out[y] += chance / n;
      }
   }
}
