package dev.lorp.tei.client.transfer;

import dev.lorp.tei.platform.Net;
import dev.lorp.tei.transfer.TransferNetwork;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class SlotFill {
   private SlotFill() {
   }

   private static final java.util.Set<DataComponentType<?>> LENIENT = java.util.Set.of(
      net.minecraft.core.component.DataComponents.CUSTOM_NAME,
      net.minecraft.core.component.DataComponents.ITEM_NAME,
      net.minecraft.core.component.DataComponents.LORE,
      net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE,
      net.minecraft.core.component.DataComponents.HIDE_ADDITIONAL_TOOLTIP,
      net.minecraft.core.component.DataComponents.HIDE_TOOLTIP,
      net.minecraft.core.component.DataComponents.REPAIR_COST,
      net.minecraft.core.component.DataComponents.RARITY,
      net.minecraft.core.component.DataComponents.DAMAGE
   );

   public static boolean isDirty(ItemStack have, ItemStack want) {
      if (have.isDamaged() && !want.isDamaged()) {
         return true;
      }

      net.minecraft.world.item.enchantment.ItemEnchantments ench = have.get(net.minecraft.core.component.DataComponents.ENCHANTMENTS);
      if (ench != null && !ench.isEmpty() && want.get(net.minecraft.core.component.DataComponents.ENCHANTMENTS) == null) {
         return true;
      }

      return have.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) && !want.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
   }

   public static boolean matches(ItemStack have, ItemStack want) {
      if (!have.isEmpty() && !want.isEmpty() && have.is(want.getItem())) {
         Object key = dev.lorp.tei.core.RecipeIndex.subtypeKey.apply(want);
         if (key != null) {
            return key.equals(dev.lorp.tei.core.RecipeIndex.subtypeKey.apply(have));
         }

         DataComponentPatch patch = want.getComponentsPatch();
         if (patch.isEmpty()) {
            return true;
         } else {
            for (Entry<DataComponentType<?>, Optional<?>> e : patch.entrySet()) {
               if (LENIENT.contains(e.getKey()) || e.getKey().isTransient()) {
                  continue;
               }

               Object mine = have.get(e.getKey());
               if (e.getValue().isPresent() ? !Objects.equals(mine, e.getValue().get()) : mine != null) {
                  return false;
               }
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public static List<ItemStack> contents(List<Slot> sources, @Nullable AbstractContainerMenu menu) {
      List<ItemStack> out = new ArrayList<>();
      Player player = Minecraft.getInstance().player;

      for (Slot s : sources) {
         if (s != null && s.hasItem() && (player == null || s.mayPickup(player) && !dev.lorp.tei.api.TeiProtectedItems.isProtected(player, s.getItem()))) {
            out.add(s.getItem());
         }
      }

      return out;
   }

   public static List<Slot> playerSlots(AbstractContainerMenu menu) {
      List<Slot> out = new ArrayList<>();

      for (Slot s : menu.slots) {
         if (s.container instanceof Inventory && s.getContainerSlot() < 36) {
            out.add(s);
         }
      }

      return out;
   }

   public static List<Boolean> availability(List<List<ItemStack>> ingredients, List<ItemStack> inventory) {
      int[] left = counts(inventory);
      List<Boolean> out = new ArrayList<>();

      for (List<ItemStack> ing : ingredients) {
         out.add(ing.isEmpty() || take(ing, inventory, left, 1L));
      }

      return out;
   }

   public static boolean canCraft(List<List<ItemStack>> ingredients, List<ItemStack> inventory, long amount) {
      int[] left = counts(inventory);
      boolean any = false;

      for (List<ItemStack> ing : ingredients) {
         if (!ing.isEmpty()) {
            any = true;
            if (!take(ing, inventory, left, amount)) {
               return false;
            }
         }
      }

      return any;
   }

   public static long maxBatches(List<List<ItemStack>> ingredients, List<ItemStack> inventory) {
      if (!canCraft(ingredients, inventory, 1L)) {
         return 0L;
      } else {
         long lo = 1L;
         long hi = 1L;

         while (hi < 1048576L && canCraft(ingredients, inventory, hi * 2L)) {
            hi *= 2L;
         }

         lo = hi;
         hi *= 2L;

         while (hi - lo > 1L) {
            long mid = (lo + hi) / 2L;
            if (canCraft(ingredients, inventory, mid)) {
               lo = mid;
            } else {
               hi = mid;
            }
         }

         return lo;
      }
   }

   private static int[] counts(List<ItemStack> inventory) {
      int[] c = new int[inventory.size()];

      for (int i = 0; i < c.length; i++) {
         c[i] = inventory.get(i).getCount();
      }

      return c;
   }

   private static boolean take(List<ItemStack> alternatives, List<ItemStack> inventory, int[] left, long batches) {
      for (ItemStack alt : alternatives) {
         long desired = (long)Math.max(1, alt.getCount()) * batches;
         long have = 0L;

         for (int i = 0; i < inventory.size(); i++) {
            if (matches(inventory.get(i), alt)) {
               have += (long)left[i];
            }
         }

         if (have >= desired) {
            for (int pass = 0; pass < 2 && desired > 0L; pass++) {
               for (int ix = 0; ix < inventory.size() && desired > 0L; ix++) {
                  ItemStack inv = inventory.get(ix);
                  if (matches(inv, alt) && isDirty(inv, alt) == (pass == 1)) {
                     int t = (int)Math.min((long)left[ix], desired);
                     left[ix] -= t;
                     desired -= (long)t;
                  }
               }
            }

            return true;
         }
      }

      return false;
   }

   @Nullable
   public static List<ItemStack> plan(
      List<List<ItemStack>> ingredients, List<Slot> sources, List<Slot> crafting, @Nullable Slot output, ItemStack expectedOutput, int amount
   ) {
      List<SlotFill.Discovered> discovered = new ArrayList<>();
      Map<Item, Integer> weightDivider = new HashMap<>();
      boolean any = false;
      Player self = Minecraft.getInstance().player;

      for (int i = 0; i < ingredients.size(); i++) {
         List<ItemStack> ingredient = ingredients.get(i);
         if (ingredient.isEmpty()) {
            discovered.add(null);
         } else {
            any = true;
            List<SlotFill.Discovered> d = new ArrayList<>();

            for (ItemStack alt : ingredient) {
               label129:
               for (Slot s : sources) {
                  if (s != null) {
                     ItemStack ss = s.getItem();
                     // Never plan with a stack another mod protects: the server refuses that exact stack and the fill
                     // would stop there, even when an unprotected copy is in the inventory.
                     if (matches(ss, alt) && (self == null || !dev.lorp.tei.api.TeiProtectedItems.isProtected(self, ss))) {
                        for (SlotFill.Discovered di : d) {
                           if (ItemStack.isSameItemSameComponents(ss, di.stack)) {
                              di.amount = di.amount + ss.getCount();
                              continue label129;
                           }
                        }

                        d.add(new SlotFill.Discovered(alt, ss, ss.getCount(), Math.max(1, alt.getCount()), ss.getMaxStackSize()));
                     }
                  }
               }
            }

            SlotFill.Discovered biggest = null;

            for (SlotFill.Discovered dix : d) {
               if (biggest == null) {
                  biggest = dix;
               } else if (isDirty(biggest.stack, biggest.ingredient) != isDirty(dix.stack, dix.ingredient)) {
                  if (isDirty(biggest.stack, biggest.ingredient)) {
                     biggest = dix;
                  }
               } else {
                  int a = dix.amount / (weightDivider.getOrDefault(dix.stack.getItem(), 0) + dix.consumed);
                  int ba = biggest.amount / (weightDivider.getOrDefault(biggest.stack.getItem(), 0) + biggest.consumed);
                  if (ba < a) {
                     biggest = dix;
                  }
               }
            }

            if (biggest == null || i >= crafting.size() || crafting.get(i) == null) {
               return null;
            }

            weightDivider.merge(biggest.stack.getItem(), biggest.consumed, Integer::sum);
            biggest.max = Math.min(biggest.max, crafting.get(i).getMaxStackSize(biggest.stack));
            discovered.add(biggest);
         }
      }

      if (!any) {
         return null;
      } else {
         List<SlotFill.Discovered> unique = new ArrayList<>();

         label91:
         for (SlotFill.Discovered dixx : discovered) {
            if (dixx != null) {
               for (SlotFill.Discovered ui : unique) {
                  if (ItemStack.isSameItemSameComponents(dixx.stack, ui.stack)) {
                     ui.consumed = ui.consumed + dixx.consumed;
                     continue label91;
                  }
               }

               unique.add(new SlotFill.Discovered(dixx.ingredient, dixx.stack, dixx.amount, dixx.consumed, dixx.max));
            }
         }

         int maxAmount = Integer.MAX_VALUE;

         for (SlotFill.Discovered uix : unique) {
            maxAmount = Math.min(maxAmount, uix.amount / uix.consumed);
         }

         for (SlotFill.Discovered dx : discovered) {
            if (dx != null) {
               maxAmount = Math.min(maxAmount, Math.max(1, dx.max / Math.max(1, dx.consumed)));
            }
         }

         long wanted = (long)amount + (long)batchesPresent(ingredients, crafting, output, expectedOutput);
         maxAmount = (int)Math.min((long)maxAmount, wanted);
         if (maxAmount <= 0) {
            return null;
         } else {
            List<ItemStack> desired = new ArrayList<>();

            for (SlotFill.Discovered dixxx : discovered) {
               if (dixxx == null) {
                  desired.add(ItemStack.EMPTY);
               } else {
                  desired.add(dixxx.stack.copyWithCount(dixxx.consumed * maxAmount));
               }
            }

            return desired;
         }
      }
   }

   private static int batchesPresent(List<List<ItemStack>> ingredients, List<Slot> crafting, @Nullable Slot output, ItemStack expectedOutput) {
      if (output != null && output.hasItem() && !expectedOutput.isEmpty() && !ItemStack.isSameItemSameComponents(output.getItem(), expectedOutput)) {
         return 0;
      } else {
         long amount = Long.MAX_VALUE;

         for (int i = 0; i < ingredients.size(); i++) {
            ItemStack have = i < crafting.size() && crafting.get(i) != null ? crafting.get(i).getItem() : ItemStack.EMPTY;
            List<ItemStack> ing = ingredients.get(i);
            if (ing.isEmpty()) {
               if (!have.isEmpty()) {
                  return 0;
               }
            } else {
               Iterator var9 = ing.iterator();

               ItemStack alt;
               int per;
               do {
                  if (!var9.hasNext()) {
                     return 0;
                  }

                  alt = (ItemStack)var9.next();
                  per = Math.max(1, alt.getCount());
               } while (!matches(have, alt) || have.getCount() < per);

               amount = Math.min(amount, (long)(have.getCount() / per));
            }
         }

         return amount < Long.MAX_VALUE && amount > 0L ? (int)amount : 0;
      }
   }

   public static boolean serverSupported() {
      ClientPacketListener c = Minecraft.getInstance().getConnection();

      try {
         return c != null && Net.serverHasChannel(TransferNetwork.FillPayload.TYPE);
      } catch (Throwable var2) {
         return false;
      }
   }

   private static final int MAX_FILL_CLICKS = 256;
   private static long lastFillTick = Long.MIN_VALUE;
   private static long clickWindowStart;
   private static int clickWindowCount;

   private static boolean isCurrentMenu(AbstractContainerMenu menu) {
      Player player = Minecraft.getInstance().player;
      return player != null && menu == player.containerMenu;
   }

   public static boolean fill(
      AbstractContainerMenu menu, List<Slot> sources, List<Slot> crafting, @Nullable Slot output, List<ItemStack> stacks, Transfer.Destination destination
   ) {
      if (!isCurrentMenu(menu)) {
         return false;
      } else if (serverSupported()) {
         Minecraft mc = Minecraft.getInstance();
         long tick = mc.level == null ? Long.MIN_VALUE + 1L : mc.level.getGameTime();
         if (tick == lastFillTick) {
            return false;
         }

         lastFillTick = tick;
         int action = switch (destination) {
            case NONE -> 0;
            case CURSOR -> 1;
            case INVENTORY -> 2;
         };
         List<Integer> ids = new ArrayList<>();

         for (Slot s : sources) {
            if (s != null) {
               ids.add(s.index);
            }
         }

         List<Integer> craft = new ArrayList<>();

         for (Slot sx : crafting) {
            craft.add(sx == null ? -1 : sx.index);
         }

         Net.sendToServer(
            new TransferNetwork.FillPayload(
               menu.containerId, action, ids, craft, output == null ? -1 : output.index, stacks.stream().<ItemStack>map(ItemStack::copy).toList()
            )
         );
         return true;
      } else {
         return clientFill(menu, sources, crafting, output, stacks, destination);
      }
   }

   public static boolean clientFill(
      AbstractContainerMenu menu, List<Slot> sources, List<Slot> crafting, @Nullable Slot output, List<ItemStack> stacks, Transfer.Destination destination
   ) {
      Minecraft mc = Minecraft.getInstance();
      MultiPlayerGameMode gm = mc.gameMode;
      Player player = mc.player;
      if (gm != null && player != null && menu == player.containerMenu && menu.getCarried().isEmpty()) {
         for (int i = 0; i < stacks.size(); i++) {
            if (!stacks.get(i).isEmpty() && (i >= crafting.size() || crafting.get(i) == null)) {
               return false;
            }
         }

         long now = net.minecraft.Util.getMillis();
         if (now - clickWindowStart >= 1000L) {
            clickWindowStart = now;
            clickWindowCount = 0;
         }

         int clearClicks = 0;

         for (Slot slot : crafting) {
            if (slot != null && slot.hasItem()) {
               clearClicks++;
            }
         }

         if (clickWindowCount > 0 && clickWindowCount + clearClicks > MAX_FILL_CLICKS) {
            return false;
         }

         for (Slot slot : crafting) {
            if (slot != null && slot.hasItem()) {
               gm.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.QUICK_MOVE, player);
            }
         }

         clickWindowCount += clearClicks;

         for (Slot slot : crafting) {
            if (slot != null && slot.hasItem()) {
               return false;
            }
         }

         int clicks = place(menu, sources, crafting, stacks, null, null);
         if (clicks < 0 || clicks > MAX_FILL_CLICKS || clickWindowCount > clearClicks && clickWindowCount + clicks > MAX_FILL_CLICKS) {
            return false;
         }

         clickWindowCount += clicks;
         if (place(menu, sources, crafting, stacks, gm, player) < 0) {
            rollback(menu, sources, crafting, gm, player);
            return false;
         }

         clickOutput(menu, output, destination);
         return true;
      } else {
         return false;
      }
   }

   private static int place(
      AbstractContainerMenu menu, List<Slot> sources, List<Slot> crafting, List<ItemStack> stacks, @Nullable MultiPlayerGameMode gm, @Nullable Player player
   ) {
      boolean dry = gm == null || player == null;
      int[] counts = new int[sources.size()];

      for (int j = 0; j < counts.length; j++) {
         Slot s = sources.get(j);
         counts[j] = s == null ? 0 : s.getItem().getCount();
      }

      int clicks = 0;

      for (int i = 0; i < stacks.size(); i++) {
         ItemStack stack = stacks.get(i);
         if (!stack.isEmpty()) {
            if (i >= crafting.size() || crafting.get(i) == null) {
               return -1;
            }

            Slot target = crafting.get(i);
            int needed = stack.getCount();

            for (int j = 0; j < sources.size() && needed > 0; j++) {
               Slot input = sources.get(j);
               int c = counts[j];
               if (input != null
                  && c > 0
                  && !crafting.contains(input)
                  && ItemStack.isSameItemSameComponents(input.getItem(), stack)
                  && !dev.lorp.tei.api.TeiProtectedItems.isProtected(player, input.getItem())) {
                  if (c <= needed) {
                     clicks += 2;
                     if (!dry) {
                        click(gm, player, menu, input, 0);
                        click(gm, player, menu, target, 0);
                     }

                     needed -= c;
                     counts[j] = 0;
                  } else {
                     int half = (c + 1) / 2;
                     int one = needed;
                     int whole = c - needed;
                     int halved = half >= needed ? half - needed : Integer.MAX_VALUE;
                     if (halved <= one && halved <= whole) {
                        clicks += halved + 2;
                        if (!dry) {
                           click(gm, player, menu, input, 1);
                           for (int k = 0; k < halved; k++) {
                              click(gm, player, menu, input, 1);
                           }

                           click(gm, player, menu, target, 0);
                        }
                     } else if (whole < one) {
                        clicks += whole + 2;
                        if (!dry) {
                           click(gm, player, menu, input, 0);
                           for (int k = 0; k < whole; k++) {
                              click(gm, player, menu, input, 1);
                           }

                           click(gm, player, menu, target, 0);
                        }
                     } else {
                        clicks += one + 2;
                        if (!dry) {
                           click(gm, player, menu, input, 0);
                           for (int k = 0; k < one; k++) {
                              click(gm, player, menu, target, 1);
                           }

                           click(gm, player, menu, input, 0);
                        }
                     }

                     counts[j] = c - needed;
                     needed = 0;
                  }

                  if (!dry && !menu.getCarried().isEmpty()) {
                     return -1;
                  }
               }
            }

            if (needed > 0) {
               return -1;
            }

            if (!dry && (!ItemStack.isSameItemSameComponents(target.getItem(), stack) || target.getItem().getCount() != stack.getCount())) {
               return -1;
            }
         }
      }

      return clicks;
   }

   private static void click(MultiPlayerGameMode gm, Player player, AbstractContainerMenu menu, Slot slot, int button) {
      gm.handleInventoryMouseClick(menu.containerId, slot.index, button, ClickType.PICKUP, player);
   }

   private static void rollback(AbstractContainerMenu menu, List<Slot> sources, List<Slot> crafting, MultiPlayerGameMode gm, Player player) {
      ItemStack carried = menu.getCarried();
      if (!carried.isEmpty()) {
         for (Slot s : sources) {
            if (s != null && !crafting.contains(s) && s.container instanceof Inventory) {
               ItemStack in = s.getItem();
               if (in.isEmpty() || ItemStack.isSameItemSameComponents(in, carried) && in.getCount() < in.getMaxStackSize()) {
                  click(gm, player, menu, s, 0);
                  carried = menu.getCarried();
                  if (carried.isEmpty()) {
                     break;
                  }
               }
            }
         }
      }

      for (Slot slot : crafting) {
         if (slot != null && slot.hasItem()) {
            gm.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.QUICK_MOVE, player);
         }
      }
   }

   public static void clickOutput(AbstractContainerMenu menu, @Nullable Slot output, Transfer.Destination destination) {
      Minecraft mc = Minecraft.getInstance();
      if (output != null && mc.gameMode != null && mc.player != null) {
         if (destination == Transfer.Destination.CURSOR) {
            mc.gameMode.handleInventoryMouseClick(menu.containerId, output.index, 0, ClickType.PICKUP, mc.player);
         } else if (destination == Transfer.Destination.INVENTORY) {
            mc.gameMode.handleInventoryMouseClick(menu.containerId, output.index, 0, ClickType.QUICK_MOVE, mc.player);
         }
      }
   }

   private static final class Discovered {
      final ItemStack ingredient;
      final ItemStack stack;
      int amount;
      int consumed;
      int max;

      Discovered(ItemStack ingredient, ItemStack stack, int amount, int consumed, int max) {
         this.ingredient = ingredient;
         this.stack = stack.copy();
         this.amount = amount;
         this.consumed = consumed;
         this.max = max;
      }
   }
}
