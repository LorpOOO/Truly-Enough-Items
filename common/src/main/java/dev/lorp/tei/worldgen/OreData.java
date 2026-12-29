package dev.lorp.tei.worldgen;

import java.util.ArrayList;
import java.util.List;

public final class OreData {
   private static volatile List<OreInfo> features = List.of();
   private static final List<OreInfo> pending = new ArrayList<>();
   public static volatile Runnable onChange = () -> {
   };

   private OreData() {
   }

   public static List<OreInfo> features() {
      return features;
   }

   public static synchronized void receive(boolean first, List<OreInfo> chunk) {
      if (first) {
         pending.clear();
      }

      pending.addAll(chunk);
      features = List.copyOf(pending);
      onChange.run();
   }

   public static synchronized void clear() {
      pending.clear();
      features = List.of();
   }
}
