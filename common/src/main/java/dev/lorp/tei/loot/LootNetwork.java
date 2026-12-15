package dev.lorp.tei.loot;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class LootNetwork {
   private static final int CHUNK = 200;
   private static List<LootInfo> cache;
   private static Object cacheKey;

   private LootNetwork() {
   }

   public static void init() {
      register();
      ServerHooks.DATAPACK_SYNC.add(LootNetwork::onDatapackSync);
      // Like OreNetwork/StructureNetwork: the key is the server's reloadable registries, so drop both on stop.
      ServerHooks.STOPPED.add(s -> clearCache());
   }

   private static synchronized void clearCache() {
      cache = null;
      cacheKey = null;
   }

   private static void register() {
      Net.toClient(
         LootNetwork.LootSyncPayload.TYPE,
         LootNetwork.LootSyncPayload.CODEC,
         "1",
         (payload, ctx) -> ctx.enqueueWork(() -> LootData.receive(payload.first(), payload.tables()))
      );
   }

   private static synchronized List<LootInfo> analysis(MinecraftServer server) {
      Object key = server.reloadableRegistries();
      if (cache == null || cacheKey != key) {
         try {
            cache = LootAnalyzer.analyze(server);
            cacheKey = key;
         } catch (Throwable var3) {
            TrulyEnoughItems.LOGGER.error("[TEI] Loot analysis failed; sending no loot data", var3);
            return List.of();
         }
      }

      return cache;
   }

   private static void onDatapackSync(MinecraftServer server, List<ServerPlayer> relevant) {
      List<ServerPlayer> players = relevant.stream().filter(px -> Net.hasChannel(px, LootNetwork.LootSyncPayload.TYPE)).toList();
      if (!players.isEmpty()) {
         List<LootInfo> all = analysis(server);
         List<LootNetwork.LootSyncPayload> payloads = new ArrayList<>();

         for (int i = 0; i < all.size() || i == 0; i += 200) {
            payloads.add(new LootNetwork.LootSyncPayload(i == 0, List.copyOf(all.subList(i, Math.min(all.size(), i + 200)))));
         }

         for (ServerPlayer p : players) {
            for (LootNetwork.LootSyncPayload payload : payloads) {
               Net.sendToPlayer(p, payload);
            }
         }
      }
   }

   public static record LootSyncPayload(boolean first, List<LootInfo> tables) implements CustomPacketPayload {
      public static final Type<LootNetwork.LootSyncPayload> TYPE = new Type(TrulyEnoughItems.id("loot_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, LootNetwork.LootSyncPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.BOOL,
         LootNetwork.LootSyncPayload::first,
         LootInfo.STREAM_CODEC.apply(ByteBufCodecs.list()),
         LootNetwork.LootSyncPayload::tables,
         LootNetwork.LootSyncPayload::new
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}
