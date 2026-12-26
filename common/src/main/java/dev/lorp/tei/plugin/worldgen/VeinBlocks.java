package dev.lorp.tei.plugin.worldgen;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

final class VeinBlocks {
   private static final int MOST_SAMPLES = 400;
   private static final int LEAST_SAMPLES = 100;
   private static final int SAMPLED_BALLS = 3200;
   private static final int MAX_SIZE = 64;
   private static final int SCATTER = 7;
   private static final Map<Integer, Double> VEINS = new ConcurrentHashMap<>();
   private static final Map<Integer, Double> SCATTERED = new ConcurrentHashMap<>();

   private VeinBlocks() {
   }

   static double average(int size, boolean scattered) {
      return size <= 0
         ? 0.0
         : (scattered ? SCATTERED : VEINS).computeIfAbsent(Math.min(size, MAX_SIZE), s -> {
            RandomSource random = RandomSource.create(s);
            int samples = Math.max(LEAST_SAMPLES, Math.min(MOST_SAMPLES, SAMPLED_BALLS / s));
            LongOpenHashSet blocks = new LongOpenHashSet();
            long total = 0L;
            for (int i = 0; i < samples; i++) {
               blocks.clear();
               total += scattered ? scatter(s, random, blocks) : vein(s, random, blocks);
            }

            return (double)total / samples;
         });
   }

   private static int scatter(int size, RandomSource random, LongOpenHashSet blocks) {
      int count = random.nextInt(size + 1);
      for (int i = 0; i < count; i++) {
         int far = Math.min(i, SCATTER);
         blocks.add(BlockPos.asLong(offset(random, far), offset(random, far), offset(random, far)));
      }

      return blocks.size();
   }

   private static int offset(RandomSource random, int far) {
      return Math.round((random.nextFloat() - random.nextFloat()) * far);
   }

   private static int vein(int size, RandomSource random, LongOpenHashSet blocks) {
      float angle = random.nextFloat() * (float)Math.PI;
      double reach = size / 8.0;
      double x = Math.sin(angle) * reach;
      double z = Math.cos(angle) * reach;
      double y0 = random.nextInt(3) - 2;
      double y1 = random.nextInt(3) - 2;
      double[][] balls = new double[size][];
      for (int i = 0; i < size; i++) {
         float at = (float)i / size;
         double wide = random.nextDouble() * size / 16.0;
         balls[i] = new double[]{Mth.lerp(at, x, -x), Mth.lerp(at, y0, y1), Mth.lerp(at, z, -z), ((Mth.sin((float)Math.PI * at) + 1.0F) * wide + 1.0) / 2.0};
      }

      for (double[] b : balls) {
         double r = b[3];
         for (int bx = Mth.floor(b[0] - r); bx <= Mth.floor(b[0] + r); bx++) {
            for (int by = Mth.floor(b[1] - r); by <= Mth.floor(b[1] + r); by++) {
               for (int bz = Mth.floor(b[2] - r); bz <= Mth.floor(b[2] + r); bz++) {
                  if (Mth.lengthSquared(bx + 0.5 - b[0], by + 0.5 - b[1], bz + 0.5 - b[2]) < r * r) {
                     blocks.add(BlockPos.asLong(bx, by, bz));
                  }
               }
            }
         }
      }

      return blocks.size();
   }
}
