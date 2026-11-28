package com.yanny.ali.neoforge.network;

import com.yanny.ali.network.AbstractServer;
import com.yanny.ali.network.DoneMessage;
import com.yanny.ali.network.LootDataChunkMessage;
import com.yanny.ali.network.RequestLootDataMessage;
import com.yanny.ali.network.StartMessage;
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
