package dev.lorp.tei.loot;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import io.netty.buffer.Unpooled;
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
   private static final int CHUNK_BYTES = 512 * 1024;
   private static final int MAX_ENTRY_BYTES = 1000 * 1024;
   private static List<LootNetwork.LootSyncPayload> cache;
   private static Object cacheKey;

   private LootNetwork() {
   }

   public static void init() {
      register();
      ServerHooks.DATAPACK_SYNC.add(LootNetwork::onDatapackSync);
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

   private static synchronized List<LootNetwork.LootSyncPayload> payloads(MinecraftServer server) {
      Object key = server.reloadableRegistries();
      if (cache == null || cacheKey != key) {
         cacheKey = key;
         try {
            cache = split(server, LootAnalyzer.analyze(server.reloadableRegistries()));
         } catch (Throwable var3) {
            TrulyEnoughItems.LOGGER.error("[TEI] Loot analysis failed; sending no loot data until the next reload", var3);
            cache = List.of(new LootNetwork.LootSyncPayload(true, List.of()));
         }
      }

      return cache;
   }

   private static List<LootNetwork.LootSyncPayload> split(MinecraftServer server, List<LootInfo> all) {
      List<LootNetwork.LootSyncPayload> payloads = new ArrayList<>();
      List<LootInfo> chunk = new ArrayList<>();
      int bytes = 0;
      int skipped = 0;
      RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());

      try {
         for (LootInfo info : all) {
            buf.clear();
            LootInfo.STREAM_CODEC.encode(buf, info);
            int size = buf.readableBytes();
            if (size > MAX_ENTRY_BYTES) {
               skipped++;
               continue;
            }

            if (!chunk.isEmpty() && bytes + size > CHUNK_BYTES) {
               payloads.add(new LootNetwork.LootSyncPayload(payloads.isEmpty(), List.copyOf(chunk)));
               chunk.clear();
               bytes = 0;
            }

            chunk.add(info);
            bytes += size;
         }
      } finally {
         buf.release();
      }

      if (!chunk.isEmpty() || payloads.isEmpty()) {
         payloads.add(new LootNetwork.LootSyncPayload(payloads.isEmpty(), List.copyOf(chunk)));
      }

      if (skipped > 0) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Skipped {} loot table(s) too large to sync", skipped);
      }

      return List.copyOf(payloads);
   }

   private static void onDatapackSync(MinecraftServer server, List<ServerPlayer> relevant) {
      List<ServerPlayer> players = relevant.stream().filter(px -> Net.hasChannel(px, LootNetwork.LootSyncPayload.TYPE)).toList();
      if (!players.isEmpty()) {
         List<LootNetwork.LootSyncPayload> payloads = payloads(server);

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
