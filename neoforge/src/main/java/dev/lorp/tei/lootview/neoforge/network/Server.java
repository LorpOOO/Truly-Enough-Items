package dev.lorp.tei.lootview.neoforge.network;

import dev.lorp.tei.lootview.network.AbstractServer;
import dev.lorp.tei.lootview.network.DoneMessage;
import dev.lorp.tei.lootview.network.LootDataChunkMessage;
import dev.lorp.tei.lootview.network.RequestLootDataMessage;
import dev.lorp.tei.lootview.network.StartMessage;
import dev.lorp.tei.platform.Net;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public class Server extends AbstractServer {
   public void onStartSendingLootData(RequestLootDataMessage ignoredMessage, IPayloadContext contextSupplier) {
      contextSupplier.enqueueWork(() -> this.syncLootTables(contextSupplier.player()));
   }

   @Override
   protected void sendStartMessage(ServerPlayer serverPlayer, StartMessage message) {
      if (serverPlayer.connection.hasChannel(StartMessage.TYPE)) {
         Net.sendToPlayer(serverPlayer, message);
      }
   }

   @Override
   protected void sendLootDataChunkMessage(ServerPlayer serverPlayer, LootDataChunkMessage message) {
      if (serverPlayer.connection.hasChannel(LootDataChunkMessage.TYPE)) {
         Net.sendToPlayer(serverPlayer, message);
      }
   }

   @Override
   protected void sendDoneMessage(ServerPlayer serverPlayer, DoneMessage message) {
      if (serverPlayer.connection.hasChannel(DoneMessage.TYPE)) {
         Net.sendToPlayer(serverPlayer, message);
      }
   }
}
