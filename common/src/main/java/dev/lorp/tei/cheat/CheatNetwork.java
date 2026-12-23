package dev.lorp.tei.cheat;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class CheatNetwork {
   private CheatNetwork() {
   }

   private static final int MAX_PER_SECOND = 40;
   private static final java.util.Map<java.util.UUID, long[]> RATE = new java.util.concurrent.ConcurrentHashMap<>();

   public static void init() {
      register();
      dev.lorp.tei.platform.ServerHooks.DISCONNECT.add(player -> RATE.remove(player.getUUID()));
      dev.lorp.tei.platform.ServerHooks.STOPPED.add(server -> RATE.clear());
   }

   private static void register() {
      Net.toServer(CheatNetwork.CreateItemPayload.TYPE, CheatNetwork.CreateItemPayload.CODEC, "1", (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
               handle(player, payload);
            }
         }));
   }

   private static boolean rateLimited(ServerPlayer player) {
      long now = player.serverLevel().getGameTime();
      // Start the window now: a Long.MIN_VALUE start made "now - e[0]" overflow to a negative number, so the window never
      // reset and every request after the 40th was dropped until the player reconnected.
      long[] e = RATE.computeIfAbsent(player.getUUID(), k -> new long[]{now, 0L});
      if (now - e[0] >= 20L || now < e[0]) {
         e[0] = now;
         e[1] = 0L;
      }

      return ++e[1] > MAX_PER_SECOND;
   }

   private static void handle(ServerPlayer player, CheatNetwork.CreateItemPayload payload) {
      if (!CheatServerConfig.canCheat(player)) {
         TrulyEnoughItems.LOGGER.debug("[TEI] {} may not cheat items; request ignored", player.getGameProfile().getName());
         player.displayClientMessage(Component.translatableWithFallback("tei.cheat.denied", "You are not allowed to cheat items on this server").withStyle(ChatFormatting.RED), true);
         if (payload.mode() == 1) {
            player.containerMenu.sendAllDataToRemote();
         }
      } else if (payload.mode() == 1 && player.containerMenu != null && dev.lorp.tei.api.TeiProtectedItems.isProtected(player, player.containerMenu.getCarried())) {
         // Never delete or replace a held stack another mod protects (e.g. a favorite that must stay in the inventory).
         protectedMessage(player);
         player.containerMenu.sendAllDataToRemote();
      } else if (rateLimited(player)) {
         player.displayClientMessage(
            Component.translatableWithFallback("tei.cheat.too_fast", "Too many items at once: wait a second").withStyle(ChatFormatting.RED), true
         );
         if (payload.mode() == 1) {
            player.containerMenu.sendAllDataToRemote();
         }
      } else {
         ItemStack stack = payload.stack().copy();
         if (!stack.isEmpty()) {
            if (!stack.getItem().isEnabled(player.serverLevel().enabledFeatures())) {
               return;
            }

            stack.setCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
            TrulyEnoughItems.LOGGER.info("[TEI] {} cheated in {} x{}", player.getGameProfile().getName(), BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount());
         }

         if (payload.mode() == 1) {
            if (player.containerMenu != null) {
               player.containerMenu.setCarried(stack.copy());
               player.containerMenu.broadcastChanges();
            }
         } else if (payload.mode() >= 2 && payload.mode() <= 10) {
            if (!stack.isEmpty()) {
               int slot = payload.mode() - 2;
               if (player.getInventory().getItem(slot).isEmpty()) {
                  player.getInventory().setItem(slot, stack.copy());
               } else {
                  give(player, stack);
               }
            }

            player.containerMenu.broadcastChanges();
         } else if (!stack.isEmpty()) {
            give(player, stack);
            player.containerMenu.broadcastChanges();
         }
      }
   }

   private static void protectedMessage(ServerPlayer player) {
      player.displayClientMessage(
         Component.translatableWithFallback("tei.cheat.protected", "This item is protected and stays where it is").withStyle(ChatFormatting.RED), true
      );
   }

   private static void give(ServerPlayer player, ItemStack stack) {
      ItemStack give = stack.copy();
      if (!player.getInventory().add(give) && !give.isEmpty()) {
         player.drop(give, false);
      }
   }

   public static record CreateItemPayload(int mode, ItemStack stack) implements CustomPacketPayload {
      public static final Type<CheatNetwork.CreateItemPayload> TYPE = new Type(TrulyEnoughItems.id("create_item"));
      public static final StreamCodec<RegistryFriendlyByteBuf, CheatNetwork.CreateItemPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT,
         CheatNetwork.CreateItemPayload::mode,
         ItemStack.OPTIONAL_STREAM_CODEC,
         CheatNetwork.CreateItemPayload::stack,
         CheatNetwork.CreateItemPayload::new
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}
