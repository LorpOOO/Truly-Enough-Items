package dev.lorp.tei.core;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;

public final class StackIdentity {
   private StackIdentity() {
   }

   public static boolean same(ItemStack a, ItemStack b) {
      if (a == b) {
         return true;
      } else if (a.isEmpty() || b.isEmpty()) {
         return a.isEmpty() && b.isEmpty();
      } else if (a.getItem() != b.getItem()) {
         return false;
      } else {
         DataComponentPatch pa = a.getComponentsPatch();
         DataComponentPatch pb = b.getComponentsPatch();
         if (pa.isEmpty() && pb.isEmpty()) {
            return true;
         } else {
            return lasting(pa, pb) && lasting(pb, pa);
         }
      }
   }

   public static int hash(ItemStack s) {
      if (s.isEmpty()) {
         return 0;
      } else {
         int h = s.getItem().hashCode();
         DataComponentPatch p = s.getComponentsPatch();
         if (!p.isEmpty()) {
            for (Map.Entry<DataComponentType<?>, Optional<?>> e : p.entrySet()) {
               if (!e.getKey().isTransient()) {
                  h += e.getKey().hashCode() ^ Objects.hashCode(e.getValue());
               }
            }
         }

         return h;
      }
   }

   private static boolean lasting(DataComponentPatch a, DataComponentPatch b) {
      for (Map.Entry<DataComponentType<?>, Optional<?>> e : a.entrySet()) {
         DataComponentType<?> type = e.getKey();
         if (!type.isTransient()) {
            Optional<?> other = b.get(type);
            if (other == null || !other.equals(e.getValue())) {
               return false;
            }
         }
      }

      return true;
   }
}
