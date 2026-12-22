package dev.lorp.tei.structure;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.structure.StructureClient;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class StructureNetwork {
   private static final int CHUNK = 40;
   private static CompletableFuture<List<StructureInfo>> analysis;
   private static Object analysisKey;
   private static CompletableFuture<List<StructureInfo>> analysisSource;
   private static long analysisFailedAt;
   private static final long RETRY_MS = 60000L;
   private static final Executor ANALYZER = analyzer();

   private static Executor analyzer() {
      java.util.concurrent.ThreadPoolExecutor pool = new java.util.concurrent.ThreadPoolExecutor(
         1, 1, 30L, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "TEI-Structures");
            t.setDaemon(true);
            t.setPriority(1);
            return t;
         }
      );
      pool.allowCoreThreadTimeOut(true);
      return pool;
   }

   private StructureNetwork() {
   }

   public static void init() {
      register();
      ServerHooks.DATAPACK_SYNC.add(StructureNetwork::onDatapackSync);
      ServerHooks.STARTED.add(s -> analysis(s));
      ServerHooks.STOPPED.add(s -> clearCache());
      if (Services.PLATFORM.isClient()) {
         StructureClient.init();
      }
   }

   private static synchronized void clearCache() {
      analysis = null;
      analysisKey = null;
      analysisSource = null;
      analysisFailedAt = 0L;
   }

   private static void register() {
      Net.toClient(
         StructureNetwork.StructureSyncPayload.TYPE,
         StructureNetwork.StructureSyncPayload.CODEC,
         "1",
         (payload, ctx) -> ctx.enqueueWork(() -> StructureData.receive(payload.first(), payload.last(), payload.structures()))
      );
   }

   private static synchronized CompletableFuture<List<StructureInfo>> analysis(MinecraftServer server) {
      Object key = server.getResourceManager();
      boolean retry = analysisFailedAt != 0L && System.currentTimeMillis() - analysisFailedAt >= RETRY_MS;
      if (analysis == null || analysisKey != key || retry) {
         analysisFailedAt = 0L;
         StructureAnalyzer.Input input = StructureAnalyzer.capture(server);
         CompletableFuture<List<StructureInfo>> future = CompletableFuture.supplyAsync(() -> StructureAnalyzer.analyze(input), ANALYZER);
         analysis = future.exceptionally(t -> {
            TrulyEnoughItems.LOGGER.warn("[TEI] Structure analysis failed; it will be retried on a later sync", t);
            markFailed(future);
            return List.of();
         });
         analysisSource = future;
         analysisKey = key;
      }

      return analysis;
   }

   private static synchronized void markFailed(CompletableFuture<List<StructureInfo>> future) {
      if (analysisSource == future) {
         analysisFailedAt = Math.max(1L, System.currentTimeMillis());
      }
   }

   private static synchronized boolean isCurrent(CompletableFuture<List<StructureInfo>> future) {
      return analysis == future;
   }

   private static void onDatapackSync(MinecraftServer server, List<ServerPlayer> relevant) {
      List<ServerPlayer> players = relevant.stream().filter(p -> Net.hasChannel(p, StructureNetwork.StructureSyncPayload.TYPE)).toList();
      if (!players.isEmpty()) {
         CompletableFuture<List<StructureInfo>> future = analysis(server);
         if (future.isDone()) {
            send(players, future.join());
         } else {
            future.thenAcceptAsync(all -> {
               if (isCurrent(future)) {
                  send(players.stream().filter(p -> !p.hasDisconnected()).toList(), (List<StructureInfo>)all);
               }
            }, server);
         }
      }
   }

   private static void send(List<ServerPlayer> players, List<StructureInfo> all) {
      if (!players.isEmpty()) {
         List<StructureNetwork.StructureSyncPayload> payloads = new ArrayList<>();

         for (int i = 0; i < all.size() || i == 0; i += 40) {
            int end = Math.min(all.size(), i + 40);
            payloads.add(new StructureNetwork.StructureSyncPayload(i == 0, end >= all.size(), List.copyOf(all.subList(i, end))));
         }

         for (ServerPlayer p : players) {
            for (StructureNetwork.StructureSyncPayload payload : payloads) {
               Net.sendToPlayer(p, payload);
            }
         }
      }
   }

   public static record StructureSyncPayload(boolean first, boolean last, List<StructureInfo> structures) implements CustomPacketPayload {
      public static final Type<StructureNetwork.StructureSyncPayload> TYPE = new Type(TrulyEnoughItems.id("structure_sync"));
      public static final StreamCodec<FriendlyByteBuf, StructureNetwork.StructureSyncPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.BOOL,
         StructureNetwork.StructureSyncPayload::first,
         ByteBufCodecs.BOOL,
         StructureNetwork.StructureSyncPayload::last,
         StructureInfo.STREAM_CODEC.apply(ByteBufCodecs.list()),
         StructureNetwork.StructureSyncPayload::structures,
         StructureNetwork.StructureSyncPayload::new
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}
