package dev.lorp.tei.lootview.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class DoneMessage implements CustomPacketPayload {
   public static final Type<DoneMessage> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("tei", "lootview_loot_table_done"));
   public static final StreamCodec<RegistryFriendlyByteBuf, DoneMessage> CODEC = new StreamCodec<RegistryFriendlyByteBuf, DoneMessage>() {
      @NotNull
      public DoneMessage decode(RegistryFriendlyByteBuf buf) {
         return new DoneMessage(buf);
      }

      public void encode(RegistryFriendlyByteBuf buf, DoneMessage message) {
         message.write(buf);
      }
   };

   public DoneMessage() {
   }

   public DoneMessage(FriendlyByteBuf buf) {
   }

   public void write(FriendlyByteBuf buf) {
   }

   @NotNull
   public Type<? extends CustomPacketPayload> type() {
      return TYPE;
   }
}
