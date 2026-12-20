package dev.lorp.tei.lootview.compatibility.common;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.api.Rect;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.configuration.LootViewConfig;
import dev.lorp.tei.lootview.manager.LootClientRegistry;
import dev.lorp.tei.lootview.manager.PluginManager;
import dev.lorp.tei.lootview.network.AbstractClient;
import dev.lorp.tei.lootview.network.RequestLootDataMessage;
import dev.lorp.tei.lootview.plugin.common.nodes.LootTableNode;
import dev.lorp.tei.lootview.plugin.common.trades.TradeNode;
import dev.lorp.tei.lootview.plugin.mods.PluginUtils;
import dev.lorp.tei.client.gui.DisplayRenderer;
import dev.lorp.tei.core.IndexManager;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.slf4j.Logger;
import oshi.util.tuples.Pair;
import oshi.util.tuples.Triplet;

public class GenericUtils {
   private static final Logger LOGGER = LogUtils.getLogger();
   private static final ResourceLocation TEXTURE_LOC = ResourceLocation.fromNamespaceAndPath("tei", "textures/gui/widgets.png");
   private static final int WIDGET_SIZE = 36;
   private static final int DOTS_WIDTH = Minecraft.getInstance().font.width("...");
   private static final long MAX_DECOMPRESSED_BYTES = 512L << 20;
   private static CompletableFuture<byte[]> teiRequestedFor;

   public static void forgetRequest() {
      teiRequestedFor = null;
   }
   private static long teiRequestedAt;
   private static int teiAttempts;
   private static volatile boolean teiMissed;

   public static void renderEntity(Entity entity, Rect bounds, int fullWidth, GuiGraphics guiGraphics, int mouseX, int mouseY) {
      Minecraft minecraft = Minecraft.getInstance();
      Window window = minecraft.getWindow();
      PoseStack poseStack = guiGraphics.pose();
      Matrix4f modelViewMatrix = new Matrix4f(poseStack.last().pose());
      Matrix4f projectionMatrix = new Matrix4f(RenderSystem.getProjectionMatrix());
      Matrix4f mvpMatrix = projectionMatrix.mul(modelViewMatrix);
      Vector4f topLeftWorld = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F);
      Vector4f topLeftClip = mvpMatrix.transform(topLeftWorld);
      Vector4f topLeftNDC = new Vector4f(topLeftClip.x / topLeftClip.w, topLeftClip.y / topLeftClip.w, 0.0F, 1.0F);
      int screenX = Math.round((topLeftNDC.x + 1.0F) / 2.0F * (float)window.getGuiScaledWidth());
      int screenY = Math.round((1.0F - topLeftNDC.y) / 2.0F * (float)window.getGuiScaledHeight());
      if (DisplayRenderer.poseScissor > 0) {
         screenX = 0;
         screenY = 0;
      }

      if (entity instanceof LivingEntity livingEntity) {
         guiGraphics.pose().pushPose();
         guiGraphics.blit(TEXTURE_LOC, bounds.x(), bounds.y(), bounds.width(), bounds.height(), 112.0F, 36.0F, 36, 36, 256, 256);
         guiGraphics.enableScissor(screenX + bounds.x() + 1, screenY + bounds.y() + 1, screenX + bounds.right() - 1, screenY + bounds.bottom() - 1);
         EntityDimensions dimensions = entity.getType().getDimensions();
         InventoryScreen.renderEntityInInventoryFollowsMouse(
            guiGraphics,
            -screenX + bounds.x(),
            -screenY + bounds.y(),
            screenX + bounds.right(),
            screenY + bounds.bottom(),
            (int)Math.min(20.0F / dimensions.height(), 20.0F / dimensions.width()),
            0.0625F,
            (float)mouseX,
            (float)mouseY,
            livingEntity
         );
         guiGraphics.disableScissor();
         guiGraphics.pose().popPose();
      }
   }

   @NotNull
   public static Component ellipsis(String text, String fallback, int maxWidth) {
      Font font = Minecraft.getInstance().font;
      text = Language.getInstance().getOrDefault(text, getFallbackText(fallback));
      if (font.width(text) <= maxWidth) {
         return Component.literal(text);
      } else {
         int index = 20;

         while (font.width(text.substring(0, index + 1) + DOTS_WIDTH) <= maxWidth) {
            index++;
         }

         return Component.literal(text.substring(0, index) + "...");
      }
   }

   @NotNull
   public static Pair<Map<ResourceLocation, GenericUtils.LootData>, Map<ResourceLocation, GenericUtils.TradeData>> decompressLootData(
      IClientUtils utils, byte[] fullCompressedData, RegistryAccess registryAccess
   ) {
      Map<ResourceLocation, GenericUtils.LootData> lootData = new HashMap<>();
      Map<ResourceLocation, GenericUtils.TradeData> tradeData = new HashMap<>();
      if (fullCompressedData.length == 0) {
         return new Pair(lootData, tradeData);
      } else {
         ByteArrayInputStream bis = new ByteArrayInputStream(fullCompressedData);
         ByteBuf decompressedBuf = Unpooled.buffer();

         try (GZIPInputStream gzip = new GZIPInputStream(bis)) {
            // Bounded: a broken or hostile server cannot make the client inflate without limit.
            byte[] chunk = new byte[65536];
            int read;

            while ((read = gzip.read(chunk)) != -1) {
               if ((long)decompressedBuf.writerIndex() + read > MAX_DECOMPRESSED_BYTES) {
                  throw new IOException("Decompressed loot data exceeds " + MAX_DECOMPRESSED_BYTES + " bytes");
               }

               decompressedBuf.writeBytes(chunk, 0, read);
            }
         } catch (IOException var18) {
            decompressedBuf.release();
            throw new RuntimeException(var18);
         }

         RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(decompressedBuf, registryAccess);

         try {
            utils.getTooltipCache().decode(utils, buf);
            readLootData(utils, buf, lootData);
            readTradeData(utils, buf, tradeData);
         } finally {
            buf.release();
         }

         return new Pair(lootData, tradeData);
      }
   }

   public static void processData(
      ClientLevel level,
      LootClientRegistry clientRegistry,
      LootViewConfig config,
      byte[] fullCompressedData,
      QuadConsumer<IDataNode, ResourceLocation, Block, List<ItemStack>> blockConsumer,
      QuadConsumer<IDataNode, ResourceLocation, EntityType<?>, List<ItemStack>> entityConsumer,
      TriConsumer<IDataNode, ResourceLocation, List<ItemStack>> gameplayConsumer,
      QuintConsumer<IDataNode, ResourceLocation, VillagerProfession, List<ItemStack>, List<ItemStack>> traderConsumer,
      QuadConsumer<IDataNode, ResourceLocation, List<ItemStack>, List<ItemStack>> wanderingTraderConsumer
   ) {
      Pair<Map<ResourceLocation, GenericUtils.LootData>, Map<ResourceLocation, GenericUtils.TradeData>> pair = decompressLootData(
         clientRegistry, fullCompressedData, level.registryAccess()
      );
      Map<ResourceLocation, GenericUtils.LootData> lootData = (Map<ResourceLocation, GenericUtils.LootData>)pair.getA();
      Map<ResourceLocation, GenericUtils.TradeData> tradeData = (Map<ResourceLocation, GenericUtils.TradeData>)pair.getB();

      for (Block block : BuiltInRegistries.BLOCK) {
         ResourceKey<LootTable> resourceKey = block.getLootTable();
         if (resourceKey != null) {
            ResourceLocation location = resourceKey.location();
            GenericUtils.LootData data = lootData.get(location);
            if (data != null) {
               blockConsumer.accept(data.node, location, block, data.items);
               lootData.remove(location);
            }
         }
      }

      for (EntityType<?> entityType : BuiltInRegistries.ENTITY_TYPE) {
         if (config.disabledEntities.stream().anyMatch(f -> f.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entityType)))) {
            lootData.remove(entityType.getDefaultLootTable().location());
         } else if (entityType != EntityType.PLAYER && (lootData.containsKey(entityType.getDefaultLootTable().location()) || clientRegistry.hasEntityVariants(entityType))) {
            // Only build entities the server sent loot for: building one runs its mod's constructor.
            for (Entity entity : clientRegistry.createEntities(entityType, level)) {
               if (entity instanceof Mob) {
                  Mob mob = (Mob)entity;
                  ResourceKey<LootTable> resourceKey = mob.getLootTable();
                  if (resourceKey != null) {
                     ResourceLocation location = resourceKey.location();
                     GenericUtils.LootData data = lootData.get(location);
                     if (data != null) {
                        entityConsumer.accept(data.node, location, entityType, data.items);
                     }

                     lootData.remove(location);
                  }
               }
            }
         }
      }

      for (Entry<ResourceLocation, GenericUtils.LootData> entry : lootData.entrySet()) {
         gameplayConsumer.accept(entry.getValue().node, entry.getKey(), entry.getValue().items());
      }

      lootData.clear();

      for (Entry<ResourceKey<VillagerProfession>, VillagerProfession> entry : BuiltInRegistries.VILLAGER_PROFESSION
         .entrySet()
         .stream()
         .sorted(Comparator.comparing(a -> ((ResourceKey)a.getKey()).location().getPath()))
         .toList()) {
         ResourceLocation location = entry.getKey().location();
         GenericUtils.TradeData tradeEntry = tradeData.get(location);
         if (tradeEntry != null) {
            List<ItemStack> inputs = tradeEntry.inputs.stream().<ItemStack>map(Item::getDefaultInstance).toList();
            List<ItemStack> outputs = tradeEntry.outputs.stream().<ItemStack>map(Item::getDefaultInstance).toList();
            traderConsumer.accept(tradeEntry.node, location, entry.getValue(), inputs, outputs);
            tradeData.remove(location);
         }
      }

      for (Entry<ResourceLocation, GenericUtils.TradeData> entryx : tradeData.entrySet()) {
         ResourceLocation location = entryx.getKey();
         GenericUtils.TradeData tradeEntry = tradeData.get(location);
         if (tradeEntry != null) {
            List<ItemStack> inputs = tradeEntry.inputs.stream().<ItemStack>map(Item::getDefaultInstance).toList();
            List<ItemStack> outputs = tradeEntry.outputs.stream().<ItemStack>map(Item::getDefaultInstance).toList();
            wanderingTraderConsumer.accept(tradeEntry.node, location, inputs, outputs);
         }
      }

      tradeData.clear();
   }

   private static void teiArrived() {
      if (teiMissed) {
         teiMissed = false;
         IndexManager.markDirty();
      }
   }

   public static synchronized void requestEarly() {
      CompletableFuture<byte[]> futureData = PluginManager.getInstance().clientRegistry.getCurrentDataFuture();
      if (!futureData.isDone() && futureData != teiRequestedFor) {
         LOGGER.info("Requesting loot data from the server on login");
         teiRequestedFor = futureData;
         teiRequestedAt = System.currentTimeMillis();
         teiAttempts = 1;
         AbstractClient.INSTANCE.sendLootDataToPlayer(new RequestLootDataMessage());
         futureData.whenComplete((data, error) -> {
            if (error == null) {
               teiArrived();
            }
         });
      }
   }

   public static synchronized <T> void register(T emiRegistry, BiConsumer<T, byte[]> registerData) {
      CompletableFuture<byte[]> futureData = PluginManager.getInstance().clientRegistry.getCurrentDataFuture();
      if (futureData.isDone()) {
         if (!futureData.isCancelled() && !futureData.isCompletedExceptionally()) {
            LOGGER.info("Data already received, processing instantly.");
            teiAttempts = 0;
            registerData.accept(emiRegistry, futureData.join());
            LOGGER.info("Data registration finished successfully.");
            return;
         }

         LOGGER.warn("Loot data reception failed; requesting it again");
         PluginManager.getInstance().clientRegistry.clearLootData();
         teiRequestedFor = null;
         futureData = PluginManager.getInstance().clientRegistry.getCurrentDataFuture();
      }

      long now = System.currentTimeMillis();
      // The 30 s timeout counts from the request or the last Start/chunk message, whichever is later.
      long lastActivity = Math.max(teiRequestedAt, PluginManager.getInstance().clientRegistry.getLastDataActivityAt());
      if (futureData == teiRequestedFor && now - lastActivity < 30000L) {
         teiMissed = true;
      } else {
         boolean retry = false;
         if (futureData == teiRequestedFor) {
            LOGGER.warn("Timeout while waiting for server data! The server didn't respond in time or packets were lost.");
            PluginManager.getInstance().clientRegistry.clearLootData();
            futureData = PluginManager.getInstance().clientRegistry.getCurrentDataFuture();
            retry = true;
         }

         teiAttempts = retry ? teiAttempts + 1 : 1;
         if (teiAttempts > 3) {
            LOGGER.error("CRITICAL: Could not fetch loot data from server after 3 attempts. Recipe viewer integration will be empty or incomplete.");
            teiRequestedFor = futureData;
            teiRequestedAt = Long.MAX_VALUE;
         } else {
            teiMissed = true;
            LOGGER.info("Data not ready. Requesting data from server (Attempt {}/3)", teiAttempts);
            teiRequestedFor = futureData;
            teiRequestedAt = now;
            CompletableFuture<byte[]> requested = futureData;
            AbstractClient.INSTANCE.sendLootDataToPlayer(new RequestLootDataMessage());
            requested.whenComplete((data, error) -> {
               if (error == null) {
                  teiArrived();
               }
            });
            CompletableFuture.delayedExecutor(31L, TimeUnit.SECONDS).execute(() -> {
               if (!requested.isDone() && requested == PluginManager.getInstance().clientRegistry.getCurrentDataFuture()) {
                  IndexManager.markDirty();
               }
            });
         }
      }
   }

   private static <T> void registerBlocking(T emiRegistry, BiConsumer<T, byte[]> registerData) {
      LOGGER.info("Starting data registration...");
      int maxRetries = 3;
      int currentTry = 0;

      while (currentTry < maxRetries) {
         currentTry++;
         CompletableFuture<byte[]> futureData = PluginManager.getInstance().clientRegistry.getCurrentDataFuture();
         if (!futureData.isDone()) {
            LOGGER.info("Data not ready. Requesting data from server (Attempt {}/{})", currentTry, maxRetries);
            AbstractClient.INSTANCE.sendLootDataToPlayer(new RequestLootDataMessage());
         } else {
            LOGGER.info("Data already received, processing instantly.");
         }

         try {
            byte[] fullCompressedData = futureData.get(30L, TimeUnit.SECONDS);
            registerData.accept(emiRegistry, fullCompressedData);
            LOGGER.info("Data registration finished successfully.");
            return;
         } catch (TimeoutException var8) {
            LOGGER.warn("Timeout while waiting for server data! The server didn't respond in time or packets were lost.", var8);
            PluginManager.getInstance().clientRegistry.clearLootData();
         } catch (CancellationException var9) {
            LOGGER.warn("Data reception was cancelled. Retrying with new data stream...", var9);

            try {
               Thread.sleep(500L);
            } catch (InterruptedException var7) {
            }
         } catch (InterruptedException var10) {
            Thread.currentThread().interrupt();
            LOGGER.error("Registration thread interrupted!", var10);
            return;
         } catch (ExecutionException var11) {
            LOGGER.error("Failed to finish registering data with error", var11);
            return;
         } catch (Throwable var12) {
            LOGGER.error("Failed to finish registering data with unexpected error", var12);
            return;
         }
      }

      LOGGER.error("CRITICAL: Could not fetch loot data from server after {} attempts. Recipe viewer integration will be empty or incomplete.", maxRetries);
   }

   public static Set<Block> getJobSites(@Nullable VillagerProfession profession) {
      if (profession != null) {
         List<ResourceKey<PoiType>> poi = (List)PluginUtils.getCapturedInstances(profession.acquirableJobSite(), ResourceKey.class);
         PoiType poiType;
         if (poi.size() == 1 && (poiType = (PoiType)BuiltInRegistries.POINT_OF_INTEREST_TYPE.get(poi.getFirst())) != null) {
            return poiType.matchingStates().stream().<Block>map(BlockStateBase::getBlock).collect(Collectors.toSet());
         }
      }

      return Set.of();
   }

   public static Set<Item> getRequestedItems(@Nullable VillagerProfession profession) {
      return (Set<Item>)(profession != null ? profession.requestedItems() : Set.of());
   }

   @NotNull
   public static Triplet<Component, Component, Rect> prepareGameplayTitle(ResourceLocation location, int maxWidth) {
      String key = "tei.lootview/loot_table/" + location.getPath();
      Component text = ellipsis(key, location.getPath(), maxWidth);
      Component fullText = Component.literal(location.toString());
      Rect rect = new Rect(0, 0, Minecraft.getInstance().font.width(text), 8);
      return new Triplet(text, fullText, rect);
   }

   @NotNull
   public static Triplet<Component, Component, Rect> prepareTraderTitle(String path, int maxWidth) {
      String key = path.equals("empty") ? "entity.minecraft.wandering_trader" : "entity.minecraft.villager." + path;
      String id = path.equals("empty") ? "wandering_trader" : path;
      Component text = ellipsis(key, id, maxWidth);
      Component fullText = Component.translatableWithFallback(key, id);
      Rect rect = new Rect(0, 0, Minecraft.getInstance().font.width(text), 8);
      return new Triplet(text, fullText, rect);
   }

   private static String getFallbackText(String fallback) {
      List<String> pathSegments = Pattern.compile("/").splitAsStream(fallback).filter(s -> !s.isEmpty()).collect(Collectors.toList());
      Collections.reverse(pathSegments);
      return pathSegments.stream()
         .flatMap(segment -> Arrays.stream(segment.split("_")))
         .filter(s -> !s.isEmpty())
         .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
         .collect(Collectors.joining(" "));
   }

   private static void readLootData(IClientUtils utils, RegistryFriendlyByteBuf readerBuf, Map<ResourceLocation, GenericUtils.LootData> lootData) {
      int lootDataCount = readerBuf.readInt();

      for (int i = 0; i < lootDataCount; i++) {
         ResourceLocation location = readerBuf.readResourceLocation();
         IDataNode dataNode = utils.getDataNodeFactory(LootTableNode.ID).apply(utils, readerBuf);
         List<ItemStack> items = (List<ItemStack>)ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(readerBuf);
         lootData.put(location, new GenericUtils.LootData(dataNode, items));
      }
   }

   private static void readTradeData(IClientUtils utils, RegistryFriendlyByteBuf buf, Map<ResourceLocation, GenericUtils.TradeData> tradeData) {
      int tradeDataCount = buf.readInt();

      for (int i = 0; i < tradeDataCount; i++) {
         ResourceLocation location = buf.readResourceLocation();
         IDataNode dataNode = utils.getDataNodeFactory(TradeNode.ID).apply(utils, buf);
         List<Item> inputs = ((ArrayList<ResourceLocation>)buf.readCollection(boundedList(buf), FriendlyByteBuf::readResourceLocation))
            .stream()
            .<Item>map(BuiltInRegistries.ITEM::get)
            .toList();
         List<Item> outputs = ((ArrayList<ResourceLocation>)buf.readCollection(boundedList(buf), FriendlyByteBuf::readResourceLocation))
            .stream()
            .<Item>map(BuiltInRegistries.ITEM::get)
            .toList();
         tradeData.put(location, new GenericUtils.TradeData(dataNode, inputs, outputs));
      }

      IDataNode dataNode = utils.getDataNodeFactory(TradeNode.ID).apply(utils, buf);
      List<Item> inputs = ((ArrayList<ResourceLocation>)buf.readCollection(boundedList(buf), FriendlyByteBuf::readResourceLocation))
         .stream()
         .<Item>map(BuiltInRegistries.ITEM::get)
         .toList();
      List<Item> outputs = ((ArrayList<ResourceLocation>)buf.readCollection(boundedList(buf), FriendlyByteBuf::readResourceLocation))
         .stream()
         .<Item>map(BuiltInRegistries.ITEM::get)
         .toList();
      tradeData.put(ResourceLocation.withDefaultNamespace("empty"), new GenericUtils.TradeData(dataNode, inputs, outputs));
   }

   // A collection cannot hold more entries than there are bytes left, so a bogus size fails instead of pre-allocating.
   private static <T> java.util.function.IntFunction<ArrayList<T>> boundedList(FriendlyByteBuf buf) {
      return size -> {
         if (size < 0 || size > buf.readableBytes()) {
            throw new io.netty.handler.codec.DecoderException("Collection size " + size + " exceeds the remaining " + buf.readableBytes() + " bytes");
         } else {
            return new ArrayList<>(size);
         }
      };
   }

   public static record LootData(IDataNode node, List<ItemStack> items) {
   }

   public static record TradeData(IDataNode node, List<Item> inputs, List<Item> outputs) {
   }
}
