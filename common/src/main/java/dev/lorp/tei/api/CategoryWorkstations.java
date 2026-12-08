package dev.lorp.tei.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class CategoryWorkstations {
   private static final Map<String, Map<ResourceLocation, List<ItemStack>>> BY_SOURCE = new ConcurrentHashMap<>();

   private CategoryWorkstations() {
   }

   public static void set(String source, Map<ResourceLocation, List<ItemStack>> workstations) {
      Map<ResourceLocation, List<ItemStack>> copy = new ConcurrentHashMap<>();
      workstations.forEach((k, v) -> {
         if (k != null && v != null && !v.isEmpty()) {
            copy.put(k, List.copyOf(v));
         }
      });
      if (copy.isEmpty()) {
         BY_SOURCE.remove(source);
      } else {
         BY_SOURCE.put(source, copy);
      }
   }

   static List<ItemStack> merge(ResourceLocation id, List<ItemStack> own) {
      if (BY_SOURCE.isEmpty()) {
         return own;
      } else {
         List<ItemStack> out = null;

         for (Map<ResourceLocation, List<ItemStack>> m : BY_SOURCE.values()) {
            List<ItemStack> extra = m.get(id);
            if (extra != null) {
               for (ItemStack s : extra) {
                  if (!s.isEmpty()) {
                     List<ItemStack> check = out != null ? out : own;
                     boolean present = false;

                     for (ItemStack o : check) {
                        if (dev.lorp.tei.core.StackIdentity.same(o, s)) {
                           present = true;
                           break;
                        }
                     }

                     if (!present) {
                        if (out == null) {
                           out = new ArrayList<>(own);
                        }

                        out.add(s.copyWithCount(1));
                     }
                  }
               }
            }
         }

         return out == null ? own : List.copyOf(out);
      }
   }
}
