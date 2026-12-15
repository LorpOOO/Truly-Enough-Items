package dev.lorp.tei.cheat;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class CheatNetwork {
   private CheatNetwork() {
   }

   public static void init() {
      register();
   }

   private static void register() {
      Net.toServer(CheatNetwork.CreateItemPayload.TYPE, CheatNetwork.CreateItemPayload.CODEC, "1", (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
               handle(player, payload);
            }
         }));
   }

   private static void handle(ServerPlayer player, CheatNetwork.CreateItemPayload payload) {
      if (CheatServerConfig.canCheat(player)) {
         ItemStack stack = payload.stack().copy();
         if (!stack.isEmpty()) {
            if (!stack.getItem().isEnabled(player.serverLevel().enabledFeatures())) {
               return;
            }

            // Same ceiling as the vanilla creative handler: never more than one full stack per request.
            stack.setCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
         }

         if (payload.mode() == 1) {
            if (player.containerMenu != null) {
               player.containerMenu.setCarried(stack.copy());
               player.containerMenu.broadcastChanges();
            }
         } else if (payload.mode() >= 2 && payload.mode() <= 10) {
            // Cheat to hotbar: mode 2 + hotbar slot.
            player.getInventory().setItem(payload.mode() - 2, stack.copy());
            player.containerMenu.broadcastChanges();
         } else if (!stack.isEmpty()) {
            ItemStack give = stack.copy();
            if (!player.getInventory().add(give) && !give.isEmpty()) {
               player.drop(give, false);
            }

            player.containerMenu.broadcastChanges();
         }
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
