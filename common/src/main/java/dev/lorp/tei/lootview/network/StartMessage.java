package dev.lorp.tei.lootview.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class StartMessage implements CustomPacketPayload {
   public static final Type<StartMessage> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("tei", "lootview_loot_table_start"));
   public static final StreamCodec<RegistryFriendlyByteBuf, StartMessage> CODEC = new StreamCodec<RegistryFriendlyByteBuf, StartMessage>() {
      @NotNull
      public StartMessage decode(RegistryFriendlyByteBuf buf) {
         return new StartMessage(buf);
      }

      public void encode(RegistryFriendlyByteBuf buf, StartMessage message) {
         message.write(buf);
      }
   };
   public final int totalMessages;

   public StartMessage(int totalMessages) {
      this.totalMessages = totalMessages;
   }

   public StartMessage(FriendlyByteBuf buf) {
      this.totalMessages = buf.readInt();
   }

   public void write(FriendlyByteBuf buf) {
      buf.writeInt(this.totalMessages);
   }

   @NotNull
   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
