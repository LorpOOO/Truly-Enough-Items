package dev.lorp.tei.fabric;

import dev.lorp.tei.platform.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

final class FabricClientNetwork {
   private FabricClientNetwork() {
   }

   static void send(CustomPacketPayload payload) {
      ClientPlayNetworking.send(payload);
   }

   static boolean canSend(Type<?> type) {
      return ClientPlayNetworking.canSend(type) && FabricNetwork.versionMatches(ClientPlayNetworking.getSendable(), type);
   }

   static void init() {
      for (Net.Registration<?> r : Net.registrations()) {
         if (r.toClient()) {
            register(r);
         }
      }
   }

   private static <T extends CustomPacketPayload> void register(Net.Registration<T> r) {
      ClientPlayNetworking.registerGlobalReceiver(r.type(), (payload, ctx) -> r.handler().accept(payload, FabricNetwork.context(ctx.player(), ctx.client())));
      ClientPlayNetworking.registerGlobalReceiver(FabricNetwork.marker(r), (payload, ctx) -> {
      });
   }
}
