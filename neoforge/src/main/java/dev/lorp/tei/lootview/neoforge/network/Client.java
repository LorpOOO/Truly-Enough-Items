package dev.lorp.tei.lootview.neoforge.network;

import dev.lorp.tei.lootview.network.AbstractClient;
import dev.lorp.tei.lootview.network.DoneMessage;
import dev.lorp.tei.lootview.network.LootDataChunkMessage;
import dev.lorp.tei.lootview.network.RequestLootDataMessage;
import dev.lorp.tei.lootview.network.StartMessage;
import dev.lorp.tei.platform.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// The payloads are registered on the network thread; the handling is moved to the main thread, as on Fabric, so it cannot
// race a reload that clears the loot data mid-assembly.
public class Client extends AbstractClient {
   public void onLootDataChunk(LootDataChunkMessage msg, IPayloadContext contextSupplier) {
      contextSupplier.enqueueWork(() -> super.onLootDataChunk(msg));
   }

   public void onStart(StartMessage msg, IPayloadContext contextSupplier) {
      contextSupplier.enqueueWork(() -> super.onStart(msg));
   }

   public void onDone(DoneMessage msg, IPayloadContext contextSupplier) {
      contextSupplier.enqueueWork(() -> super.onDone(msg));
   }

   @Override
   public void sendLootDataToPlayer(RequestLootDataMessage message) {
      ClientPacketListener listener = Minecraft.getInstance().getConnection();
      if (listener != null && listener.hasChannel(StartMessage.TYPE)) {
         Net.sendToServer(message);
      }
   }
}
