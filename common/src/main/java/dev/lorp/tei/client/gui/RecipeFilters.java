package dev.lorp.tei.client.gui;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.HiddenStacks;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.fluid.TeiFluidStack;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

final class RecipeFilters {
   private RecipeFilters() {
   }

   static boolean anyShown(List<TeiDisplay> list) {
      if (!TeiConfig.HIDE_RECIPES_WITH_HIDDEN_ITEMS.get()) {
         return !list.isEmpty();
      }

      for (TeiDisplay d : list) {
         try {
            TeiDisplay shown = d.withoutHiddenItems();
            if (shown != null && !hidesRecipe(shown)) {
               return true;
            }
         } catch (Throwable e) {
            return true;
         }
      }

      return false;
   }

   static List<TeiDisplay> filterHidden(List<TeiDisplay> list) {
      if (!TeiConfig.HIDE_RECIPES_WITH_HIDDEN_ITEMS.get()) {
         return list;
      } else {
         List<TeiDisplay> out = new ArrayList<>(list.size());
         boolean same = true;

         for (TeiDisplay d : list) {
            TeiDisplay shown;
            try {
               shown = d.withoutHiddenItems();
               shown = shown == null || hidesRecipe(shown) ? null : shown;
            } catch (Throwable e) {
               shown = d;
            }

            same &= shown == d;
            if (shown != null) {
               out.add(shown);
            }
         }

         return same ? list : out;
      }
   }

   private static boolean hidesRecipe(TeiDisplay d) {
      boolean needsAll = d.usableForRecipeTree();
      boolean anyInput = false;
      boolean visibleInput = false;
      boolean anyOutput = false;
      boolean visibleOutput = false;

      for (TeiSlot s : d.slots()) {
         List<ItemStack> stacks = s.stacks();
         if (stacks.isEmpty()) {
            continue;
         }

         if (s.role() == TeiSlot.Role.INPUT) {
            boolean gone = allHidden(stacks);
            if (gone && needsAll) {
               return true;
            }

            anyInput = true;
            visibleInput |= !gone;
         } else if (s.role() == TeiSlot.Role.OUTPUT) {
            anyOutput = true;
            if (!visibleOutput && !allHidden(stacks)) {
               visibleOutput = true;
            }
         }
      }

      return anyOutput && !visibleOutput || anyInput && !visibleInput;
   }

   private static boolean allHidden(List<ItemStack> stacks) {
      boolean any = false;

      for (ItemStack st : stacks) {
         if (!st.isEmpty()) {
            any = true;
            if (!HiddenStacks.absentFromRecipes(st)) {
               return false;
            }
         }
      }

      return any;
   }

   static List<TeiDisplay> merge(List<TeiDisplay> list) {
      if (!TeiConfig.MERGE_IDENTICAL_RECIPES.get() || list.size() < 2) {
         return list;
      } else {
         Set<Key> seen = new HashSet<>();
         List<TeiDisplay> out = null;

         for (int i = 0; i < list.size(); i++) {
            TeiDisplay d = list.get(i);
            Key k;
            try {
               k = Key.of(d);
            } catch (Throwable e) {
               k = null;
            }

            boolean dup = k != null && !seen.add(k);
            if (dup && out == null) {
               out = new ArrayList<>(list.subList(0, i));
            } else if (!dup && out != null) {
               out.add(d);
            }
         }

         return out == null ? list : out;
      }
   }

   private static final class Key {
      final TeiDisplay d;
      final List<TeiSlot> slots;
      final List<List<TeiFluidStack>> fluids;
      final int hash;

      private Key(TeiDisplay d, List<TeiSlot> slots, List<List<TeiFluidStack>> fluids, int hash) {
         this.d = d;
         this.slots = slots;
         this.fluids = fluids;
         this.hash = hash;
      }

      static Key of(TeiDisplay d) {
         List<TeiSlot> slots = d.slots();
         boolean in = false;
         boolean out = false;
         int h = d.getClass().hashCode() * 31 + d.category().id().hashCode();

         for (TeiSlot s : slots) {
            in |= s.role() == TeiSlot.Role.INPUT && !s.stacks().isEmpty();
            out |= s.role() == TeiSlot.Role.OUTPUT && !s.stacks().isEmpty();
            h = h * 31 + s.role().ordinal();
            h = h * 31 + s.x() * 1013 + s.y();
            h = h * 31 + s.amount();

            for (ItemStack st : s.stacks()) {
               h = h * 31 + ItemStack.hashItemAndComponents(st) * 7 + st.getCount();
            }
         }

         if (!in || !out) {
            return null;
         } else {
            List<List<TeiFluidStack>> fluids = d.fluidInputs();
            for (List<TeiFluidStack> f : fluids) {
               for (TeiFluidStack fs : f) {
                  h = h * 31 + System.identityHashCode(fs.getFluid()) + (int)fs.getAmountLong();
               }
            }

            return new Key(d, slots, fluids, h);
         }
      }

      @Override
      public int hashCode() {
         return this.hash;
      }

      @Override
      public boolean equals(Object o) {
         if (!(o instanceof Key k) || k.hash != this.hash || k.d.getClass() != this.d.getClass() || k.d.category() != this.d.category()) {
            return false;
         } else if (k.slots.size() != this.slots.size() || k.fluids.size() != this.fluids.size()) {
            return false;
         } else {
            for (int i = 0; i < this.slots.size(); i++) {
               TeiSlot a = this.slots.get(i);
               TeiSlot b = k.slots.get(i);
               if (a.role() != b.role() || a.x() != b.x() || a.y() != b.y() || a.amount() != b.amount() || a.large() != b.large()) {
                  return false;
               }

               if (!sameStacks(a.stacks(), b.stacks()) || !Objects.equals(a.note(), b.note())) {
                  return false;
               }
            }

            for (int i = 0; i < this.fluids.size(); i++) {
               List<TeiFluidStack> a = this.fluids.get(i);
               List<TeiFluidStack> b = k.fluids.get(i);
               if (a.size() != b.size()) {
                  return false;
               }

               for (int j = 0; j < a.size(); j++) {
                  if (!TeiFluidStack.isSameFluidSameComponents(a.get(j), b.get(j)) || a.get(j).getAmountLong() != b.get(j).getAmountLong()) {
                     return false;
                  }
               }
            }

            return true;
         }
      }

      private static boolean sameStacks(List<ItemStack> a, List<ItemStack> b) {
         if (a == b) {
            return true;
         } else if (a.size() != b.size()) {
            return false;
         } else {
            for (int i = 0; i < a.size(); i++) {
               if (!ItemStack.matches(a.get(i), b.get(i))) {
                  return false;
               }
            }

            return true;
         }
      }
   }
}
