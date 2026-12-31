package dev.lorp.tei.core;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "BooleanMethodIsAlwaysInverted", "DataFlowIssue"
})
public record Reuse(int wear, int durability) {
   private static final Map<TeiSlot, Map<Item, ItemStack>> REMAINDERS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

   public static final Reuse FUEL = new Reuse(-1, 0);

   public enum Catalyst {
      KEPT,
      CONSUMED,
      OPTIONAL,
      FUEL;

      @Nullable
      public static Reuse.Catalyst parse(@Nullable String name) {
         return name == null ? null : valueOf(name.toUpperCase(java.util.Locale.ROOT));
      }
   }

   public static Reuse.Catalyst catalyst(TeiDisplay d, TeiSlot slot) {
      dev.lorp.tei.api.TeiMenus.Menu m = dev.lorp.tei.api.TeiMenus.get(d.category().id());
      if (m != null && m.catalysts() != null) {
         return m.catalysts();
      }

      return becomesOutput(d.slots(), slot) ? Reuse.Catalyst.CONSUMED : Reuse.Catalyst.KEPT;
   }

   public static boolean becomesOutput(List<TeiSlot> slots, TeiSlot catalyst) {
      List<ItemStack> choices = catalyst.stacks();
      if (choices.isEmpty()) {
         return false;
      }

      boolean changed = false;
      for (TeiSlot s : slots) {
         if (s.role() != TeiSlot.Role.OUTPUT) {
            continue;
         }

         for (ItemStack made : s.stacks()) {
            if (made.isEmpty() || dev.lorp.tei.client.ModIngredientStacks.isCarrier(made)) {
               continue;
            }

            boolean same = false;
            for (ItemStack used : choices) {
               if (made.getItem() == used.getItem()) {
                  if (sameButWorn(made, used)) {
                     return false;
                  }

                  same = true;
               }
            }

            changed |= same;
            if (!changed) {
               ItemStack container = loose(made);
               changed = !container.isEmpty() && contains(choices, container.getItem());
            }
         }
      }

      return changed;
   }

   private static boolean sameButWorn(ItemStack a, ItemStack b) {
      if (ItemStack.isSameItemSameComponents(a, b)) {
         return true;
      }

      return (a.isDamaged() || b.isDamaged()) && ItemStack.isSameItemSameComponents(fresh(a), fresh(b));
   }

   private static boolean contains(List<ItemStack> stacks, Item item) {
      for (ItemStack st : stacks) {
         if (st.getItem() == item) {
            return true;
         }
      }

      return false;
   }

   public boolean wears() {
      return this.wear > 0;
   }

   public long uses(int damage) {
      return this.wear <= 0 ? Long.MAX_VALUE : Math.max(1L, ((long)this.durability - damage + this.wear - 1L) / this.wear);
   }

   @Nullable
   public static Reuse between(ItemStack used, ItemStack left) {
      if (used.isEmpty() || left.isEmpty() || used.getItem() != left.getItem()) {
         return null;
      }

      int wear = used.isDamageableItem() ? Math.max(0, left.getDamageValue() - used.getDamageValue()) : 0;
      return new Reuse(wear, wear > 0 ? used.getMaxDamage() : 0);
   }

   public static ItemStack fresh(ItemStack stack) {
      ItemStack out = stack.copyWithCount(1);
      if (out.isDamaged()) {
         out.set(DataComponents.DAMAGE, 0);
      }

      return out;
   }

   public static ItemStack loose(ItemStack stack) {
      try {
         return Services.PLATFORM.craftingRemainder(stack);
      } catch (Throwable e) {
         return ItemStack.EMPTY;
      }
   }

   @Nullable
   public static Reuse of(TeiDisplay d, TeiSlot slot, ItemStack stack) {
      Reuse tool = tool(d, slot, stack);
      return tool != null ? tool : between(fresh(stack), remainder(d, slot, stack));
   }

   @Nullable
   public static Reuse tool(TeiDisplay d, TeiSlot slot, ItemStack stack) {
      dev.lorp.tei.api.TeiMenus.Menu m = dev.lorp.tei.api.TeiMenus.get(d.category().id());
      if (m == null || m.tools().isEmpty() || stack.isEmpty()) {
         return null;
      }

      int input = 0;
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT) {
            if (s == slot) {
               Integer wear = m.tools().get(input);
               return wear == null ? null : wear > 0 && stack.isDamageableItem() ? new Reuse(wear, stack.getMaxDamage()) : new Reuse(0, 0);
            }

            input++;
         }
      }

      return null;
   }

   public static ItemStack remainder(TeiDisplay d, TeiSlot slot, ItemStack stack) {
      if (stack.isEmpty() || !leavesRemainders(d)) {
         return ItemStack.EMPTY;
      }

      Map<Item, ItemStack> known = REMAINDERS.get(slot);
      ItemStack r = known == null ? null : known.get(stack.getItem());
      if (r == null) {
         r = find(d, slot, fresh(stack));
         if (known instanceof ConcurrentHashMap) {
            known.put(stack.getItem(), r);
         } else if (known == null && slot.stacks().size() < 2) {
            REMAINDERS.put(slot, Map.of(stack.getItem(), r));
         } else {
            Map<Item, ItemStack> more = new ConcurrentHashMap<>(known == null ? Map.of() : known);
            more.put(stack.getItem(), r);
            REMAINDERS.put(slot, more);
         }
      }

      return r;
   }

   @Nullable
   public static Reuse[] grid(TeiDisplay d, int width, int height, List<ItemStack> stacks) {
      if (width <= 0 || height <= 0 || stacks.size() != width * height || !leavesRemainders(d)) {
         return null;
      }

      List<ItemStack> fresh = stacks.stream().map(Reuse::fresh).toList();
      ItemStack[] left = remainders(recipeOf(d), width, height, fresh);
      Reuse[] out = new Reuse[left.length];
      for (int i = 0; i < out.length; i++) {
         out[i] = between(fresh.get(i), left[i]);
      }

      return out;
   }

   private static ItemStack find(TeiDisplay d, TeiSlot slot, ItemStack stack) {
      CraftingRecipe recipe = recipeOf(d);
      if (recipe == null) {
         return loose(stack);
      }

      List<TeiSlot> inputs = new ArrayList<>();
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.hidden() && !s.stacks().isEmpty()) {
            inputs.add(s);
         }
      }

      if (inputs.size() > 9) {
         return loose(stack);
      }

      int[] at = new int[inputs.size()];
      boolean placed = true;
      int taken = 0;
      for (int i = 0; i < at.length; i++) {
         int col = inputs.get(i).x() / 18;
         int row = inputs.get(i).y() / 18;
         at[i] = row * 3 + col;
         if (col < 0 || row < 0 || col > 2 || row > 2 || (taken & 1 << at[i]) != 0) {
            placed = false;
            break;
         }

         taken |= 1 << at[i];
      }

      List<ItemStack> grid = new ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
      int index = -1;
      for (int i = 0; i < at.length; i++) {
         TeiSlot s = inputs.get(i);
         int cell = placed ? at[i] : i;
         if (s == slot) {
            index = cell;
            grid.set(cell, stack);
         } else {
            grid.set(cell, fresh(s.stacks().getFirst()));
         }
      }

      return index < 0 ? loose(stack) : remainders(recipe, 3, 3, grid)[index];
   }

   private static ItemStack[] remainders(@Nullable CraftingRecipe recipe, int width, int height, List<ItemStack> grid) {
      ItemStack[] out = new ItemStack[grid.size()];
      if (recipe != null) {
         try {
            CraftingInput.Positioned at = CraftingInput.ofPositioned(width, height, grid.stream().map(ItemStack::copy).toList());
            CraftingInput input = at.input();
            List<ItemStack> left = recipe.getRemainingItems(input);
            if (left.size() == input.size()) {
               java.util.Arrays.fill(out, ItemStack.EMPTY);
               for (int row = 0; row < input.height(); row++) {
                  for (int col = 0; col < input.width(); col++) {
                     out[col + at.left() + (row + at.top()) * width] = left.get(col + row * input.width());
                  }
               }

               return out;
            }
         } catch (Throwable ignored) {
         }
      }

      for (int i = 0; i < out.length; i++) {
         out[i] = grid.get(i).isEmpty() ? ItemStack.EMPTY : loose(grid.get(i));
      }

      return out;
   }

   private static boolean leavesRemainders(TeiDisplay d) {
      try {
         return d.showsRemainders();
      } catch (Throwable e) {
         return false;
      }
   }

   @Nullable
   private static CraftingRecipe recipeOf(TeiDisplay d) {
      try {
         RecipeHolder<?> h = d.backingRecipe();
         if (h != null && h.value() instanceof CraftingRecipe r) {
            return r;
         }

         Minecraft mc = Minecraft.getInstance();
         h = d.id() == null || mc.level == null ? null : mc.level.getRecipeManager().byKey(d.id()).orElse(null);
         return h != null && h.value() instanceof CraftingRecipe r ? r : null;
      } catch (Throwable e) {
         return null;
      }
   }
}
