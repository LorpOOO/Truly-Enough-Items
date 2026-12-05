package dev.lorp.tei.lootview.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public record LootDataChunkMessage(int index, byte[] data) implements CustomPacketPayload {
   public static final Type<LootDataChunkMessage> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("tei", "lootview_loot_data_chunk"));
   public static final StreamCodec<RegistryFriendlyByteBuf, LootDataChunkMessage> CODEC = StreamCodec.composite(
      ByteBufCodecs.INT, LootDataChunkMessage::index, ByteBufCodecs.BYTE_ARRAY, LootDataChunkMessage::data, LootDataChunkMessage::new
   );

   @NotNull
   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
