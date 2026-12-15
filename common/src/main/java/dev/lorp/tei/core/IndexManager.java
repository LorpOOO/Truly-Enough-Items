package dev.lorp.tei.core;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.client.TeiBenchmark;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

public final class IndexManager {
   private static final ForkJoinPool POOL = new ForkJoinPool(Math.max(1, Runtime.getRuntime().availableProcessors() - 1), pool -> {
      ForkJoinWorkerThread t = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
      t.setName("TEI-Indexer-" + t.getPoolIndex());
      t.setDaemon(true);
      t.setContextClassLoader(TrulyEnoughItems.class.getClassLoader());
      return t;
   }, null, false);
   private static final long SLICE_NS = 8000000L;
   private static final long FIRST_SLICE_NS = 45000000L;
   private static final AtomicInteger GENERATION = new AtomicInteger();
   private static volatile RecipeIndex current = RecipeIndex.EMPTY;
   private static volatile boolean building;
   private static volatile boolean dirty;
   private static final List<Runnable> LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();
   /** Consecutive failed builds; one automatic retry, then wait for the next real change. */
   private static int failedBuilds;
   @Nullable
   private static IndexManager.Build pending;
   @Nullable
   private static CompletableFuture<?> background;
   private static long lastSliceAt;
   private static volatile boolean itemsOnly;
   private static int itemsOnlyGen = -1;
   /** Building the index on the world-loading screen (and holding that screen until it is done). */
   static final boolean JOIN_LOADING = false;
   /** Main-thread budget per frame while the world-loading screen is up: nothing else needs those frames. */
   private static final long LOADING_SLICE_NS = 150000000L;
   /** Longest the join screen is kept open for TEI after the world itself is ready. */
   private static final long JOIN_HOLD_LIMIT_NS = 90000000000L;
   /** How long a fresh join waits for the server's recipes before building without them. */
   private static final long RECIPE_WAIT_LIMIT_NS = 10000000000L;
   /** Set on login until the first full index of that world is in: the join screen stays up meanwhile. */
   private static volatile boolean joinHold;
   private static long joinedAt;
   private static boolean recipesSinceJoin;

   private IndexManager() {
   }

   public static RecipeIndex get() {
      return current;
   }

   public static boolean isItemsOnly() {
      return itemsOnly;
   }

   public static boolean isBuilding() {
      return building;
   }

   /** Something asked for a rebuild that has not started yet (e.g. waiting for an update burst to settle). */
   public static boolean isDirty() {
      return dirty;
   }

   /** Runs every swap listener; one that throws must not stop the others (TeiClient, CatalogRuntime, ...). */
   private static void fireSwap() {
      for (Runnable l : LISTENERS) {
         try {
            l.run();
         } catch (Throwable var3) {
            TrulyEnoughItems.LOGGER.error("[TEI] Index swap listener failed", var3);
         }
      }
   }

   public static void onSwap(Runnable listener) {
      LISTENERS.add(listener);
   }

   /** When the index was last marked dirty: a burst of updates (a /reload sends tags, recipes, loot...) builds once. */
   private static volatile long dirtyAt;
   private static final long SETTLE_NS = 750000000L;

   /**
    * Data some source is still receiving right after an update (TEI's loot tables after a /reload): a rebuild in play
    * waits for it instead of publishing an index without it and building again when it lands.
    */
   public static volatile java.util.function.BooleanSupplier waitForData = () -> false;

   public static void markDirty() {
      dirty = true;
      dirtyAt = System.nanoTime();
   }

   /** A world was joined: build its index on the loading screen, before the player can move. */
   public static void onJoin() {
      dirty = true;
      dirtyAt = System.nanoTime();
      if (!JOIN_LOADING) {
         return;
      }

      joinHold = true;
      joinedAt = System.nanoTime();
      recipesSinceJoin = false;
   }

   public static void onRecipes() {
      dirty = true;
      dirtyAt = System.nanoTime();
      recipesSinceJoin = true;
      if (joinHold) {
         // The recipes are the last thing the build needs: start right away instead of on the next client tick.
         tick();
      }
   }

   /** Whether the world-loading screen should stay up because TEI's first index of this world is not ready. */
   public static boolean holdJoinScreen() {
      if (!joinHold) {
         return false;
      } else if (System.nanoTime() - joinedAt > JOIN_HOLD_LIMIT_NS) {
         joinHold = false;
         return false;
      } else {
         return true;
      }
   }

   /** Progress of the running build for the loading screen, 0..1. */
   public static float progress() {
      IndexManager.Build b = pending;
      if (b != null) {
         int n = Math.max(1, b.plugins.size());
         return b.collected == null ? 0.0F : 0.05F + 0.75F * Math.min(b.plugin, n) / n;
      } else {
         return building ? 0.85F : (dirty ? 0.0F : 1.0F);
      }
   }

   static boolean onLoadingScreen(Minecraft mc) {
      return mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen
         || mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen
         || mc.screen instanceof net.minecraft.client.gui.screens.ProgressScreen
         || mc.screen instanceof net.minecraft.client.gui.screens.GenericMessageScreen;
   }

   public static void clear() {
      GENERATION.incrementAndGet();
      IndexManager.Build b = pending;
      pending = null;
      if (b != null && b.sample) {
         IndexTimings.stopSampling();
      }

      current = RecipeIndex.EMPTY;
      itemsOnly = false;
      dirty = false;
      building = false;
      joinHold = false;
      recipesSinceJoin = false;
      // The finished future holds the last built index; a stale build still running just completes unreferenced.
      background = null;

      for (ITeiPlugin p : PluginManager.plugins()) {
         try {
            p.clear();
         } catch (Throwable var4) {
            TrulyEnoughItems.LOGGER.error("[TEI] Plugin {} failed to clear", p.id(), var4);
         }
      }

      fireSwap();
   }

   public static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (pending != null) {
         if (System.nanoTime() - lastSliceAt > 100000000L) {
            slice(mc);
         }
      } else if (dirty && !building && mc.level != null && mc.player != null && mc.getConnection() != null) {
         // A fresh join gets its recipes right after the login packet: wait for them, or the index is built twice.
         if (joinHold && !recipesSinceJoin && System.nanoTime() - joinedAt < RECIPE_WAIT_LIMIT_NS) {
            return;
         }

         // In play, let the rest of an update burst arrive first instead of rebuilding for each part of it.
         if (!joinHold && current != RecipeIndex.EMPTY && System.nanoTime() - dirtyAt < SETTLE_NS) {
            return;
         }

         if (!joinHold && current != RecipeIndex.EMPTY) {
            try {
               if (waitForData.getAsBoolean()) {
                  return;
               }
            } catch (Throwable ignored) {
            }
         }

         if (background == null || background.isDone()) {
            dirty = false;
            start(mc);
            slice(mc);
         }
      }
   }

   public static void frame() {
      if (pending != null) {
         slice(Minecraft.getInstance());
      }
   }

   private static void start(Minecraft mc) {
      long t0 = System.nanoTime();
      IndexTimings.reset();
      IndexTimings.mainThreadNs = 0L;
      IndexTimings.maxSliceNs = 0L;
      IndexTimings.maxStepNs = 0L;
      IndexTimings.maxStepAt = "";
      IndexTimings.slices = 0;
      IndexTimings.itemListNs = 0L;
      boolean sample = TeiBenchmark.ENABLED && IndexTimings.SAMPLES.isEmpty();
      if (sample) {
         IndexTimings.startSampling(Thread.currentThread());
      }

      int gen = GENERATION.incrementAndGet();
      building = true;
      pending = new IndexManager.Build(gen, t0, sample, mc.level.getRecipeManager(), mc.level.registryAccess(), enabledPlugins());
   }

   /** Every plugin except TEI's own recipe sources switched off in the pack settings. */
   private static List<ITeiPlugin> enabledPlugins() {
      List<ITeiPlugin> all = PluginManager.plugins();
      List<ITeiPlugin> out = new ArrayList<>(all.size());

      for (ITeiPlugin p : all) {
         boolean off = false;

         try {
            off = dev.lorp.tei.client.TeiConfig.isTeiRecipesDisabled(p.id());
         } catch (Throwable ignored) {
         }

         if (!off) {
            out.add(p);
         } else {
            try {
               p.clear();
            } catch (Throwable ignored) {
            }
         }
      }

      return out;
   }

   private static void slice(Minecraft mc) {
      IndexManager.Build b = pending;
      if (b != null) {
         if (mc.level == null) {
            pending = null;
            building = false;
            dirty = true;
            if (b.sample) {
               IndexTimings.stopSampling();
            }
         } else {
            long s = System.nanoTime();
            boolean first = current.displays().isEmpty();
            long deadline = s + (JOIN_LOADING && onLoadingScreen(mc) ? LOADING_SLICE_NS : first ? 45000000L : 8000000L);
            if (b.sample) {
               IndexTimings.sampleActive = true;
            }

            boolean done = false;

            label92: {
               try {
                  while (true) {
                     long as = System.nanoTime();
                     String at = b.collected == null ? "collect items" : b.plugin < b.plugins.size() ? b.plugins.get(b.plugin).id() + (b.prepared ? " step" : " prepare") : "finish";
                     IndexTimings.unitNs = 0L;
                     IndexTimings.unitAt = "";
                     done = advance(mc, b, deadline);
                     long ad = System.nanoTime() - as;
                     if (ad > IndexTimings.maxStepNs) {
                        IndexTimings.maxStepNs = ad;
                        IndexTimings.maxStepAt = IndexTimings.unitNs > 0L
                           ? at + String.format(java.util.Locale.ROOT, " (longest unit %.1f ms: %s)", IndexTimings.unitNs / 1000000.0, IndexTimings.unitAt)
                           : at;
                     }
                     if (done || b.waitItems || System.nanoTime() >= deadline) {
                        break label92;
                     }
                  }
               } catch (Throwable var16) {
                  TrulyEnoughItems.LOGGER.error("[TEI] Index preparation failed", var16);
                  pending = null;
                  building = false;
                  joinHold = false;
                  if (b.sample) {
                     IndexTimings.stopSampling();
                  }
               } finally {
                  IndexTimings.sampleActive = false;
                  long d = System.nanoTime() - s;
                  IndexTimings.mainThreadNs += d;
                  IndexTimings.maxSliceNs = Math.max(IndexTimings.maxSliceNs, d);
                  IndexTimings.slices++;
                  lastSliceAt = System.nanoTime();
               }

               return;
            }

            if (done) {
               submit(mc, b);
            }
         }
      }
   }

   private static boolean advance(Minecraft mc, IndexManager.Build b, long deadline) {
      if (b.waitItems) {
         if (System.nanoTime() - b.waitSince < 1000000000L) {
            return false;
         }

         b.waitItems = false;
      }

      if (b.collected == null) {
         long c = System.nanoTime();
         b.collected = collectItems(mc, b.access);
         IndexTimings.collectItemsNs = System.nanoTime() - c;
         publishItemsOnly(mc, b);
         return false;
      } else if (b.plugin < b.plugins.size()) {
         ITeiPlugin p = b.plugins.get(b.plugin);
         long ps = System.nanoTime();

         boolean finished;
         try {
            if (!b.prepared) {
               b.prepared = true;
               b.pluginNs = 0L;
               p.prepare(b.access);
               finished = false;
            } else {
               finished = p.prepareStep(deadline);
            }
         } catch (Throwable var9) {
            TrulyEnoughItems.LOGGER.error("[TEI] Plugin {} failed to prepare", p.id(), var9);
            finished = true;
         }

         b.pluginNs = b.pluginNs + (System.nanoTime() - ps);
         if (finished) {
            IndexTimings.PREPARE_NS.put(p.id().toString(), b.pluginNs);
            b.plugin++;
            b.prepared = false;
         }

         return false;
      } else {
         return true;
      }
   }

   private static void publishItemsOnly(Minecraft mc, IndexManager.Build b) {
      // Behind the join screen nobody sees an early item list: skip that extra build and its one-second wait.
      if (current.displays().isEmpty() && !joinHold) {
         int gen = b.gen;
         List<ItemStack> items = b.collected;
         RecipeManager recipes = b.recipes;
         RegistryAccess access = b.access;
         long t0 = b.t0;
         b.waitItems = true;
         b.waitSince = System.nanoTime();
         CompletableFuture.<RecipeIndex>supplyAsync(() -> RecipeIndex.build(List.of(), recipes, access, items), POOL)
            .whenComplete(
               (index, error) -> mc.execute(
                     () -> {
                        b.waitItems = false;
                        if (error != null) {
                           TrulyEnoughItems.LOGGER.warn("[TEI] Items-only index failed", error);
                        }

                        if (gen == GENERATION.get() && building && error == null && current.displays().isEmpty()) {
                           TrulyEnoughItems.LOGGER
                              .info("[TEI] Item list shown {} ms after the build started (recipes follow)", (System.nanoTime() - t0) / 1000000L);
                           current = index;
                           itemsOnly = true;
                           itemsOnlyGen = gen;
                           IndexTimings.itemListNs = System.nanoTime() - t0;
                           fireSwap();
                        } else {
                           TrulyEnoughItems.LOGGER
                              .info(
                                 "[TEI] Items-only index skipped (gen {}/{}, building {}, displays {})",
                                 new Object[]{gen, GENERATION.get(), building, current.displays().size()}
                              );
                        }
                     }
                  )
            );
      }
   }

   private static void submit(Minecraft mc, IndexManager.Build b) {
      pending = null;
      long e0 = System.nanoTime();
      List<ItemStack> extra = new ArrayList<>();

      for (ITeiPlugin p : b.plugins) {
         try {
            extra.addAll(p.extraListStacks());
         } catch (Throwable var17) {
            TrulyEnoughItems.LOGGER.error("[TEI] Plugin {} failed to list extra stacks", p.id(), var17);
         }
      }

      List<ItemStack> items;
      if (extra.isEmpty()) {
         items = b.collected;
      } else {
         List<ItemStack> all = new ArrayList<>(b.collected);

         for (ItemStack s : extra) {
            if (s != null && !s.isEmpty()) {
               all.add(s.copyWithCount(1));
            }
         }

         items = dedupe(all);
      }

      long d = System.nanoTime() - e0;
      IndexTimings.mainThreadNs += d;
      IndexTimings.maxSliceNs = Math.max(IndexTimings.maxSliceNs, d);
      if (d > IndexTimings.maxStepNs) {
         IndexTimings.maxStepNs = d;
         IndexTimings.maxStepAt = "submit (extra list stacks)";
      }

      if (b.sample) {
         IndexTimings.stopSampling();
      }

      int gen = b.gen;
      List<ITeiPlugin> plugins = b.plugins;
      RecipeManager recipes = b.recipes;
      RegistryAccess access = b.access;
      long t0 = b.t0;
      long buildStart = System.nanoTime();
      CompletableFuture<?> f = CompletableFuture.<RecipeIndex>supplyAsync(() -> RecipeIndex.build(plugins, recipes, access, items), POOL)
         .whenComplete((index, error) -> mc.execute(() -> {
               if (gen == GENERATION.get()) {
                  building = false;
                  IndexTimings.buildNs = System.nanoTime() - buildStart;
                  IndexTimings.sinceDirtyNs = System.nanoTime() - t0;
                  if (error != null) {
                     joinHold = false;
                     TrulyEnoughItems.LOGGER.error("[TEI] Index build failed", error);
                     if (failedBuilds++ < 1) {
                        TrulyEnoughItems.LOGGER.warn("[TEI] Retrying the index build once");
                        dirty = true;
                        dirtyAt = System.nanoTime();
                     }
                  } else {
                     if (itemsOnly && itemsOnlyGen == gen) {
                        // Same build, same world state: keep the tooltip text the items-only index already computed.
                        index.search().adoptTooltips(current.search());
                     }

                     current = index;
                     itemsOnly = false;
                     joinHold = false;
                     failedBuilds = 0;

                     if (IndexTimings.itemListNs == 0L) {
                        IndexTimings.itemListNs = IndexTimings.sinceDirtyNs;
                     }

                     fireSwap();
                  }
               }
            }));
      background = f;
   }

   /**
    * Rebuilding the creative tabs here makes the creative screen's own rebuild a no-op, and that rebuild is where vanilla
    * feeds the creative search trees. Feed them the same way, or the creative search box finds nothing (seen when
    * joining a server in survival and switching to creative later).
    */
   private static void refreshCreativeSearch(Minecraft mc, RegistryAccess access) {
      try {
         ClientPacketListener conn = mc.getConnection();
         if (conn != null) {
            SessionSearchTrees trees = conn.searchTrees();

            for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
               // The platform skips tabs without a search box.
               dev.lorp.tei.platform.ClientServices.CLIENT.updateCreativeSearch(trees, access, tab, List.copyOf(tab.getDisplayItems()));
            }
         }
      } catch (Throwable var7) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not refresh the creative search", var7);
      }
   }

   private static List<ItemStack> collectItems(Minecraft mc, RegistryAccess access) {
      List<ItemStack> list = new ArrayList<>();
      Set<Item> seen = new HashSet<>();

      try {
         boolean ops = (Boolean)mc.options.operatorItemsTab().get() && mc.player.canUseGameMasterBlocks();
         if (CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), ops, access)) {
            refreshCreativeSearch(mc, access);
         }

         for (ItemStack s : CreativeModeTabs.searchTab().getDisplayItems()) {
            if (!s.isEmpty()) {
               ItemStack c = s.copyWithCount(1);
               list.add(c);
               seen.add(c.getItem());
            }
         }
      } catch (Throwable var8) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read creative tabs, falling back to registry order", var8);
      }

      for (Item item : BuiltInRegistries.ITEM) {
         if (item != Items.AIR && !seen.contains(item) && item.isEnabled(mc.level.enabledFeatures())) {
            list.add(new ItemStack(item));
         }
      }

      return dedupe(list);
   }

   private static List<ItemStack> dedupe(List<ItemStack> in) {
      List<ItemStack> out = new ArrayList<>(in.size());
      Set<Object> keys = new HashSet<>();

      for (ItemStack s : in) {
         if (keys.add(new IndexManager.StackKey(s))) {
            out.add(s);
         }
      }

      return out;
   }

   private static final class Build {
      final int gen;
      final long t0;
      final boolean sample;
      final RecipeManager recipes;
      final RegistryAccess access;
      final List<ITeiPlugin> plugins;
      @Nullable
      List<ItemStack> collected;
      int plugin;
      boolean prepared;
      long pluginNs;
      boolean waitItems;
      long waitSince;

      Build(int gen, long t0, boolean sample, RecipeManager recipes, RegistryAccess access, List<ITeiPlugin> plugins) {
         this.gen = gen;
         this.t0 = t0;
         this.sample = sample;
         this.recipes = recipes;
         this.access = access;
         this.plugins = plugins;
      }
   }

   private static record StackKey(ItemStack stack) {
      @Override
      public boolean equals(Object o) {
         if (o instanceof IndexManager.StackKey k && dev.lorp.tei.core.StackIdentity.same(this.stack, k.stack)) {
            return true;
         }

         return false;
      }

      @Override
      public int hashCode() {
         return dev.lorp.tei.core.StackIdentity.hash(this.stack);
      }
   }
}
