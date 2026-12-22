package dev.lorp.tei.client;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.lorp.tei.core.RecipeIndex;
import java.util.List;
import net.minecraft.world.item.ItemStack;

public final class SlotVariety {
   private SlotVariety() {
   }

   public static boolean several(List<ItemStack> stacks) {
      ItemStack first = null;
      for (ItemStack st : stacks) {
         if (!st.isEmpty()) {
            if (first == null) {
               first = st;
            } else if (first != st && !RecipeIndex.sameVariant(first, st)) {
               return true;
            }
         }
      }

      return false;
   }

   public static boolean several(EmiIngredient ingredient) {
      EmiStack first = null;
      for (EmiStack st : ingredient.getEmiStacks()) {
         if (!st.isEmpty()) {
            if (first == null) {
               first = st;
            } else if (!same(first, st)) {
               return true;
            }
         }
      }

      return false;
   }

   public static boolean differ(EmiIngredient a, EmiIngredient b) {
      List<EmiStack> as = a.getEmiStacks();
      List<EmiStack> bs = b.getEmiStacks();
      if (as.size() != bs.size()) {
         return true;
      }

      for (int i = 0; i < as.size(); i++) {
         if (!same(as.get(i), bs.get(i))) {
            return true;
         }
      }

      return false;
   }

   private static boolean same(EmiStack a, EmiStack b) {
      if (a == b) {
         return true;
      }

      ItemStack ia = a.getItemStack();
      ItemStack ib = b.getItemStack();
      return !ia.isEmpty() && !ib.isEmpty() ? RecipeIndex.sameVariant(ia, ib) : ia.isEmpty() && ib.isEmpty() && a.isEqual(b);
   }
}
