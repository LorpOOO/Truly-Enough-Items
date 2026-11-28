package com.yanny.ali.manager;

import com.mojang.logging.LogUtils;
import com.yanny.aci.api.ICoreClientRegistry;
import com.yanny.aci.manager.CoreClientRegistry;
import com.yanny.ali.api.IClientRegistry;
import com.yanny.ali.api.IClientUtils;
import com.yanny.ali.api.ICommonUtils;
import com.yanny.ali.api.IDataNode;
import com.yanny.ali.api.IWidgetUtils;
import com.yanny.ali.compatibility.common.GenericUtils;
import com.yanny.ali.configuration.AliConfig;
import com.yanny.ali.plugin.client.widget.MissingWidget;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public class AliClientRegistry
   extends CoreClientRegistry<AliConfig, AliCommonRegistry, IDataNode, IWidgetUtils, IClientUtils>
   implements IClientRegistry,
   IClientUtils,
   ICommonUtils {
   private static final Logger LOGGER = LogUtils.getLogger();
   private final AtomicInteger receivedChunks = new AtomicInteger(0);
   private final AtomicInteger receivedChunksPerSecond = new AtomicInteger(0);
   private ScheduledExecutorService loggerScheduler;
   private final AtomicBoolean loggedIn = new AtomicBoolean(false);
   private volatile AliClientRegistry.DataReceiver currentDataReceiver = null;
   private final AtomicReference<CompletableFuture<byte[]>> activeDataPromise = new AtomicReference<>(new CompletableFuture<>());

   public AliClientRegistry(AliCommonRegistry utils) {
      super(utils);
   }

   public CompletableFuture<byte[]> getCurrentDataFuture() {
      return this.activeDataPromise.get();
   }

   public void addChunkData(int index, byte[] data) {
      AliClientRegistry.DataReceiver receiver = this.currentDataReceiver;
      if (receiver != null) {
         this.receivedChunks.incrementAndGet();
         this.receivedChunksPerSecond.incrementAndGet();
         receiver.messageReceived(index, data);
      }
   }

   public synchronized void startLootData(int totalMessages) {
      if (this.currentDataReceiver != null) {
         this.currentDataReceiver.cancelOperation();
      }

      // A second StartMessage (early request + server push, or a retry) would otherwise orphan the previous
      // non-daemon executor, which then logs every second forever.
      this.stopLogging(true);

      this.currentDataReceiver = new AliClientRegistry.DataReceiver(totalMessages);
      CompletableFuture<byte[]> currentPromise = this.activeDataPromise.get();
      if (currentPromise.isDone()) {
         currentPromise = new CompletableFuture<>();
         this.activeDataPromise.set(currentPromise);
      }

      CompletableFuture<byte[]> promiseToComplete = currentPromise;
      this.currentDataReceiver.getFuture().whenComplete((data, throwable) -> {
         if (throwable != null) {
            promiseToComplete.completeExceptionally(throwable);
         } else {
            promiseToComplete.complete(data);
         }
      });
      this.startLogging();
      LOGGER.info("Started receiving loot data");
   }

   public synchronized void clearLootData() {
      if (this.currentDataReceiver != null) {
         this.currentDataReceiver.cancelOperation();
         this.currentDataReceiver = null;
         this.stopLogging(true);
      }

      this.activeDataPromise.set(new CompletableFuture<>());
      LOGGER.info("Cleared Loot data");
   }

   public synchronized void reloadLootData() {
      if (this.loggedIn.get()) {
         LOGGER.info("Reloading loot data");
         this.clearLootData();
      }
   }

   public synchronized void loggingIn(boolean modAvailableOnServer) {
      LOGGER.info("Player login received");
      this.loggedIn.set(true);
      if (modAvailableOnServer) {
         try {
            GenericUtils.requestEarly();
         } catch (Throwable var3) {
            LOGGER.warn("Could not request loot data on login: {}", var3.toString());
         }
      }

      if (!modAvailableOnServer) {
         LOGGER.info("ALI is not present on the server. Completing sync with empty data.");
         CompletableFuture<byte[]> currentPromise = this.activeDataPromise.get();
         if (!currentPromise.isDone()) {
            currentPromise.complete(new byte[0]);
         }
      }
   }

   public synchronized void loggingOut() {
      LOGGER.info("Player logout received");
      CompletableFuture<byte[]> oldPromise = this.activeDataPromise.get();
      if (oldPromise != null && !oldPromise.isDone()) {
         oldPromise.cancel(true);
      }

      this.clearLootData();
      this.loggedIn.set(false);
      this.stopLogging(true);
      // The decoded tooltip node graph and the pending TEI request belong to the server being left.
      this.getTooltipCache().clear();
      GenericUtils.forgetRequest();
      com.yanny.ali.emi.compatibility.EmiCompatibility.clearCache();
   }

   public synchronized void doneLootData() {
      AliClientRegistry.DataReceiver receiver = this.currentDataReceiver;
      if (receiver != null) {
         receiver.forceDone();
         this.stopLogging(false);
         LOGGER.info("Finished receiving loot data");
      }
   }

   @NotNull
   @Override
   public List<Entity> createEntities(EntityType<?> type, Level level) {
      return this.commonUtils.createEntities(type, level);
   }

   @NotNull
   @Override
   public ICoreClientRegistry.IWidgetFactory<IDataNode, IWidgetUtils> getMissingWidgetFactory() {
      return MissingWidget::new;
   }

   private void startLogging() {
      Runnable logTask = () -> {
         long count = (long)this.receivedChunksPerSecond.getAndSet(0);
         LOGGER.info("Received {} chunk(s) per second", count);
      };
      this.receivedChunks.set(0);
      this.receivedChunksPerSecond.set(0);
      this.loggerScheduler = Executors.newSingleThreadScheduledExecutor();
      this.loggerScheduler.scheduleAtFixedRate(logTask, 1L, 1L, TimeUnit.SECONDS);
   }

   private void stopLogging(boolean forcedStop) {
      if (this.loggerScheduler != null) {
         long count = (long)this.receivedChunksPerSecond.getAndSet(0);
         if (!forcedStop) {
            LOGGER.info("Received last {} chunk(s). Done receiving data.", count);
         }

         this.loggerScheduler.shutdownNow();

         try {
            if (!this.loggerScheduler.awaitTermination(5L, TimeUnit.SECONDS)) {
               LOGGER.warn("Logging scheduler didn't stop in time!");
            }
         } catch (InterruptedException var5) {
            Thread.currentThread().interrupt();
         }

         this.loggerScheduler = null;
      }
   }

   private static class DataReceiver {
      private final CompletableFuture<byte[]> dataFuture = new CompletableFuture<>();
      private final Map<Integer, byte[]> chunkMap = new ConcurrentHashMap<>();
      private final int totalChunks;
      private final AtomicInteger receivedChunksCount = new AtomicInteger(0);

      public DataReceiver(int expectedMessageCount) {
         this.totalChunks = expectedMessageCount;
      }

      public void messageReceived(int index, byte[] data) {
         if (!this.dataFuture.isDone()) {
            this.chunkMap.put(index, data);
            if (this.receivedChunksCount.incrementAndGet() == this.totalChunks) {
               this.completeFuture();
            }
         }
      }

      public void forceDone() {
         if (!this.dataFuture.isDone()) {
            String errorMsg = String.format(
               "Incomplete loot data! Expected %d chunks, but received only %d. Data is unusable.", this.totalChunks, this.receivedChunksCount.get()
            );
            AliClientRegistry.LOGGER.error(errorMsg);
            this.dataFuture.completeExceptionally(new IllegalStateException(errorMsg));
         }
      }

      private void completeFuture() {
         if (!this.dataFuture.isDone()) {
            int totalCompressedSize = this.chunkMap.values().stream().mapToInt(a -> a.length).sum();
            byte[] fullCompressedData = new byte[totalCompressedSize];
            int offset = 0;

            for (int i = 0; i < this.totalChunks; i++) {
               byte[] chunk = this.chunkMap.get(i);
               System.arraycopy(chunk, 0, fullCompressedData, offset, chunk.length);
               offset += chunk.length;
            }

            this.chunkMap.clear();
            this.dataFuture.complete(fullCompressedData);
         }
      }

      public void cancelOperation() {
         if (!this.dataFuture.isDone()) {
            this.dataFuture.cancel(true);
         }

         this.chunkMap.clear();
      }

      public CompletableFuture<byte[]> getFuture() {
         return this.dataFuture;
      }
   }
}
