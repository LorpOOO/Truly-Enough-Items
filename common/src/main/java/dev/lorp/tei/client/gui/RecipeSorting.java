package dev.lorp.tei.client.gui;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.transfer.SlotFill;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

final class RecipeSorting {
   private static final int CRAFTABLE_LIMIT = 4000;
   @Nullable
   private final Predicate<TeiDisplay> first;
   private final Set<ResourceLocation> bookmarks = new HashSet<>();
   @Nullable
   private List<ItemStack> inventory;

   RecipeSorting(@Nullable Predicate<TeiDisplay> first) {
      this.first = first;
      if (TeiConfig.BOOKMARKED_RECIPES_FIRST.get()) {
         for (Favorites.Entry e : Favorites.allEntries()) {
            if (e.recipe() != null) {
               this.bookmarks.add(e.recipe());
            }
         }
      }
   }

   List<TeiDisplay> sort(List<TeiDisplay> list) {
      if (list.size() < 2) {
         return list;
      } else {
         boolean craftable = TeiConfig.CRAFTABLE_RECIPES_FIRST.get() && list.size() <= CRAFTABLE_LIMIT && this.inventory() != null;
         if (this.first == null && this.bookmarks.isEmpty() && !craftable) {
            return list;
         } else {
            int n = list.size();
            int[] rank = new int[n];
            boolean any = false;

            for (int i = 0; i < n; i++) {
               TeiDisplay d = list.get(i);
               int r = 0;
               try {
                  if (this.first != null && !this.first.test(d)) {
                     r += 4;
                  }

                  if (d.id() == null || !this.bookmarks.contains(d.id())) {
                     r += 2;
                  }

                  if (!craftable || !this.craftable(d)) {
                     r += 1;
                  }
               } catch (Throwable e) {
                  r = 7;
               }

               rank[i] = r;
               any |= i > 0 && r != rank[0];
            }

            if (!any) {
               return list;
            } else {
               List<TeiDisplay> out = new ArrayList<>(n);
               for (int r = 0; r < 8; r++) {
                  for (int i = 0; i < n; i++) {
                     if (rank[i] == r) {
                        out.add(list.get(i));
                     }
                  }
               }

               return out;
            }
         }
      }
   }

   private boolean craftable(TeiDisplay d) {
      List<List<ItemStack>> ingredients = new ArrayList<>();
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.stacks().isEmpty()) {
            ingredients.add(s.stacks());
         }
      }

      return !ingredients.isEmpty() && SlotFill.canCraft(ingredients, this.inventory, 1L);
   }

   @Nullable
   private List<ItemStack> inventory() {
      if (this.inventory == null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null) {
            return null;
         }

         Screen s = mc.screen;
         if (s instanceof RecipeScreen rs) {
            s = rs.parentScreen();
         }

         List<ItemStack> out = new ArrayList<>();
         if (s instanceof AbstractContainerScreen<?> acs) {
            List<Slot> slots = new ArrayList<>();
            for (Slot slot : acs.getMenu().slots) {
               if (!(slot instanceof ResultSlot)) {
                  slots.add(slot);
               }
            }

            out.addAll(SlotFill.contents(slots, acs.getMenu()));
         } else {
            for (ItemStack st : mc.player.getInventory().items) {
               if (!st.isEmpty()) {
                  out.add(st);
               }
            }
         }

         this.inventory = out;
      }

      return this.inventory.isEmpty() ? null : this.inventory;
   }
}
