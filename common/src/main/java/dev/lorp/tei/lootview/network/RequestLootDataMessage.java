package dev.lorp.tei.lootview.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class RequestLootDataMessage implements CustomPacketPayload {
   public static final Type<RequestLootDataMessage> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("tei", "lootview_request_loot_data"));
   public static final StreamCodec<RegistryFriendlyByteBuf, RequestLootDataMessage> CODEC = new StreamCodec<RegistryFriendlyByteBuf, RequestLootDataMessage>() {
      @NotNull
      public RequestLootDataMessage decode(RegistryFriendlyByteBuf buf) {
         return new RequestLootDataMessage(buf);
      }

      public void encode(RegistryFriendlyByteBuf buf, RequestLootDataMessage message) {
         message.write(buf);
      }
   };

   public RequestLootDataMessage() {
   }

   public RequestLootDataMessage(FriendlyByteBuf buf) {
   }

   public void write(FriendlyByteBuf buf) {
   }

   @NotNull
   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
