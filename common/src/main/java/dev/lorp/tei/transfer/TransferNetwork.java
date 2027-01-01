package dev.lorp.tei.transfer;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class TransferNetwork {
   private TransferNetwork() {
   }

   public static void init() {
      register();
      dev.lorp.tei.platform.ServerHooks.DISCONNECT.add(player -> LAST_FILL.remove(player.getUUID()));
      dev.lorp.tei.platform.ServerHooks.STOPPED.add(server -> LAST_FILL.clear());
   }

   private static void register() {
      Net.toServer(TransferNetwork.FillPayload.TYPE, TransferNetwork.FillPayload.CODEC, "1", (payload, ctx) -> ctx.enqueueWork(() -> apply(payload, ctx)));
   }

   public static final int MOST_SLOTS = 1024;
   private static final int FILLS_PER_TICK = 4;
   private static final java.util.Map<java.util.UUID, long[]> LAST_FILL = new java.util.concurrent.ConcurrentHashMap<>();

   private static boolean rateLimited(ServerPlayer player) {
      long now = player.serverLevel().getGameTime();
      long[] e = LAST_FILL.computeIfAbsent(player.getUUID(), k -> new long[]{Long.MIN_VALUE, 0L});
      if (e[0] != now) {
         e[0] = now;
         e[1] = 0L;
      }

      return ++e[1] > FILLS_PER_TICK;
   }

   private static boolean isPlayerSlot(Slot s) {
      return s.container instanceof Inventory;
   }

   private static boolean canTake(Player player, Slot s) {
      if (dev.lorp.tei.api.TeiProtectedItems.isProtected(player, s.getItem())) {
         return false;
      }

      return isPlayerSlot(s) ? s.mayPickup(player) : !(s instanceof ResultSlot) && s.allowModification(player);
   }

   private static void apply(TransferNetwork.FillPayload p, Net.Context ctx) {
      if (ctx.player() instanceof ServerPlayer player && !player.isSpectator()) {
         if (rateLimited(player)) {
            return;
         }

         AbstractContainerMenu menu = player.containerMenu;
         if (menu != null && menu.containerId == p.containerId() && menu.stillValid(player)) {
            List<Slot> slots = new ArrayList<>();
            List<Slot> crafting = new ArrayList<>();
            java.util.Set<Slot> craftingSet = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            Slot output = p.output() >= 0 && p.output() < menu.slots.size() ? (Slot)menu.slots.get(p.output()) : null;
            if (output != null && isPlayerSlot(output)) {
               output = null;
            }

            for (int i : p.crafting()) {
               Slot s = i >= 0 && i < menu.slots.size() ? (Slot)menu.slots.get(i) : null;
               if (s != null && (s == output || isPlayerSlot(s) || s instanceof ResultSlot || !craftingSet.add(s))) {
                  s = null;
               }

               crafting.add(s);
            }

            if (output != null && craftingSet.contains(output)) {
               output = null;
            }

            java.util.Set<Integer> seen = new java.util.HashSet<>();

            for (int i : p.slots()) {
               if (i < 0 || i >= menu.slots.size()) {
                  return;
               }

               if (seen.add(i)) {
                  Slot s = (Slot)menu.slots.get(i);
                  if (s != output && !craftingSet.contains(s) && (isPlayerSlot(s) || !(s instanceof ResultSlot))) {
                     slots.add(s);
                  }
               }
            }

            List<ItemStack> stacks = new ArrayList<>();

            for (ItemStack s : p.stacks()) {
               stacks.add(s.copy());
            }

            if (crafting.size() < stacks.size()) {
               return;
            }

            List<ItemStack> rubble = new ArrayList<>();

            for (Slot s : crafting) {
               if (s != null && canTake(player, s) && !s.getItem().isEmpty()) {
                  ItemStack taken = s.getItem();
                  rubble.add(taken.copy());
                  s.set(ItemStack.EMPTY);
                  s.onTake(player, taken);
               }
            }

            try {
               int i = 0;

               while (true) {
                  if (i >= stacks.size()) {
                     if (output != null) {
                        if (p.action() == 1) {
                           menu.clicked(output.index, 0, ClickType.PICKUP, player);
                        } else if (p.action() == 2) {
                           menu.clicked(output.index, 0, ClickType.QUICK_MOVE, player);
                           return;
                        }

                        return;
                     }

                     return;
                  }

                  ItemStack stack = stacks.get(i);
                  if (!stack.isEmpty()) {
                     int gotten = grabMatching(player, slots, rubble, crafting, stack);
                     if (gotten != stack.getCount()) {
                        if (gotten > 0) {
                           stack.setCount(gotten);
                           player.getInventory().placeItemBackInInventory(stack);
                        }
                        break;
                     }

                     Slot sx = crafting.get(i);
                     label226:
                     if (sx != null && sx.mayPlace(stack) && stack.getCount() <= sx.getMaxStackSize(stack) && stack.getCount() <= stack.getMaxStackSize()) {
                        if (!sx.getItem().isEmpty()) {
                           if (!canTake(player, sx)) {
                              player.getInventory().placeItemBackInInventory(stack);
                              break label226;
                           }

                           ItemStack taken = sx.getItem();
                           rubble.add(taken.copy());
                           sx.set(ItemStack.EMPTY);
                           sx.onTake(player, taken);
                        }

                        sx.set(stack);
                     } else {
                        player.getInventory().placeItemBackInInventory(stack);
                     }
                  }

                  i++;
               }
            } finally {
               for (ItemStack st : rubble) {
                  player.getInventory().placeItemBackInInventory(st);
               }

               menu.broadcastChanges();
            }

            return;
         }

         return;
      }
   }

   private static int grabMatching(Player player, List<Slot> slots, List<ItemStack> rubble, List<Slot> crafting, ItemStack stack) {
      int amount = stack.getCount();
      int grabbed = 0;
      java.util.Set<Slot> craftingSet = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
      craftingSet.addAll(crafting);

      for (int i = 0; i < rubble.size(); i++) {
         if (grabbed >= amount) {
            return grabbed;
         }

         ItemStack r = rubble.get(i);
         if (ItemStack.isSameItemSameComponents(stack, r)) {
            int wanted = amount - grabbed;
            if (r.getCount() <= wanted) {
               grabbed += r.getCount();
               rubble.remove(i);
               i--;
            } else {
               grabbed = amount;
               r.setCount(r.getCount() - wanted);
            }
         }
      }

      for (Slot s : slots) {
         if (grabbed >= amount) {
            return grabbed;
         }

         if (!craftingSet.contains(s) && canTake(player, s)) {
            ItemStack st = s.getItem();
            if (ItemStack.isSameItemSameComponents(stack, st)) {
               int wanted = amount - grabbed;
               ItemStack taken;
               if (st.getCount() <= wanted) {
                  taken = st.copy();
                  grabbed += taken.getCount();
                  s.set(ItemStack.EMPTY);
               } else {
                  taken = s.remove(wanted);
                  grabbed += taken.getCount();
               }

               if (!taken.isEmpty()) {
                  s.onTake(player, taken);
               }
            }
         }
      }

      return grabbed;
   }

   public static record FillPayload(int containerId, int action, List<Integer> slots, List<Integer> crafting, int output, List<ItemStack> stacks)
      implements CustomPacketPayload {
      public static final Type<TransferNetwork.FillPayload> TYPE = new Type(TrulyEnoughItems.id("fill_recipe"));
      public static final StreamCodec<RegistryFriendlyByteBuf, TransferNetwork.FillPayload> CODEC = StreamCodec.of(
         (buf, p) -> p.write(buf), TransferNetwork.FillPayload::read
      );

      private void write(RegistryFriendlyByteBuf buf) {
         buf.writeVarInt(this.containerId);
         buf.writeByte(this.action);
         buf.writeVarInt(this.slots.size());

         for (int s : this.slots) {
            buf.writeVarInt(s);
         }

         buf.writeVarInt(this.crafting.size());

         for (int s : this.crafting) {
            buf.writeVarInt(s + 1);
         }

         buf.writeVarInt(this.output + 1);
         buf.writeVarInt(this.stacks.size());

         for (ItemStack st : this.stacks) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, st);
         }
      }

      private static TransferNetwork.FillPayload read(RegistryFriendlyByteBuf buf) {
         int id = buf.readVarInt();
         int action = buf.readByte();
         List<Integer> slots = new ArrayList<>();
         int n = Math.min(buf.readVarInt(), MOST_SLOTS);

         for (int i = 0; i < n; i++) {
            slots.add(buf.readVarInt());
         }

         List<Integer> crafting = new ArrayList<>();
         n = Math.min(buf.readVarInt(), 256);

         for (int i = 0; i < n; i++) {
            crafting.add(buf.readVarInt() - 1);
         }

         int output = buf.readVarInt() - 1;
         List<ItemStack> stacks = new ArrayList<>();
         n = Math.min(buf.readVarInt(), 256);

         for (int i = 0; i < n; i++) {
            stacks.add((ItemStack)ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
         }

         return new TransferNetwork.FillPayload(id, action, slots, crafting, output, stacks);
      }

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}
