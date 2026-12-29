package dev.lorp.tei.client;

import com.google.common.collect.Sets;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.effect.EffectData;
import dev.lorp.tei.effect.EffectDataLoader;
import dev.lorp.tei.effect.EffectNetwork;
import dev.lorp.tei.api.TeiMenus;
import dev.lorp.tei.loot.LootAnalyzer;
import dev.lorp.tei.loot.LootData;
import dev.lorp.tei.loot.LootInfo;
import dev.lorp.tei.lootview.manager.FakeLootDataManager;
import dev.lorp.tei.lootview.manager.PluginManager;
import dev.lorp.tei.lootview.network.LocalLootReader;
import dev.lorp.tei.menu.MenuNetwork;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.structure.StructureAnalyzer;
import dev.lorp.tei.structure.StructureData;
import dev.lorp.tei.structure.StructureInfo;
import dev.lorp.tei.worldgen.OreAnalyzer;
import dev.lorp.tei.worldgen.OreData;
import dev.lorp.tei.worldgen.OreInfo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;

public final class LocalServerData {
   private static final int MAX_WAIT_TICKS = 100;
   private static final Executor READER = task -> {
      Thread thread = new Thread(task, "TEI-Local-Data");
      thread.setDaemon(true);
      thread.start();
   };
   private static final long ENTITY_NANOS = 20_000_000L;
   private static boolean wanted;
   private static int waited;
   private static int generation;
   @Nullable
   private static LocalLootReader reader;
   @Nullable
   private static LocalServerData.Loaded preparing;
   private static CompletableFuture<LocalServerData.Worldgen> worldgen = CompletableFuture.completedFuture(null);
   private static volatile java.lang.ref.SoftReference<LocalServerData.Worldgen> lastWorldgen = new java.lang.ref.SoftReference<>(null);

   private record Loaded(
      ReloadableServerRegistries.Holder registries,
      Set<ResourceLocation> tables,
      Map<ResourceLocation, LootTable> fakeTables,
      List<LootInfo> loot,
      List<String> menus,
      EffectDataLoader.Data effects,
      Runnable modifiers
   ) {
   }

   private record Worldgen(FeatureFlagSet features, long blockTags, List<OreInfo> ores, List<StructureInfo> structures) {
   }

   private LocalServerData() {
   }

   public static void request() {
      stop();
      wanted = true;
      waited = 0;
   }

   public static void stop() {
      wanted = false;
      preparing = null;
      generation++;
      if (reader != null) {
         reader.finishReading();
         reader = null;
         PluginManager.getInstance().deregisterServerEvent();
      }
   }

   public static void tick() {
      if (preparing != null) {
         guarded(LocalServerData::prepareEntities);
      } else if (wanted) {
         start(Minecraft.getInstance());
      }
   }

   private static void start(Minecraft mc) {
      if (mc.level == null || mc.player == null || mc.level.getRecipeManager().getRecipes().isEmpty() && waited++ < MAX_WAIT_TICKS) {
         return;
      }

      wanted = false;
      int current = generation;
      ClientLevel level = mc.level;
      CompletableFuture<LocalServerData.Loaded> loot = new CompletableFuture<>();
      CompletableFuture<LocalServerData.Worldgen> world = new CompletableFuture<>();
      worldgen = world;
      READER.execute(() -> read(mc, level.registryAccess(), level.enabledFeatures(), loot, world));
      loot.whenCompleteAsync((loaded, error) -> {
         if (current != generation) {
            return;
         }

         if (error != null) {
            TrulyEnoughItems.LOGGER.error("[TEI] Could not read the loot data of the installed mods", error);
            finish(new byte[0]);
         } else {
            guarded(() -> show(loaded, level));
         }
      }, mc);
   }

   private static void guarded(Runnable step) {
      try {
         step.run();
      } catch (Throwable t) {
         TrulyEnoughItems.LOGGER.error("[TEI] Could not show the loot data of the installed mods", t);
         stop();
         finish(new byte[0]);
      }
   }

   private static void finish(byte[] data) {
      PluginManager.getInstance().clientRegistry.completeLocally(data);
      int current = generation;
      worldgen.whenCompleteAsync((found, error) -> {
         if (current != generation) {
            return;
         }

         if (error != null) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not read the world generation of the installed mods; ore and structure pages stay empty", error);
         } else if (found != null) {
            OreData.receive(true, found.ores());
            StructureData.receive(true, true, found.structures());
         }

         worldgen = CompletableFuture.completedFuture(null);
      }, Minecraft.getInstance());
   }

   private static void show(LocalServerData.Loaded loaded, ClientLevel level) {
      TeiMenus.receive(loaded.menus());
      LootData.receive(true, loaded.loot());
      EffectNetwork.chunks(loaded.effects()).forEach(EffectData::receive);
      loaded.modifiers().run();
      PluginManager plugins = PluginManager.getInstance();
      plugins.registerServerEvent(level, loaded.registries().get());
      reader = new LocalLootReader(plugins.serverRegistry, level, loaded.tables());
      preparing = loaded;
   }

   private static void prepareEntities() {
      LocalServerData.Loaded loaded = preparing;
      LocalLootReader made = reader;
      if (!made.createEntities(ENTITY_NANOS)) {
         return;
      }

      preparing = null;
      int current = generation;
      made.getFakeLootDataManager().getLootTables().putAll(loaded.fakeTables());
      made.readLootTables(loaded.registries());
      made.data().thenAcceptAsync(data -> {
         if (current == generation) {
            reader = null;
            PluginManager.getInstance().deregisterServerEvent();
            finish(data);
         }
      }, Minecraft.getInstance());
   }

   private static void read(
      Minecraft mc,
      RegistryAccess synced,
      FeatureFlagSet features,
      CompletableFuture<LocalServerData.Loaded> loot,
      CompletableFuture<LocalServerData.Worldgen> world
   ) {
      long start = System.nanoTime();

      try {
         PackRepository packs = Services.PLATFORM.dataPacks(mc.directoryValidator());
         select(packs, features);

         try (CloseableResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs.openAllSelected())) {
            LocalServerData.Loaded loaded = loadLoot(resources, synced);
            TrulyEnoughItems.LOGGER.info(
               "[TEI] The server has no TEI: read the loot data of {} data packs from this computer in {} ms", packs.getSelectedPacks().size(),
               (System.nanoTime() - start) / 1000000L
            );
            loot.complete(loaded);
            world.complete(worldgen(resources, features, loaded.tables()));
         }
      } catch (Throwable t) {
         loot.completeExceptionally(t);
         world.completeExceptionally(t);
      }
   }

   private static long blockTags() {
      return BuiltInRegistries.BLOCK.getTags().filter(t -> t.getSecond().size() > 0).mapToLong(t -> t.getFirst().location().hashCode() * 31L + t.getSecond().size()).sum();
   }

   private static LocalServerData.Worldgen worldgen(ResourceManager resources, FeatureFlagSet features, Set<ResourceLocation> lootTables) {
      long blockTags = blockTags();
      LocalServerData.Worldgen last = lastWorldgen.get();
      if (last == null || !last.features().equals(features) || last.blockTags() != blockTags) {
         last = loadWorldgen(resources, features, blockTags, lootTables);
         lastWorldgen = new java.lang.ref.SoftReference<>(last);
      }

      return last;
   }

   private static LocalServerData.Worldgen loadWorldgen(
      ResourceManager resources, FeatureFlagSet features, long blockTags, Set<ResourceLocation> lootTables
   ) {
      long start = System.nanoTime();
      LayeredRegistryAccess<RegistryLayer> layers = RegistryLayer.createRegistryAccess();
      RegistryAccess.Frozen loaded = RegistryDataLoader.load(
         resources, layers.getAccessForLoading(RegistryLayer.WORLDGEN), Services.PLATFORM.worldgenRegistries()
      );
      layers = layers.replaceFrom(RegistryLayer.WORLDGEN, loaded);
      RegistryAccess.Frozen dimensions = RegistryDataLoader.load(
         resources, layers.getAccessForLoading(RegistryLayer.DIMENSIONS), RegistryDataLoader.DIMENSION_REGISTRIES
      );
      RegistryAccess.Frozen all = layers.replaceFrom(RegistryLayer.DIMENSIONS, dimensions).compositeAccess();
      loaded.registries().forEach(r -> bindTags(r.value(), resources));
      Services.PLATFORM.modifyWorldgen(all);
      LocalServerData.Worldgen out = new LocalServerData.Worldgen(
         features,
         blockTags,
         OreAnalyzer.analyze(all),
         StructureAnalyzer.analyze(new StructureAnalyzer.Input(all, resources, lootTables, Map.of()))
      );
      TrulyEnoughItems.LOGGER.info(
         "[TEI] Read {} ore and geode features and {} structures from this computer in {} ms", out.ores().size(), out.structures().size(),
         (System.nanoTime() - start) / 1000000L
      );
      return out;
   }

   private static <T> void bindTags(Registry<T> registry, ResourceManager resources) {
      TagLoader<Holder<T>> loader = new TagLoader<>(id -> registry.getHolder(id), Registries.tagsDirPath(registry.key()));
      Map<TagKey<T>, List<Holder<T>>> tags = new HashMap<>();
      loader.loadAndBuild(resources).forEach((id, holders) -> tags.put(TagKey.create(registry.key(), id), List.copyOf(holders)));
      registry.bindTags(tags);
   }

   private static LocalServerData.Loaded loadLoot(ResourceManager resources, RegistryAccess synced) {
      LayeredRegistryAccess<RegistryLayer> base = RegistryLayer.createRegistryAccess().replaceFrom(RegistryLayer.WORLDGEN, withoutBuiltIn(synced));
      RegistryAccess.Frozen all = ReloadableServerRegistries.reload(base, resources, Runnable::run).join().compositeAccess();
      ReloadableServerRegistries.Holder holder = new ReloadableServerRegistries.Holder(all);
      return new LocalServerData.Loaded(
         holder,
         Set.copyOf(holder.getKeys(Registries.LOOT_TABLE)),
         FakeLootDataManager.read(resources, all),
         LootAnalyzer.analyze(holder),
         MenuNetwork.read(resources, holder),
         EffectDataLoader.read(resources, all),
         dev.lorp.tei.lootview.platform.Services.getPlatform().readLootModifiers(resources, all)
      );
   }

   private static void select(PackRepository packs, FeatureFlagSet features) {
      MinecraftServer.configurePackRepository(packs, new WorldDataConfiguration(DataPackConfig.DEFAULT, features), false, false);
      Set<String> selected = Sets.newLinkedHashSet(packs.getSelectedIds());
      for (Pack p : packs.getAvailablePacks()) {
         if (!p.getRequestedFeatures().isEmpty() && p.getRequestedFeatures().isSubsetOf(features)) {
            selected.add(p.getId());
         }
      }

      packs.setSelected(selected);
   }

   private static RegistryAccess.Frozen withoutBuiltIn(RegistryAccess synced) {
      List<Registry<?>> out = new ArrayList<>();
      synced.registries().map(RegistryAccess.RegistryEntry::value).filter(r -> !BuiltInRegistries.REGISTRY.containsKey(r.key().location())).forEach(out::add);
      for (RegistryDataLoader.RegistryData<?> d : RegistryDataLoader.WORLDGEN_REGISTRIES) {
         if (synced.registry(d.key()).isEmpty()) {
            out.add(empty(d));
         }
      }

      return new RegistryAccess.ImmutableRegistryAccess(out).freeze();
   }

   private static <T> Registry<T> empty(RegistryDataLoader.RegistryData<T> data) {
      return new MappedRegistry<>(data.key(), com.mojang.serialization.Lifecycle.stable());
   }
}
