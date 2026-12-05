package dev.lorp.tei.lootview.neoforge.network;

import dev.lorp.tei.lootview.network.DoneMessage;
import dev.lorp.tei.lootview.network.LootDataChunkMessage;
import dev.lorp.tei.lootview.network.RequestLootDataMessage;
import dev.lorp.tei.lootview.network.StartMessage;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public class NetworkUtils {
   public static void registerClient(PayloadRegistrar registrar, Client client) {
      registrar.executesOn(HandlerThread.NETWORK).playToClient(LootDataChunkMessage.TYPE, LootDataChunkMessage.CODEC, client::onLootDataChunk);
      registrar.executesOn(HandlerThread.NETWORK).playToClient(StartMessage.TYPE, StartMessage.CODEC, client::onStart);
      registrar.executesOn(HandlerThread.NETWORK).playToClient(DoneMessage.TYPE, DoneMessage.CODEC, client::onDone);
   }

   public static void registerCommon(PayloadRegistrar registrar, Server server) {
      registrar.executesOn(HandlerThread.NETWORK).playToServer(RequestLootDataMessage.TYPE, RequestLootDataMessage.CODEC, server::onStartSendingLootData);
   }
}
