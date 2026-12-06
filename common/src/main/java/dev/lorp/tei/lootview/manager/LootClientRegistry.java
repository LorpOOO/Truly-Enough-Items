package dev.lorp.tei.lootview.manager;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.api.ICoreClientRegistry;
import dev.lorp.tei.lootview.core.manager.CoreClientRegistry;
import dev.lorp.tei.lootview.api.IClientRegistry;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.ICommonUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.compatibility.common.GenericUtils;
import dev.lorp.tei.lootview.configuration.LootViewConfig;
import dev.lorp.tei.lootview.plugin.client.widget.MissingWidget;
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

public class LootClientRegistry
   extends CoreClientRegistry<LootViewConfig, LootCommonRegistry, IDataNode, IWidgetUtils, IClientUtils>
   implements IClientRegistry,
   IClientUtils,
   ICommonUtils {
   private static final Logger LOGGER = LogUtils.getLogger();
   private final AtomicInteger receivedChunks = new AtomicInteger(0);
   private final AtomicInteger receivedChunksPerSecond = new AtomicInteger(0);
   private ScheduledExecutorService loggerScheduler;
   private final AtomicBoolean loggedIn = new AtomicBoolean(false);
   private volatile LootClientRegistry.DataReceiver currentDataReceiver = null;
   private final AtomicReference<CompletableFuture<byte[]>> activeDataPromise = new AtomicReference<>(new CompletableFuture<>());

   public LootClientRegistry(LootCommonRegistry utils) {
      super(utils);
   }

   public CompletableFuture<byte[]> getCurrentDataFuture() {
      return this.activeDataPromise.get();
   }

   public void addChunkData(int index, byte[] data) {
      LootClientRegistry.DataReceiver receiver = this.currentDataReceiver;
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

      this.currentDataReceiver = new LootClientRegistry.DataReceiver(totalMessages);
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
         if (this.serverHasLootView) {
            // The server pushes the new tables right after its reload: TEI's rebuild waits for them (a few seconds
            // at most) instead of showing an index without loot categories and then building it a second time.
            CompletableFuture<byte[]> pending = this.activeDataPromise.get();
            long since = System.nanoTime();
            dev.lorp.tei.core.IndexManager.waitForData = () -> !pending.isDone()
               && pending == this.activeDataPromise.get()
               && System.nanoTime() - since < 5_000_000_000L;
            // The server only sends the tables when asked; ask now (it answers once its reload is done) rather than
            // when TEI's rebuild finds them missing.
            try {
               dev.lorp.tei.lootview.compatibility.common.GenericUtils.requestEarly();
            } catch (Throwable t) {
               LOGGER.warn("Could not request loot data after reload: {}", t.toString());
            }
         } else {
            // A server without TEI never sends loot tables. Settle on empty data at once, as on login: waiting for
            // them made TEI time out three times, 30 s apart, and rebuild the whole index after each.
            this.activeDataPromise.get().complete(new byte[0]);
         }
      }
   }

   private volatile boolean serverHasLootView;

   public synchronized void loggingIn(boolean modAvailableOnServer) {
      LOGGER.info("Player login received");
      this.loggedIn.set(true);
      this.serverHasLootView = modAvailableOnServer;
      if (modAvailableOnServer) {
         try {
            GenericUtils.requestEarly();
         } catch (Throwable var3) {
            LOGGER.warn("Could not request loot data on login: {}", var3.toString());
         }
      }

      if (!modAvailableOnServer) {
         LOGGER.info("TEI is not present on the server. Completing sync with empty data.");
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
      dev.lorp.tei.lootview.emi.compatibility.EmiCompatibility.clearCache();
   }

   public synchronized void doneLootData() {
      LootClientRegistry.DataReceiver receiver = this.currentDataReceiver;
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
            LootClientRegistry.LOGGER.error(errorMsg);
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
