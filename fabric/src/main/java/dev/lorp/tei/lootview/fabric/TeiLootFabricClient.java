package dev.lorp.tei.lootview.fabric;

import dev.lorp.tei.lootview.compatibility.common.EntityStorage;
import dev.lorp.tei.lootview.manager.PluginManager;
import dev.lorp.tei.lootview.network.AbstractClient;
import dev.lorp.tei.lootview.network.DoneMessage;
import dev.lorp.tei.lootview.network.LootDataChunkMessage;
import dev.lorp.tei.lootview.network.RequestLootDataMessage;
import dev.lorp.tei.lootview.network.StartMessage;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** The client half of the bundled the loot view on Fabric, apart so a dedicated server never loads it. */
public final class TeiLootFabricClient {
   private TeiLootFabricClient() {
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
         TeiLootFabric.commonSetup();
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
