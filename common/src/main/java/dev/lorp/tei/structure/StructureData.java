package dev.lorp.tei.structure;

import java.util.ArrayList;
import java.util.List;

public final class StructureData {
   private static volatile List<StructureInfo> structures = List.of();
   private static final List<StructureInfo> pending = new ArrayList<>();
   public static volatile Runnable onChange = () -> {
   };

   private StructureData() {
   }

   public static List<StructureInfo> structures() {
      return structures;
   }

   public static synchronized void receive(boolean first, boolean last, List<StructureInfo> chunk) {
      if (first) {
         pending.clear();
      }

      pending.addAll(chunk);
      structures = List.copyOf(pending);
      if (last) {
         onChange.run();
      }
   }

   public static synchronized void clear() {
      pending.clear();
      structures = List.of();
   }
}
