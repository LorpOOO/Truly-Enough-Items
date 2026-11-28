package dev.lorp.tei.worldgen;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class OreNetwork {
   private static final int CHUNK = 100;
   private static List<OreInfo> cache;
   private static Object cacheKey;

   private OreNetwork() {
   }

   public static void init() {
      register();
      ServerHooks.DATAPACK_SYNC.add(OreNetwork::onDatapackSync);
      ServerHooks.STOPPED.add(s -> clearCache());
   }

   private static synchronized void clearCache() {
      cache = null;
      cacheKey = null;
   }

   private static void register() {
      Net.toClient(
         OreNetwork.OreSyncPayload.TYPE,
         OreNetwork.OreSyncPayload.CODEC,
         "1",
         (payload, ctx) -> ctx.enqueueWork(() -> OreData.receive(payload.first(), payload.features()))
      );
   }

   private static synchronized List<OreInfo> analysis(MinecraftServer server) {
      if (cache == null || cacheKey != server) {
         cache = OreAnalyzer.analyze(server);
         cacheKey = server;
      }

      return cache;
   }

   private static void onDatapackSync(MinecraftServer server, List<ServerPlayer> relevant) {
      List<ServerPlayer> players = relevant.stream().filter(px -> Net.hasChannel(px, OreNetwork.OreSyncPayload.TYPE)).toList();
      if (!players.isEmpty()) {
         List<OreInfo> all;
         try {
            all = analysis(server);
         } catch (Throwable var9) {
            TrulyEnoughItems.LOGGER.error("[TEI] Ore generation analysis failed", var9);
            return;
         }

         List<OreNetwork.OreSyncPayload> payloads = new ArrayList<>();

         for (int i = 0; i < all.size() || i == 0; i += 100) {
            payloads.add(new OreNetwork.OreSyncPayload(i == 0, List.copyOf(all.subList(i, Math.min(all.size(), i + 100)))));
         }

         for (ServerPlayer p : players) {
            for (OreNetwork.OreSyncPayload payload : payloads) {
               Net.sendToPlayer(p, payload);
            }
         }
      }
   }

   public static record OreSyncPayload(boolean first, List<OreInfo> features) implements CustomPacketPayload {
      public static final Type<OreNetwork.OreSyncPayload> TYPE = new Type(TrulyEnoughItems.id("ore_sync"));
      public static final StreamCodec<FriendlyByteBuf, OreNetwork.OreSyncPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.BOOL,
         OreNetwork.OreSyncPayload::first,
         OreInfo.STREAM_CODEC.apply(ByteBufCodecs.list()),
         OreNetwork.OreSyncPayload::features,
         OreNetwork.OreSyncPayload::new
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}
