package dev.lorp.tei.loot;

import java.util.ArrayList;
import java.util.List;

public final class LootData {
   private static volatile List<LootInfo> tables = List.of();
   private static final List<LootInfo> pending = new ArrayList<>();
   public static volatile Runnable onChange = () -> {
   };

   private LootData() {
   }

   public static List<LootInfo> tables() {
      return tables;
   }

   public static synchronized void receive(boolean first, List<LootInfo> chunk) {
      if (first) {
         pending.clear();
      }

      pending.addAll(chunk);
      tables = List.copyOf(pending);
      onChange.run();
   }

   public static synchronized void clear() {
      pending.clear();
      tables = List.of();
   }
}
