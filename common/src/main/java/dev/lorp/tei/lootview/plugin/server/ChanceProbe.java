package dev.lorp.tei.lootview.plugin.server;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.Nullable;

public final class ChanceProbe {
   private static final double LAST = 0.99999994;
   private static final int STEPS = 20;

   private ChanceProbe() {
   }

   public static boolean custom(LootItemCondition condition) {
      ResourceLocation type = BuiltInRegistries.LOOT_CONDITION_TYPE.getKey(condition.getType());
      return type != null && !type.getNamespace().equals("minecraft") && !type.getNamespace().equals("neoforge");
   }

   @Nullable
   public static Boolean fixed(LootItemCondition condition) {
      return custom(condition) ? constant(condition) : null;
   }

   @Nullable
   public static Boolean constant(LootItemCondition condition) {
      try {
         ChanceProbe.Fixed random = new ChanceProbe.Fixed();
         ChanceProbe.Watched params = new ChanceProbe.Watched();
         boolean result = condition.test(new LootContext(new LootParams(null, params, Map.of(), 0.0F), random, null));
         return random.calls == 0 && !params.asked ? result : null;
      } catch (Throwable t) {
         return null;
      }
   }

   public static float measure(LootItemCondition condition) {
      try {
         ChanceProbe.Fixed random = new ChanceProbe.Fixed();
         LootContext context = new LootContext(new LootParams(null, Map.of(), Map.of(), 0.0F), random, null);
         boolean low = condition.test(context);
         random.value = LAST;
         boolean high = condition.test(context);
         if (low == high || random.calls < 2) {
            return 1.0F;
         }

         double from = 0.0;
         double to = LAST;
         for (int i = 0; i < STEPS; i++) {
            double middle = (from + to) / 2.0;
            random.value = middle;
            if (condition.test(context) == low) {
               from = middle;
            } else {
               to = middle;
            }
         }

         double chance = low ? to : 1.0 - to;
         return Math.round(chance * 100000.0) / 100000.0F;
      } catch (Throwable t) {
         return 1.0F;
      }
   }

   private static final class Watched extends HashMap<LootContextParam<?>, Object> {
      private boolean asked;

      @Override
      public Object get(Object key) {
         this.asked = true;
         return super.get(key);
      }

      @Override
      public boolean containsKey(Object key) {
         this.asked = true;
         return super.containsKey(key);
      }
   }

   private static final class Fixed implements RandomSource {
      private double value;
      private int calls;

      private double next() {
         this.calls++;
         return this.value;
      }

      @Override
      public RandomSource fork() {
         return this;
      }

      @Override
      public PositionalRandomFactory forkPositional() {
         throw new UnsupportedOperationException();
      }

      @Override
      public void setSeed(long seed) {
      }

      @Override
      public int nextInt() {
         return (int)(this.next() * 4294967295.0 - 2147483648.0);
      }

      @Override
      public int nextInt(int bound) {
         return (int)(this.next() * bound);
      }

      @Override
      public long nextLong() {
         return (long)((this.next() - 0.5) * 2.0 * Long.MAX_VALUE);
      }

      @Override
      public boolean nextBoolean() {
         return this.next() < 0.5;
      }

      @Override
      public float nextFloat() {
         return (float)this.next();
      }

      @Override
      public double nextDouble() {
         return this.next();
      }

      @Override
      public double nextGaussian() {
         return (this.next() - 0.5) * 6.0;
      }
   }
}
