package dev.lorp.tei.client;

public final class CycleClock {
   private static boolean paused;
   private static long pausedAt;
   private static long pausedTotal;

   private CycleClock() {
   }

   public static long millis() {
      if (!TeiConfig.CYCLE_INGREDIENTS.get()) {
         return 0L;
      } else {
         return (paused ? pausedAt : System.currentTimeMillis()) - pausedTotal;
      }
   }

   public static long tick() {
      return millis() / 50L;
   }

   public static long seconds() {
      return millis() / 1000L;
   }

   public static boolean isPaused() {
      return paused;
   }

   public static void togglePause() {
      long now = System.currentTimeMillis();
      if (paused) {
         pausedTotal += now - pausedAt;
      } else {
         pausedAt = now;
      }

      paused = !paused;
   }
}
