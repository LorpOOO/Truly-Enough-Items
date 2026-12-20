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
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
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
   private volatile long lastDataActivityAt;

   public LootClientRegistry(LootCommonRegistry utils) {
      super(utils);
   }

   public CompletableFuture<byte[]> getCurrentDataFuture() {
      return this.activeDataPromise.get();
   }

   /** Time (ms) of the last Start or chunk message, so a request times out after silence, not while data is still arriving. */
   public long getLastDataActivityAt() {
      return this.lastDataActivityAt;
   }

   public synchronized void addChunkData(int index, byte[] data) {
      LootClientRegistry.DataReceiver receiver = this.currentDataReceiver;
      if (receiver != null) {
         this.lastDataActivityAt = System.currentTimeMillis();
         this.receivedChunks.incrementAndGet();
         this.receivedChunksPerSecond.incrementAndGet();
         receiver.messageReceived(index, data);
      }
   }

   public synchronized void startLootData(int totalMessages) {
      this.lastDataActivityAt = System.currentTimeMillis();
      if (this.currentDataReceiver != null) {
         this.currentDataReceiver.cancelOperation();
      }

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

   // GenericUtils.requestEarly takes the GenericUtils class lock, and GenericUtils.register holds that lock while it calls
   // clearLootData (this lock). So the request is sent after leaving this lock, never while holding it (lock-order inversion).
   public void reloadLootData() {
      boolean request = false;
      synchronized (this) {
         if (this.loggedIn.get()) {
            LOGGER.info("Reloading loot data");
            this.clearLootData();
            if (this.serverHasLootView) {
               CompletableFuture<byte[]> pending = this.activeDataPromise.get();
               long since = System.nanoTime();
               dev.lorp.tei.core.IndexManager.waitForData = () -> !pending.isDone()
                  && pending == this.activeDataPromise.get()
                  && System.nanoTime() - since < 5_000_000_000L;
               request = true;
            } else {
               this.activeDataPromise.get().complete(new byte[0]);
            }
         }
      }

      if (request) {
         try {
            GenericUtils.requestEarly();
         } catch (Throwable t) {
            LOGGER.warn("Could not request loot data after reload: {}", t.toString());
         }
      }
   }

   private volatile boolean serverHasLootView;

   public void loggingIn(boolean modAvailableOnServer) {
      synchronized (this) {
         LOGGER.info("Player login received");
         this.loggedIn.set(true);
         this.serverHasLootView = modAvailableOnServer;
         if (!modAvailableOnServer) {
            LOGGER.info("TEI is not present on the server. Completing sync with empty data.");
            CompletableFuture<byte[]> currentPromise = this.activeDataPromise.get();
            if (!currentPromise.isDone()) {
               currentPromise.complete(new byte[0]);
            }
         }
      }

      // Outside the instance lock; see reloadLootData.
      if (modAvailableOnServer) {
         try {
            GenericUtils.requestEarly();
         } catch (Throwable var3) {
            LOGGER.warn("Could not request loot data on login: {}", var3.toString());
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
      this.getTooltipCache().clear();
      GenericUtils.forgetRequest();
      dev.lorp.tei.lootview.display.LootRecipePlugin.clearCache();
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

   @Override
   public boolean hasEntityVariants(EntityType<?> type) {
      return this.commonUtils.hasEntityVariants(type);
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

   // All access is under the LootClientRegistry lock. Chunks are stored by index and counted by distinct index, so a
   // duplicate or out-of-range index can neither complete the data early nor leave a gap.
   private static class DataReceiver {
      // The server sends 32 KiB chunks; these caps only stop a broken or hostile server from exhausting memory.
      private static final int MAX_CHUNKS = 4096;
      private static final int MAX_CHUNK_BYTES = 1 << 20;
      private static final long MAX_TOTAL_BYTES = 128L << 20;
      private final CompletableFuture<byte[]> dataFuture = new CompletableFuture<>();
      private final byte[][] chunks;
      private final BitSet receivedIndices = new BitSet();
      private final int totalChunks;
      private long totalBytes;

      public DataReceiver(int expectedMessageCount) {
         this.totalChunks = expectedMessageCount;
         if (expectedMessageCount < 0 || expectedMessageCount > MAX_CHUNKS) {
            this.chunks = new byte[0][];
            this.fail(String.format("Invalid loot data chunk count %d (allowed 0-%d)", expectedMessageCount, MAX_CHUNKS));
         } else {
            this.chunks = new byte[expectedMessageCount][];
         }
      }

      public void messageReceived(int index, byte[] data) {
         if (!this.dataFuture.isDone()) {
            if (index < 0 || index >= this.totalChunks) {
               this.fail(String.format("Loot data chunk index %d out of range (expected %d chunks)", index, this.totalChunks));
            } else if (data == null || data.length > MAX_CHUNK_BYTES) {
               this.fail(String.format("Loot data chunk %d has invalid size", index));
            } else if (!this.receivedIndices.get(index)) {
               this.totalBytes += data.length;
               if (this.totalBytes > MAX_TOTAL_BYTES) {
                  this.fail(String.format("Loot data exceeds %d bytes", MAX_TOTAL_BYTES));
               } else {
                  this.chunks[index] = data;
                  this.receivedIndices.set(index);
                  if (this.receivedIndices.cardinality() == this.totalChunks) {
                     this.completeFuture();
                  }
               }
            }
         }
      }

      private void fail(String errorMsg) {
         LootClientRegistry.LOGGER.error(errorMsg);
         Arrays.fill(this.chunks, null);
         this.dataFuture.completeExceptionally(new IllegalStateException(errorMsg));
      }

      public void forceDone() {
         if (!this.dataFuture.isDone()) {
            String errorMsg = String.format(
               "Incomplete loot data! Expected %d chunks, but received only %d. Data is unusable.", this.totalChunks, this.receivedIndices.cardinality()
            );
            LootClientRegistry.LOGGER.error(errorMsg);
            this.dataFuture.completeExceptionally(new IllegalStateException(errorMsg));
         }
      }

      private void completeFuture() {
         if (!this.dataFuture.isDone()) {
            byte[] fullCompressedData = new byte[(int)this.totalBytes];
            int offset = 0;

            for (int i = 0; i < this.totalChunks; i++) {
               byte[] chunk = this.chunks[i];
               System.arraycopy(chunk, 0, fullCompressedData, offset, chunk.length);
               offset += chunk.length;
            }

            Arrays.fill(this.chunks, null);
            this.dataFuture.complete(fullCompressedData);
         }
      }

      public void cancelOperation() {
         if (!this.dataFuture.isDone()) {
            this.dataFuture.cancel(true);
         }

         Arrays.fill(this.chunks, null);
      }

      public CompletableFuture<byte[]> getFuture() {
         return this.dataFuture;
      }
   }
}
