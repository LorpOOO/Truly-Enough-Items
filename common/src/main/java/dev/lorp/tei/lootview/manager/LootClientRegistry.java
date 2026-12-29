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
   private volatile long receivingStarted;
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

   public long getLastDataActivityAt() {
      return this.lastDataActivityAt;
   }

   public synchronized void addChunkData(int index, byte[] data) {
      LootClientRegistry.DataReceiver receiver = this.currentDataReceiver;
      if (receiver != null) {
         this.lastDataActivityAt = System.currentTimeMillis();
         this.receivedChunks.incrementAndGet();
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
               this.readLocally();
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
            LOGGER.info("TEI is not present on the server. Reading loot data from the installed mods.");
            this.readLocally();
         }
      }

      if (modAvailableOnServer) {
         try {
            GenericUtils.requestEarly();
         } catch (Throwable var3) {
            LOGGER.warn("Could not request loot data on login: {}", var3.toString());
         }
      }
   }

   private void readLocally() {
      CompletableFuture<byte[]> pending = this.activeDataPromise.get();
      long since = System.nanoTime();
      dev.lorp.tei.core.IndexManager.waitForData = () -> !pending.isDone()
         && pending == this.activeDataPromise.get()
         && System.nanoTime() - since < 10_000_000_000L;
      dev.lorp.tei.client.LocalServerData.request();
   }

   public void completeLocally(byte[] data) {
      this.activeDataPromise.get().complete(data);
   }

   public synchronized void loggingOut() {
      LOGGER.info("Player logout received");
      dev.lorp.tei.client.LocalServerData.stop();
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
      this.receivedChunks.set(0);
      this.receivingStarted = System.nanoTime();
   }

   private void stopLogging(boolean forcedStop) {
      if (this.receivingStarted != 0L) {
         if (!forcedStop) {
            LOGGER.info("Received {} chunk(s) in {} ms", this.receivedChunks.get(), (System.nanoTime() - this.receivingStarted) / 1000000L);
         }

         this.receivingStarted = 0L;
      }
   }

   private static class DataReceiver {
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
