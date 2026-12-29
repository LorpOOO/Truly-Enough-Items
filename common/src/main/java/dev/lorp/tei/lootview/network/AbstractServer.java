package dev.lorp.tei.lootview.network;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.tooltip.TooltipContext;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IItemNode;
import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IOperation;
import dev.lorp.tei.lootview.api.ListNode;
import dev.lorp.tei.lootview.configuration.LootViewConfig;
import dev.lorp.tei.lootview.manager.LootServerRegistry;
import dev.lorp.tei.lootview.manager.FakeLootDataManager;
import dev.lorp.tei.lootview.manager.PluginManager;
import dev.lorp.tei.lootview.plugin.common.nodes.LootTableNode;
import dev.lorp.tei.lootview.plugin.common.nodes.MissingNode;
import dev.lorp.tei.lootview.plugin.common.trades.TradeNode;
import dev.lorp.tei.lootview.plugin.server.ItemCollectorUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ReloadableServerRegistries.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import oshi.util.tuples.Pair;

public abstract class AbstractServer {
   private static final int MAX_CHUNK_SIZE = 32768;
   private static final DecimalFormat DOUBLE_FORMAT = new DecimalFormat("#0.00");
   private static final Logger LOGGER = LogUtils.getLogger();
   private volatile List<LootDataChunkMessage> chunks = List.of();
   private final FakeLootDataManager fakeLootDataManager = new FakeLootDataManager();

   public void clearChunks() {
      this.lastSync.clear();
      this.waitingForLoot.clear();
      this.deferredSync.clear();
      this.chunks = List.of();
   }

   public FakeLootDataManager getFakeLootDataManager() {
      return this.fakeLootDataManager;
   }

   private record Source(
      LootServerRegistry registry,
      Map<ResourceLocation, LootTable> lootTables,
      Map<ResourceLocation, LootTable> fakeLootTables,
      Map<EntityType<?>, List<Entity>> entities,
      IDataNode wanderingTrader,
      Pair<List<Item>, List<Item>> wanderingTraderItems,
      Map<ResourceLocation, IDataNode> trades,
      Map<ResourceLocation, Pair<List<Item>, List<Item>>> tradeItems
   ) {
   }

   private static final Executor READER = task -> {
      Thread thread = new Thread(task, "TEI-Loot");
      thread.setDaemon(true);
      thread.start();
   };
   private volatile CompletableFuture<Void> reading = CompletableFuture.completedFuture(null);
   private final Set<java.util.UUID> waitingForLoot = java.util.concurrent.ConcurrentHashMap.newKeySet();

   public final void readLootTables(Holder manager) {
      this.finishReading();
      LOGGER.info("Started reading loot info");
      long startTime = System.currentTimeMillis();
      LootServerRegistry serverRegistry = PluginManager.getInstance().serverRegistry;

      try {
         AbstractServer.Source source = this.collectSource(manager, serverRegistry);
         LOGGER.info("Collecting loot info on the server thread took {}ms", System.currentTimeMillis() - startTime);
         this.reading = CompletableFuture.runAsync(() -> this.process(source), READER);
      } catch (Throwable t) {
         LOGGER.error("Reading loot info failed; clients keep the previous loot data", t);
         cleanUp(serverRegistry);
      }
   }

   public final CompletableFuture<byte[]> data() {
      return this.reading.thenApply(done -> {
         ByteArrayOutputStream out = new ByteArrayOutputStream();
         this.chunks.forEach(c -> out.writeBytes(c.data()));
         return out.toByteArray();
      });
   }

   public final void finishReading() {
      this.reading.join();
   }

   private void process(AbstractServer.Source source) {
      try {
         this.doReadLootTables(source);
      } catch (Throwable t) {
         LOGGER.error("Reading loot info failed; clients keep the previous loot data", t);
      } finally {
         cleanUp(source.registry());
      }
   }

   private static void cleanUp(LootServerRegistry serverRegistry) {
      try {
         serverRegistry.clearLootTables();
         serverRegistry.getTooltipCache().clear();
      } catch (Throwable t) {
         LOGGER.warn("Could not clean up after reading loot info", t);
      }
   }

   private AbstractServer.Source collectSource(Holder manager, LootServerRegistry serverRegistry) {
      LootViewConfig config = PluginManager.getInstance().commonRegistry.getConfiguration();
      PluginManager.getInstance().commonRegistry.getDictionary();
      Map<ResourceLocation, LootTable> fakeLootTables = new HashMap<>(this.fakeLootDataManager.getLootTables());
      this.fakeLootDataManager.clearLootTables();
      Map<ResourceLocation, LootTable> lootTables = collectLootTables(manager);
      Level level = serverRegistry.getLevel();
      Map<ResourceLocation, Pair<List<Item>, List<Item>>> tradeItems = new HashMap<>();
      return new AbstractServer.Source(
         serverRegistry,
         lootTables,
         fakeLootTables,
         createEntities(serverRegistry, config, level, lootTables, fakeLootTables),
         processWanderingTrader(level, serverRegistry),
         ItemCollectorUtils.collectTradeItems(serverRegistry, VillagerTrades.WANDERING_TRADER_TRADES),
         processTrades(level, serverRegistry, config, tradeItems),
         tradeItems
      );
   }

   protected List<Entity> entitiesOf(LootServerRegistry serverRegistry, EntityType<?> type, Level level) {
      return serverRegistry.createEntities(type, level);
   }

   private Map<EntityType<?>, List<Entity>> createEntities(
      LootServerRegistry serverRegistry,
      LootViewConfig config,
      Level level,
      Map<ResourceLocation, LootTable> lootTables,
      Map<ResourceLocation, LootTable> fakeLootTables
   ) {
      Map<EntityType<?>, List<Entity>> entities = new java.util.IdentityHashMap<>();
      Set<ResourceLocation> knownTables = new HashSet<>(lootTables.keySet());
      knownTables.addAll(fakeLootTables.keySet());
      boolean entityModifiers = serverRegistry.getLootModifiers().stream().anyMatch(m -> m.getType() == ILootModifier.IType.ENTITY);

      for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
         if (type != EntityType.PLAYER && !isDisabled(config, type) && mayHaveLoot(serverRegistry, type, knownTables, entityModifiers)) {
            entities.put(type, this.entitiesOf(serverRegistry, type, level));
         }
      }

      return entities;
   }

   private static boolean isDisabled(LootViewConfig config, EntityType<?> type) {
      return config.disabledEntities.stream().anyMatch(f -> f.equals(BuiltInRegistries.ENTITY_TYPE.getKey(type)));
   }

   private void doReadLootTables(AbstractServer.Source source) {
      long startTime = System.currentTimeMillis();
      LootViewConfig config = PluginManager.getInstance().commonRegistry.getConfiguration();
      LootServerRegistry serverRegistry = source.registry();
      Map<ResourceLocation, LootTable> lootTables = source.lootTables();
      Map<ResourceLocation, IDataNode> lootNodes = new HashMap<>();
      Map<ResourceLocation, LootTable> unprocessedLootTables = new HashMap<>(lootTables);
      Map<ResourceLocation, LootTable> fakeLootTables = source.fakeLootTables();
      List<ILootModifier<?>> lootModifiers = serverRegistry.getLootModifiers();
      Map<ILootModifier.IType<?>, List<ILootModifier<?>>> groupedTypes = lootModifiers.stream().collect(Collectors.groupingBy(ILootModifier::getType));
      List<ILootModifier<?>> blockLootModifiers = groupedTypes.getOrDefault(ILootModifier.IType.BLOCK, Collections.emptyList());
      List<ILootModifier<?>> entityLootModifiers = groupedTypes.getOrDefault(ILootModifier.IType.ENTITY, Collections.emptyList());
      List<ILootModifier<?>> lootTableLootModifiers = groupedTypes.getOrDefault(ILootModifier.IType.LOOT_TABLE, Collections.emptyList());
      lootTables.forEach(serverRegistry::addLootTable);
      Map<ResourceLocation, List<Item>> lootTableItems = collectLootTableItems(lootTables, fakeLootTables);
      lootNodes.putAll(processBlocks(serverRegistry, config, unprocessedLootTables, fakeLootTables, blockLootModifiers, lootTableLootModifiers, lootTableItems));
      lootNodes.putAll(
         processEntities(
            serverRegistry,
            config,
            source.entities(),
            unprocessedLootTables,
            fakeLootTables,
            entityLootModifiers,
            lootTableLootModifiers,
            lootTableItems
         )
      );
      Map<ResourceLocation, IDataNode> otherNodes = processLootTables(
         serverRegistry, config, unprocessedLootTables, fakeLootTables, lootTableLootModifiers, lootTableItems
      );
      otherNodes.keySet().removeIf(id -> serverRegistry.isHelperTable(id, config.gameplayCategories.stream().anyMatch(c -> c.validate(id))));
      Map<ResourceLocation, String> lootTypes = new HashMap<>();
      otherNodes.keySet().forEach(id -> lootTypes.put(id, LootType.of(lootTables.get(id))));
      lootNodes.putAll(otherNodes);
      Map<ResourceLocation, List<ItemStack>> lootTableItemStacks = lootNodes.entrySet()
         .stream()
         .collect(Collectors.toMap(Entry::getKey, e -> collectItems(e.getValue())));
      lootNodes = removeEmptyLootTable(serverRegistry, lootNodes, lootTableItemStacks);
      Map<ResourceLocation, IDataNode> tradeNodes = source.trades();
      LOGGER.info(
         "Processing {} loot tables, {} fake loot tables and {} trades took {}ms",
         new Object[]{lootNodes.size(), fakeLootTables.size(), tradeNodes.size() + 1, System.currentTimeMillis() - startTime}
      );
      ByteBuf rawBuf = Unpooled.buffer();
      RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(rawBuf, serverRegistry.getLevel().registryAccess());
      serverRegistry.getTooltipCache().encode(serverRegistry, buf);
      this.writeLootData(buf, lootTableItemStacks, lootNodes);
      this.writeTradeData(buf, tradeNodes, source.tradeItems(), source.wanderingTrader(), source.wanderingTraderItems());
      LootType.CODEC.encode(buf, lootTypes);
      this.chunks = List.copyOf(compressData(rawBuf));
      serverRegistry.printRuntimeInfo();
   }

   private final java.util.Map<java.util.UUID, Long> lastSync = new java.util.concurrent.ConcurrentHashMap<>();
   private final java.util.Set<java.util.UUID> deferredSync = java.util.concurrent.ConcurrentHashMap.newKeySet();
   private static final long SYNC_COOLDOWN_MS = 2000L;

   public final void syncLootTables(Player player) {
      if (player instanceof ServerPlayer serverPlayer) {
         long now = System.currentTimeMillis();
         java.util.UUID uuid = serverPlayer.getUUID();
         CompletableFuture<Void> pending = this.reading;
         if (!pending.isDone()) {
            if (this.waitingForLoot.add(uuid)) {
               net.minecraft.server.MinecraftServer server = serverPlayer.server;
               pending.whenComplete((done, failed) -> server.execute(() -> {
                  ServerPlayer current = this.waitingForLoot.remove(uuid) ? server.getPlayerList().getPlayer(uuid) : null;
                  if (current != null) {
                     this.syncLootTables(current);
                  }
               }));
            }

            return;
         }

         this.lastSync.values().removeIf(t -> now - t >= SYNC_COOLDOWN_MS);
         Long last = this.lastSync.get(uuid);
         if (last != null) {
            if (this.deferredSync.add(uuid)) {
               net.minecraft.server.MinecraftServer server = serverPlayer.server;
               long delay = Math.max(1L, SYNC_COOLDOWN_MS - (now - last));
               java.util.concurrent.CompletableFuture.delayedExecutor(delay, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> server.execute(() -> {
                  if (server.isSameThread() && this.deferredSync.remove(uuid)) {
                     ServerPlayer current = server.getPlayerList().getPlayer(uuid);
                     if (current != null) {
                        this.syncLootTables(current);
                     }
                  }
               }));
            }

            return;
         }

         this.lastSync.put(uuid, now);
         List<LootDataChunkMessage> currentChunks = this.chunks;
         LOGGER.info("Started syncing loot info to {}", player.getScoreboardName());
         this.sendStartMessage(serverPlayer, new StartMessage(currentChunks.size()));

         for (LootDataChunkMessage message : currentChunks) {
            try {
               this.sendLootDataChunkMessage(serverPlayer, message);
            } catch (Throwable var6) {
               LOGGER.warn("Failed to send loot data chunk {} to {}; aborting this sync: {}", new Object[]{message.index(), player.getScoreboardName(), var6.getMessage(), var6});
               break;
            }
         }

         this.sendDoneMessage(serverPlayer, new DoneMessage());
         LOGGER.info("Finished syncing loot info to {}", player.getScoreboardName());
      }
   }

   protected abstract void sendStartMessage(ServerPlayer var1, StartMessage var2);

   protected abstract void sendLootDataChunkMessage(ServerPlayer var1, LootDataChunkMessage var2);

   protected abstract void sendDoneMessage(ServerPlayer var1, DoneMessage var2);

   @NotNull
   private static List<Item> getItems(Entry<ResourceLocation, LootTable> lootTableMap) {
      return ItemCollectorUtils.collectLootTable(PluginManager.getInstance().serverRegistry, lootTableMap.getValue());
   }

   @NotNull
   private static List<Item> getItemsSafe(Entry<ResourceLocation, LootTable> lootTableMap) {
      try {
         return getItems(lootTableMap);
      } catch (Throwable t) {
         LOGGER.warn("Failed to collect items of loot table {} with error {}", new Object[]{lootTableMap.getKey(), t.getMessage(), t});
         return new ArrayList<>();
      }
   }

   @NotNull
   private static Map<ResourceLocation, IDataNode> removeEmptyLootTable(
      LootServerRegistry serverRegistry, Map<ResourceLocation, IDataNode> lootNodes, Map<ResourceLocation, List<ItemStack>> items
   ) {
      Map<ResourceLocation, IDataNode> result = new HashMap<>();
      int emptyLootTables = 0;
      int injectedLootTables = 0;

      for (Entry<ResourceLocation, IDataNode> entry : lootNodes.entrySet()) {
         IDataNode node = entry.getValue();
         if (node instanceof ListNode listNode) {
            listNode.optimizeList();
         }

         if (!items.getOrDefault(entry.getKey(), Collections.emptyList()).isEmpty()) {
            if (!serverRegistry.isSubTable(entry.getKey())) {
               result.put(entry.getKey(), node);
            } else {
               injectedLootTables++;
            }
         } else {
            emptyLootTables++;
         }
      }

      LOGGER.info("Skipped {} empty or hidden loot tables and {} injected loot tables", emptyLootTables, injectedLootTables);
      return result;
   }

   @NotNull
   private static Map<ResourceLocation, LootTable> collectLootTables(Holder manager) {
      Map<ResourceLocation, LootTable> lootTables = new HashMap<>();
      manager.get()
         .lookup(Registries.LOOT_TABLE)
         .ifPresent(lookup -> lookup.listElements().forEach(reference -> lootTables.put(reference.key().location(), (LootTable)reference.value())));
      return lootTables;
   }

   @NotNull
   private static Map<ResourceLocation, IDataNode> processBlocks(
      LootServerRegistry serverRegistry,
      LootViewConfig config,
      Map<ResourceLocation, LootTable> lootTables,
      Map<ResourceLocation, LootTable> fakeLootTables,
      List<ILootModifier<?>> blockLootModifiers,
      List<ILootModifier<?>> lootTableLootModifiers,
      Map<ResourceLocation, List<Item>> lootTableItems
   ) {
      Map<ResourceLocation, IDataNode> lootNodes = new HashMap<>();

      for (Block block : BuiltInRegistries.BLOCK) {
         ResourceKey<LootTable> resourceKey = block.getLootTable();
         if (resourceKey != null) {
            ResourceLocation location = resourceKey.location();
            LootTable lootTable = lootTables.remove(location);
            TooltipContext.set(location);
            if (config.blockCategories.stream().filter(f -> f.validate(block)).findFirst().map(f -> !f.isHidden()).orElse(false)) {
               List<Item> items = lootTableItems.getOrDefault(location, Collections.emptyList());
               List<ILootModifier<?>> lootModifiers = Stream.concat(
                     blockLootModifiers.stream().filter(m -> predicateModifier((ILootModifier<?>)m, block, items)),
                     lootTableLootModifiers.stream().filter(m -> predicateModifier((ILootModifier<?>)m, location, items))
                  )
                  .toList();

               try {
                  if (lootTable != null) {
                     IDataNode node = serverRegistry.parseTable(lootModifiers, lootTable);
                     List<IDataNode> fakePools = getFakeLootPools(location, serverRegistry, fakeLootTables);
                     if (node instanceof LootTableNode lootTableNode) {
                        fakePools.forEach(lootTableNode::addChildren);
                     }

                     lootNodes.put(location, node);
                  } else if (!lootModifiers.isEmpty()) {
                     IDataNode node = serverRegistry.parseTable(lootModifiers);
                     List<IDataNode> fakePools = getFakeLootPools(location, serverRegistry, fakeLootTables);
                     if (node instanceof LootTableNode lootTableNode) {
                        fakePools.forEach(lootTableNode::addChildren);
                     }

                     lootNodes.put(location, node);
                  } else {
                     LootTable fakeLootTable = fakeLootTables.get(location);
                     if (fakeLootTable != null) {
                        lootNodes.put(location, serverRegistry.parseTable(Collections.emptyList(), fakeLootTable));
                     } else {
                        LOGGER.debug("Missing block loot table for {}", location);
                     }
                  }
               } catch (Throwable var18) {
                  LOGGER.warn("Failed to parse block loot table {} with error {}", new Object[]{location, var18.getMessage(), var18});
               }
            }

            TooltipContext.clear();
         }
      }

      return lootNodes;
   }

   private static boolean mayHaveLoot(LootServerRegistry serverRegistry, EntityType<?> type, Set<ResourceLocation> knownTables, boolean entityModifiers) {
      try {
         return knownTables.contains(type.getDefaultLootTable().location())
            || serverRegistry.hasEntityVariants(type)
            || entityModifiers && type.getCategory() != net.minecraft.world.entity.MobCategory.MISC;
      } catch (Throwable t) {
         return false;
      }
   }

   @NotNull
   private static Map<ResourceLocation, IDataNode> processEntities(
      LootServerRegistry serverRegistry,
      LootViewConfig config,
      Map<EntityType<?>, List<Entity>> entities,
      Map<ResourceLocation, LootTable> lootTables,
      Map<ResourceLocation, LootTable> fakeLootTables,
      List<ILootModifier<?>> entityLootModifiers,
      List<ILootModifier<?>> lootTableLootModifiers,
      Map<ResourceLocation, List<Item>> lootTableItems
   ) {
      Map<ResourceLocation, IDataNode> lootNodes = new HashMap<>();
      Set<ResourceLocation> knownTables = new HashSet<>(lootTables.keySet());
      knownTables.addAll(fakeLootTables.keySet());

      for (EntityType<?> entityType : BuiltInRegistries.ENTITY_TYPE) {
         if (isDisabled(config, entityType)) {
            lootTables.remove(entityType.getDefaultLootTable().location());
         } else if (entityType != EntityType.PLAYER && mayHaveLoot(serverRegistry, entityType, knownTables, !entityLootModifiers.isEmpty())) {
            for (Entity entity : entities.getOrDefault(entityType, List.of())) {
               if (entity instanceof Mob) {
                  Mob mob = (Mob)entity;
                  ResourceKey<LootTable> resourceKey = mob.getLootTable();
                  if (resourceKey != null) {
                     ResourceLocation location = resourceKey.location();
                     LootTable lootTable = lootTables.remove(location);
                     TooltipContext.set(location);
                     if (config.entityCategories.stream().filter(f -> f.validate(entityType)).findFirst().map(f -> !f.isHidden()).orElse(false)) {
                        List<Item> items = lootTableItems.getOrDefault(location, Collections.emptyList());
                        List<ILootModifier<?>> lootModifiers = Stream.concat(
                              entityLootModifiers.stream().filter(m -> predicateModifier((ILootModifier<?>)m, entity, items)),
                              lootTableLootModifiers.stream().filter(m -> predicateModifier((ILootModifier<?>)m, location, items))
                           )
                           .toList();

                        try {
                           if (lootTable != null) {
                              IDataNode node = serverRegistry.parseTable(lootModifiers, lootTable);
                              List<IDataNode> fakePools = getFakeLootPools(location, serverRegistry, fakeLootTables);
                              if (node instanceof LootTableNode lootTableNode) {
                                 fakePools.forEach(lootTableNode::addChildren);
                              }

                              lootNodes.put(location, node);
                           } else if (!lootModifiers.isEmpty()) {
                              IDataNode node = serverRegistry.parseTable(lootModifiers);
                              List<IDataNode> fakePools = getFakeLootPools(location, serverRegistry, fakeLootTables);
                              if (node instanceof LootTableNode lootTableNode) {
                                 fakePools.forEach(lootTableNode::addChildren);
                              }

                              lootNodes.put(location, node);
                           } else {
                              LootTable fakeLootTable = fakeLootTables.get(location);
                              if (fakeLootTable != null) {
                                 lootNodes.put(location, serverRegistry.parseTable(Collections.emptyList(), fakeLootTable));
                              } else {
                                 LOGGER.debug("Missing entity loot table for {}", location);
                              }
                           }
                        } catch (Throwable var23) {
                           LOGGER.warn("Failed to parse entity loot table {} with error {}", new Object[]{location, var23.getMessage(), var23});
                        }
                     }

                     TooltipContext.clear();
                  }
               }
            }
         }
      }

      return lootNodes;
   }

   @NotNull
   private static Map<ResourceLocation, IDataNode> processLootTables(
      LootServerRegistry serverRegistry,
      LootViewConfig config,
      Map<ResourceLocation, LootTable> lootTables,
      Map<ResourceLocation, LootTable> fakeLootTables,
      List<ILootModifier<?>> lootTableLootModifiers,
      Map<ResourceLocation, List<Item>> lootTableItems
   ) {
      Map<ResourceLocation, IDataNode> lootNodes = new HashMap<>();

      for (Entry<ResourceLocation, LootTable> entry : lootTables.entrySet()) {
         ResourceLocation location = entry.getKey();
         TooltipContext.set(location);
         if (config.gameplayCategories.stream().filter(f -> f.validate(location)).findFirst().map(f -> !f.isHidden()).orElse(true)) {
            LootTable lootTable = entry.getValue();
            List<Item> items = lootTableItems.get(location);
            List<ILootModifier<?>> lootModifiers = lootTableLootModifiers.stream()
               .filter(m -> predicateModifier((ILootModifier<?>)m, location, items))
               .toList();

            try {
               IDataNode node = serverRegistry.parseTable(lootModifiers, lootTable);
               List<IDataNode> fakePools = getFakeLootPools(location, serverRegistry, fakeLootTables);
               if (node instanceof LootTableNode lootTableNode) {
                  fakePools.forEach(lootTableNode::addChildren);
               }

               lootNodes.put(location, node);
            } catch (Throwable var16) {
               LOGGER.warn("Failed to parse loot table {} with error {}", new Object[]{location, var16.getMessage(), var16});
            }
         }

         TooltipContext.clear();
      }

      lootTables.clear();
      return lootNodes;
   }

   @NotNull
   private static Map<ResourceLocation, IDataNode> processTrades(
      Level level, LootServerRegistry serverRegistry, LootViewConfig config, Map<ResourceLocation, Pair<List<Item>, List<Item>>> tradeItems
   ) {
      Map<ResourceLocation, IDataNode> nodes = new HashMap<>();
      Map<VillagerProfession, Int2ObjectMap<ItemListing[]>> trades = VillagerTrades.TRADES;
      Map<VillagerProfession, Int2ObjectMap<ItemListing[]>> experimentalTrades = VillagerTrades.EXPERIMENTAL_TRADES;

      for (Entry<ResourceKey<VillagerProfession>, VillagerProfession> entry : BuiltInRegistries.VILLAGER_PROFESSION.entrySet()) {
         ResourceLocation location = entry.getKey().location();
         TooltipContext.set(location);
         if (config.tradeCategories.stream().filter(f -> f.validate(location)).findFirst().map(f -> !f.isHidden()).orElse(false)) {
            Int2ObjectMap<ItemListing[]> itemListingMap = null;
            if (level.enabledFeatures().contains(FeatureFlags.TRADE_REBALANCE)) {
               itemListingMap = experimentalTrades.get(entry.getValue());
            }

            if (itemListingMap == null) {
               itemListingMap = trades.get(entry.getValue());
            }

            if (itemListingMap != null && itemListingMap.int2ObjectEntrySet().stream().anyMatch(e -> ((ItemListing[])e.getValue()).length > 0)) {
               try {
                  nodes.put(location, serverRegistry.parseTrade(itemListingMap));
                  tradeItems.put(location, ItemCollectorUtils.collectTradeItems(serverRegistry, itemListingMap));
               } catch (Throwable var12) {
                  LOGGER.warn("Failed to parse trade for villager {} with error {}", new Object[]{location, var12.getMessage(), var12});
               }
            } else {
               LOGGER.debug("No trades defined for {}", location);
            }
         }

         TooltipContext.clear();
      }

      return nodes;
   }

   @NotNull
   private static IDataNode processWanderingTrader(Level level, LootServerRegistry serverRegistry) {
      try {
         if (level.enabledFeatures().contains(FeatureFlags.TRADE_REBALANCE)) {
            Int2ObjectMap<ItemListing[]> trades = new Int2ObjectOpenHashMap();
            VillagerTrades.EXPERIMENTAL_WANDERING_TRADER_TRADES.forEach(pair -> trades.put((Integer)pair.getValue(), (ItemListing[])pair.getKey()));
            return serverRegistry.parseTrade(trades);
         } else {
            return serverRegistry.parseTrade(VillagerTrades.WANDERING_TRADER_TRADES);
         }
      } catch (Throwable var3) {
         LOGGER.warn("Failed to parse wandering trader with error {}", var3.getMessage(), var3);
         return new MissingNode(TooltipNode.empty());
      }
   }

   private static <T> boolean predicateModifier(ILootModifier<?> modifier, T value, List<Item> items) {
      return ((ILootModifier<T>)modifier).predicate(value) && predicateItem(modifier, items);
   }

   private static boolean predicateItem(ILootModifier<?> modifier, List<Item> items) {
      if (items.isEmpty()) {
         return true;
      } else {
         List<IOperation> operations = modifier.getOperations();
         return items.stream().anyMatch(i -> {
            ItemStack stack = i.getDefaultInstance();
            return operations.stream().anyMatch(o -> o.predicate().test(stack));
         });
      }
   }

   @NotNull
   private static List<ItemStack> collectItems(IDataNode node) {
      List<ItemStack> itemStacks = new ArrayList<>();
      if (node instanceof ListNode listNode) {
         for (IDataNode n : listNode.nodes()) {
            itemStacks.addAll(collectItems(n));
         }
      } else if (node instanceof IItemNode itemNode) {
         itemStacks.addAll((Collection<? extends ItemStack>)itemNode.getModifiedItem().map(List::of, AbstractServer::toItemStacks));
      }

      return itemStacks;
   }

   private void writeLootData(
      RegistryFriendlyByteBuf buf, Map<ResourceLocation, List<ItemStack>> lootTableItemStacks, Map<ResourceLocation, IDataNode> lootNodes
   ) {
      LootServerRegistry utils = PluginManager.getInstance().serverRegistry;
      int countIndex = buf.writerIndex();
      int successfulNodes = 0;
      buf.writeInt(lootNodes.size());

      for (Entry<ResourceLocation, IDataNode> nodeEntry : lootNodes.entrySet()) {
         int startOfNode = buf.writerIndex();

         try {
            TooltipContext.set(nodeEntry.getKey());
            buf.writeResourceLocation(nodeEntry.getKey());
            nodeEntry.getValue().encode(utils, buf);
            ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(buf, lootTableItemStacks.getOrDefault(nodeEntry.getKey(), Collections.emptyList()));
            successfulNodes++;
         } catch (Throwable var14) {
            buf.writerIndex(startOfNode);
            LOGGER.warn("Failed to write loot data in {}", nodeEntry.getKey(), var14);
         } finally {
            TooltipContext.clear();
         }
      }

      if (successfulNodes != lootNodes.size()) {
         int endIndex = buf.writerIndex();
         buf.writerIndex(countIndex);
         buf.writeInt(successfulNodes);
         buf.writerIndex(endIndex);
      }

      lootNodes.clear();
      lootTableItemStacks.clear();
   }

   private void writeTradeData(
      RegistryFriendlyByteBuf buf,
      Map<ResourceLocation, IDataNode> trades,
      Map<ResourceLocation, Pair<List<Item>, List<Item>>> items,
      IDataNode wanderingTraderNode,
      Pair<List<Item>, List<Item>> wanderingTraderItems
   ) {
      LootServerRegistry utils = PluginManager.getInstance().serverRegistry;
      int countIndex = buf.writerIndex();
      int successfulNodes = 0;
      buf.writeInt(trades.size());

      for (Entry<ResourceLocation, IDataNode> nodeEntry : trades.entrySet()) {
         int startOfNode = buf.writerIndex();

         try {
            Pair<List<Item>, List<Item>> pair = items.getOrDefault(nodeEntry.getKey(), new Pair(Collections.emptyList(), Collections.emptyList()));
            TooltipContext.set(nodeEntry.getKey());
            buf.writeResourceLocation(nodeEntry.getKey());
            nodeEntry.getValue().encode(utils, buf);
            buf.writeCollection((Collection<Item>)pair.getA(), (b, i) -> b.writeResourceLocation(BuiltInRegistries.ITEM.getKey(i)));
            buf.writeCollection((Collection<Item>)pair.getB(), (b, i) -> b.writeResourceLocation(BuiltInRegistries.ITEM.getKey(i)));
            successfulNodes++;
         } catch (Throwable var25) {
            buf.writerIndex(startOfNode);
            LOGGER.warn("Failed to write trade data in {}", nodeEntry.getKey(), var25);
         } finally {
            TooltipContext.clear();
         }
      }

      if (successfulNodes != trades.size()) {
         int endIndex = buf.writerIndex();
         buf.writerIndex(countIndex);
         buf.writeInt(successfulNodes);
         buf.writerIndex(endIndex);
      }

      int wtStart = buf.writerIndex();

      try {
         TooltipContext.set(ResourceLocation.withDefaultNamespace("wandering_trader"));
         wanderingTraderNode.encode(utils, buf);
         buf.writeCollection((Collection<Item>)wanderingTraderItems.getA(), (b, i) -> b.writeResourceLocation(BuiltInRegistries.ITEM.getKey(i)));
         buf.writeCollection((Collection<Item>)wanderingTraderItems.getB(), (b, i) -> b.writeResourceLocation(BuiltInRegistries.ITEM.getKey(i)));
      } catch (Throwable var23) {
         LOGGER.warn("Failed to encode Wandering Trader", var23);
         buf.writerIndex(wtStart);
         new TradeNode(utils, new Int2ObjectOpenHashMap()).encode(utils, buf);
         buf.writeCollection(List.of(), (b, i) -> {
         });
         buf.writeCollection(List.of(), (b, i) -> {
         });
      } finally {
         TooltipContext.clear();
      }

      trades.clear();
      items.clear();
   }

   private static List<LootDataChunkMessage> compressData(ByteBuf rawBuf) {
      int rawSize = rawBuf.readableBytes();
      ByteArrayOutputStream bos = new ByteArrayOutputStream(rawSize);

      try (GZIPOutputStream gzip = new GZIPOutputStream(bos)) {
         rawBuf.readBytes(gzip, rawBuf.readableBytes());
      } catch (IOException var12) {
         throw new RuntimeException(var12);
      } finally {
         rawBuf.release();
      }

      List<LootDataChunkMessage> newChunks = new ArrayList<>();

      byte[] compressedData = bos.toByteArray();
      int totalChunks = (int)Math.ceil((double)compressedData.length / 32768.0);

      for (int i = 0; i < totalChunks; i++) {
         int offset = i * 32768;
         int length = Math.min(32768, compressedData.length - offset);
         byte[] chunkData = new byte[length];
         System.arraycopy(compressedData, offset, chunkData, 0, length);
         newChunks.add(new LootDataChunkMessage(i, chunkData));
      }

      LOGGER.info(
         "Compressed loot data ({} MB -> {} MB) and stored in {} chunk(s)",
         new Object[]{
            DOUBLE_FORMAT.format((double)rawSize / 1024.0 / 1024.0), DOUBLE_FORMAT.format((double)compressedData.length / 1024.0 / 1024.0), totalChunks
         }
      );
      return newChunks;
   }

   private static <T extends ItemLike> List<ItemStack> toItemStacks(TagKey<T> tag) {
      Registry<T> registry = (Registry<T>)BuiltInRegistries.REGISTRY.get(tag.registry().location());
      return registry != null
         ? registry.getTag(tag)
            .map(holders -> holders.stream().<ItemLike>map(net.minecraft.core.Holder::value).map(i -> i.asItem().getDefaultInstance()).toList())
            .orElse(Collections.emptyList())
         : Collections.emptyList();
   }

   private static Map<ResourceLocation, List<Item>> collectLootTableItems(
      Map<ResourceLocation, LootTable> lootTables, Map<ResourceLocation, LootTable> fakeLootTables
   ) {
      Map<ResourceLocation, List<Item>> items = new HashMap<>();

      for (Entry<ResourceLocation, LootTable> entry : lootTables.entrySet()) {
         items.put(entry.getKey(), getItemsSafe(entry));
      }

      for (Entry<ResourceLocation, LootTable> entry : fakeLootTables.entrySet()) {
         items.compute(entry.getKey(), (key, value) -> {
            List<Item> tableItems = getItemsSafe(entry);
            if (value == null) {
               return tableItems;
            } else {
               value.addAll(tableItems);
               return value;
            }
         });
      }

      return items;
   }

   private static List<IDataNode> getFakeLootPools(ResourceLocation location, LootServerRegistry serverRegistry, Map<ResourceLocation, LootTable> fakeLootTables) {
      LootTable fakeLootTable = fakeLootTables.get(location);
      return fakeLootTable != null && serverRegistry.parseTable(Collections.emptyList(), fakeLootTable) instanceof LootTableNode fakeLootTableNode
         ? fakeLootTableNode.nodes()
         : Collections.emptyList();
   }
}
