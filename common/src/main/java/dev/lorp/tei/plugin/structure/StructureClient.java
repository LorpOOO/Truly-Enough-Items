package dev.lorp.tei.plugin.structure;

import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.structure.StructureData;

public final class StructureClient {
   private StructureClient() {
   }

   public static void init() {
      StructureData.onChange = IndexManager::markDirty;
   }
}
