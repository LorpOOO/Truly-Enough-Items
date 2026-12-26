package dev.lorp.tei.core;

import com.google.common.collect.Interner;
import com.google.common.collect.Interners;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

public final class IdLists {
   private static final Interner<ResourceLocation> IDS = Interners.newWeakInterner();
   private static final Interner<List<ResourceLocation>> LISTS = Interners.newWeakInterner();

   private IdLists() {
   }

   public static List<ResourceLocation> share(List<ResourceLocation> ids) {
      return ids.isEmpty() ? List.of() : LISTS.intern(ids.stream().map(IDS::intern).toList());
   }
}
