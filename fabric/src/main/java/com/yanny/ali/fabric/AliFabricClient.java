package com.yanny.ali.fabric;

import com.yanny.ali.compatibility.common.EntityStorage;
import com.yanny.ali.manager.PluginManager;
import com.yanny.ali.network.AbstractClient;
import com.yanny.ali.network.DoneMessage;
import com.yanny.ali.network.LootDataChunkMessage;
import com.yanny.ali.network.RequestLootDataMessage;
import com.yanny.ali.network.StartMessage;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** The client half of the bundled Advanced Loot Info on Fabric, apart so a dedicated server never loads it. */
public final class AliFabricClient {
   private AliFabricClient() {
   }

   public static void init() {
      new AbstractClient() {
         {
            ClientPlayNetworking.registerGlobalReceiver(LootDataChunkMessage.TYPE, (msg, ctx) -> this.onLootDataChunk(msg));
            ClientPlayNetworking.registerGlobalReceiver(StartMessage.TYPE, (msg, ctx) -> this.onStart(msg));
            ClientPlayNetworking.registerGlobalReceiver(DoneMessage.TYPE, (msg, ctx) -> this.onDone(msg));
         }

         @Override
         public void sendLootDataToPlayer(RequestLootDataMessage message) {
            if (ClientPlayNetworking.canSend(RequestLootDataMessage.TYPE)) {
               ClientPlayNetworking.send(message);
            }
         }
      };
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
         AliFabric.commonSetup();
         PluginManager.getInstance().registerClientEvent();
      });
      ClientPlayConnectionEvents.JOIN
         .register((handler, sender, client) -> PluginManager.getInstance().clientRegistry.loggingIn(ClientPlayNetworking.canSend(RequestLootDataMessage.TYPE)));
      ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
         PluginManager.getInstance().clientRegistry.loggingOut();
         EntityStorage.onUnloadLevel();
      });
   }
}
