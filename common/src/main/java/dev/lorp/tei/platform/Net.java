package dev.lorp.tei.platform;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class Net {
   private static final List<Net.Registration<?>> REGISTRATIONS = new ArrayList<>();

   private Net() {
   }

   public static <T extends CustomPacketPayload> void toClient(
      Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, String version, BiConsumer<T, Net.Context> handler
   ) {
      REGISTRATIONS.add(new Net.Registration<>(type, codec, handler, true, version));
   }

   public static <T extends CustomPacketPayload> void toServer(
      Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, String version, BiConsumer<T, Net.Context> handler
   ) {
      REGISTRATIONS.add(new Net.Registration<>(type, codec, handler, false, version));
   }

   public static List<Net.Registration<?>> registrations() {
      return Collections.unmodifiableList(REGISTRATIONS);
   }

   public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
      Services.NETWORK.sendToPlayer(player, payload);
   }

   public static void sendToServer(CustomPacketPayload payload) {
      Services.NETWORK.sendToServer(payload);
   }

   public static boolean hasChannel(ServerPlayer player, Type<?> type) {
      return Services.NETWORK.hasChannel(player, type);
   }

   public static boolean serverHasChannel(Type<?> type) {
      return Services.NETWORK.serverHasChannel(type);
   }

   public interface Context {
      Player player();

      void enqueueWork(Runnable var1);
   }

   public static record Registration<T extends CustomPacketPayload>(
      Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, Net.Context> handler, boolean toClient, String version
   ) {
   }

   public interface Sender {
      void sendToPlayer(ServerPlayer var1, CustomPacketPayload var2);

      void sendToServer(CustomPacketPayload var1);

      boolean hasChannel(ServerPlayer var1, Type<?> var2);

      boolean serverHasChannel(Type<?> var1);
   }
}
