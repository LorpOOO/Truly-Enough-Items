package dev.lorp.tei.core;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;

/**
 * Whether two stacks are "the same entry" for TEI: same item and same components, leaving out transient ones (types
 * with no save codec). Those are runtime caches some mods write into a stack while drawing it — Easy Villagers stores
 * its block entity in the stack its item renderer is given — and they must not turn an item into a different entry:
 * the creative-tab match, the dedupe and hidden lookups all failed for such stacks once they had been drawn.
 */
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
                  // Order-independent: patches are maps.
                  h += e.getKey().hashCode() ^ Objects.hashCode(e.getValue());
               }
            }
         }

         return h;
      }
   }

   /** Every lasting entry of {@code a} is in {@code b} with the same value. */
   private static boolean lasting(DataComponentPatch a, DataComponentPatch b) {
      for (Map.Entry<DataComponentType<?>, Optional<?>> e : a.entrySet()) {
         DataComponentType<?> type = e.getKey();
         if (!type.isTransient()) {
            Optional<?> other = b.get(type);
            // get() returns null when the patch does not mention the type at all.
            if (other == null || !other.equals(e.getValue())) {
               return false;
            }
         }
      }

      return true;
   }
}
