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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class TransferNetwork {
   private TransferNetwork() {
   }

   public static void init() {
      register();
   }

   private static void register() {
      Net.toServer(TransferNetwork.FillPayload.TYPE, TransferNetwork.FillPayload.CODEC, "1", (payload, ctx) -> ctx.enqueueWork(() -> apply(payload, ctx)));
   }

   /** Game tick of each player's last accepted fill, so a client cannot queue more than one per tick. */
   private static final java.util.Map<java.util.UUID, Long> LAST_FILL = new java.util.concurrent.ConcurrentHashMap<>();

   private static void apply(TransferNetwork.FillPayload p, Net.Context ctx) {
      if (ctx.player() instanceof ServerPlayer player && !player.isSpectator()) {
         long now = player.serverLevel().getGameTime();
         Long last = LAST_FILL.put(player.getUUID(), now);
         if (last != null && last == now) {
            return;
         }

         AbstractContainerMenu menu = player.containerMenu;
         if (menu != null && menu.containerId == p.containerId() && menu.stillValid(player)) {
            List<Slot> slots = new ArrayList<>();
            List<Slot> crafting = new ArrayList<>();
            java.util.Set<Integer> seen = new java.util.HashSet<>();

            for (int i : p.slots()) {
               if (i < 0 || i >= menu.slots.size()) {
                  return;
               }

               if (seen.add(i)) {
                  slots.add((Slot)menu.slots.get(i));
               }
            }

            for (int i : p.crafting()) {
               crafting.add(i >= 0 && i < menu.slots.size() ? (Slot)menu.slots.get(i) : null);
            }

            Slot output = p.output() >= 0 && p.output() < menu.slots.size() ? (Slot)menu.slots.get(p.output()) : null;
            List<ItemStack> stacks = new ArrayList<>();

            for (ItemStack s : p.stacks()) {
               stacks.add(s.copy());
            }

            if (crafting.size() < stacks.size()) {
               return;
            }

            List<ItemStack> rubble = new ArrayList<>();

            for (Slot s : crafting) {
               if (s != null && s.mayPickup(player) && !s.getItem().isEmpty()) {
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
                           if (!sx.mayPickup(player)) {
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

         if (!craftingSet.contains(s) && s.mayPickup(player)) {
            ItemStack st = s.getItem();
            if (ItemStack.isSameItemSameComponents(stack, st)) {
               int wanted = amount - grabbed;
               ItemStack taken;
               if (st.getCount() <= wanted) {
                  taken = st.copy();
                  grabbed += taken.getCount();
                  s.set(ItemStack.EMPTY);
               } else {
                  // Slot.remove goes through the container (extractItem for item handlers); never mutate getItem() in place.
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
         int n = Math.min(buf.readVarInt(), 1024);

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
