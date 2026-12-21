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
   private static int failedBuilds;
   @Nullable
   private static IndexManager.Build pending;
   @Nullable
   private static CompletableFuture<?> background;
   private static long lastSliceAt;
   private static volatile boolean itemsOnly;
   private static int itemsOnlyGen = -1;
   static final boolean JOIN_LOADING = false;
   private static final long LOADING_SLICE_NS = 150000000L;
   private static final long JOIN_HOLD_LIMIT_NS = 90000000000L;
   private static final long RECIPE_WAIT_LIMIT_NS = 10000000000L;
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

   public static boolean isDirty() {
      return dirty;
   }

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

   private static volatile long dirtyAt;
   private static final long SETTLE_NS = 750000000L;

   public static volatile java.util.function.BooleanSupplier waitForData = () -> false;

   public static void markDirty() {
      if (!dirty) {
         dirtyReason = caller();
      }

      // A build that started without a usable index on screen (join, or the old one let go) is about to be replaced by the
      // build this data asks for: start over now instead of finishing it first (one build instead of two after /reload).
      if ((pending != null || building) && !hasFullIndex() && restarts < 2 && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
         cancelBuild("new " + (dirtyReason.isEmpty() ? "data" : dirtyReason) + " data");
      }

      dirty = true;
      dirtyAt = System.nanoTime();
   }

   /** What first asked for the next build, for the build log line (e.g. "LootData", "recipes", "join"). */
   private static volatile String dirtyReason = "";
   private static int buildCount;

   private static String caller() {
      try {
         return StackWalker.getInstance()
            .walk(st -> st.map(f -> f.getClassName())
               .filter(c -> !c.equals(IndexManager.class.getName()) && !c.startsWith("java."))
               .findFirst()
               .map(c -> c.substring(c.lastIndexOf('.') + 1))
               .orElse("?"));
      } catch (Throwable t) {
         return "?";
      }
   }

   /**
    * Marks the index dirty for data that plugins read during prepare or register, unless the pending build has not prepared
    * any plugin yet: that build will read the new data itself, so a second full rebuild is not needed. Main thread only.
    */
   public static void markDirtyUnlessUnprepared() {
      IndexManager.Build b = pending;
      if (b == null || b.plugin > 0 || b.prepared) {
         markDirty();
      }
   }

   public static void onJoin() {
      dirtyReason = "join";
      dirty = true;
      dirtyAt = System.nanoTime();
      if (!JOIN_LOADING) {
         return;
      }

      joinHold = true;
      joinedAt = System.nanoTime();
      recipesSinceJoin = false;
   }

   // ---- recipe syncs and the memory a rebuild needs
   // Recipes the current index was built from, and those the running build started from (0 = unknown).
   private static long builtStamp;
   private static long buildingStamp;
   private static int restarts;
   private static final boolean RELEASE_ALWAYS = Boolean.getBoolean("tei.releaseOnRebuild");
   /** Share of max heap that heap in use plus a second index may reach before the old index is let go for a rebuild. */
   private static final double REBUILD_HEAP_LIMIT = rebuildHeapLimit();

   /**
    * A fingerprint of the client's recipes: their network encoding, hashed. A server that sends the same recipes again
    * (some do, right after join) then costs no rebuild.
    */
   static long recipeStamp(Minecraft mc) {
      try {
         if (mc.level == null) {
            return 0L;
         }

         net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(
            io.netty.buffer.Unpooled.buffer(1 << 16), mc.level.registryAccess()
         );
         java.util.zip.CRC32C crc = new java.util.zip.CRC32C();
         long n = 0L;
         try {
            for (net.minecraft.world.item.crafting.RecipeHolder<?> h : mc.level.getRecipeManager().getRecipes()) {
               net.minecraft.world.item.crafting.RecipeHolder.STREAM_CODEC.encode(buf, h);
               n++;
               if (buf.readableBytes() > 1 << 15) {
                  crc.update(buf.nioBuffer());
                  buf.clear();
               }
            }

            crc.update(buf.nioBuffer());
         } finally {
            buf.release();
         }

         return n << 32 ^ crc.getValue() | 1L;
      } catch (Throwable t) {
         return System.nanoTime() | 1L;
      }
   }

   private static boolean hasFullIndex() {
      return current != RecipeIndex.EMPTY && !itemsOnly && !current.displays().isEmpty();
   }

   private static void cancelBuild(String why) {
      IndexManager.Build b = pending;
      GENERATION.incrementAndGet();
      pending = null;
      building = false;
      restarts++;
      if (b != null && b.sample) {
         IndexTimings.stopSampling();
      }

      TrulyEnoughItems.LOGGER.info("[TEI] Index build {} stopped: {}; it starts again", buildCount, why);
   }

   /** Heap in use without the young generation's eden (mostly garbage that the next young GC frees). */
   private static long heapInUse() {
      long used = 0L;
      boolean any = false;

      try {
         for (java.lang.management.MemoryPoolMXBean p : java.lang.management.ManagementFactory.getMemoryPoolMXBeans()) {
            if (p.getType() == java.lang.management.MemoryType.HEAP && !p.getName().contains("Eden")) {
               used += p.getUsage().getUsed();
               any = true;
            }
         }
      } catch (Throwable ignored) {
      }

      Runtime rt = Runtime.getRuntime();
      return any ? used : rt.totalMemory() - rt.freeMemory();
   }

   /**
    * Lets the current index go before a rebuild when the heap could not hold it and the new one together: the item list
    * stays, recipes come back with the new index. Without this a 4 GB client froze in back-to-back full GCs on the second
    * build after join.
    */
   private static double rebuildHeapLimit() {
      try {
         double v = Double.parseDouble(System.getProperty("tei.rebuildHeapLimit", "0.75"));
         return v > 0.1 && v <= 1.0 ? v : 0.75;
      } catch (NumberFormatException e) {
         return 0.75;
      }
   }

   private static void releaseForRebuild() {
      if (!hasFullIndex()) {
         return;
      }

      RecipeIndex old = current;
      long max = Runtime.getRuntime().maxMemory();
      long used = heapInUse();
      // About 3x what one index keeps (5-6 KB a display on FallenEden TEST): the new index, the garbage its build makes, and room
      // for G1 to evacuate. Past ~85% live heap the client falls into back-to-back full GCs, so keep the old index only if the
      // heap stays under 75% of max with the new one built next to it.
      long need = Math.max(1024L << 20, old.displays().size() * 16000L);
      long limit = (long)(max * REBUILD_HEAP_LIMIT);
      if (RELEASE_ALWAYS || used + need > limit) {
         current = old.withoutRecipes();
         itemsOnly = true;
         itemsOnlyGen = GENERATION.get() + 1;

         for (ITeiPlugin p : PluginManager.plugins()) {
            try {
               p.releaseDisplays();
            } catch (Throwable t) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Plugin {} failed to release its displays", p.id(), t);
            }
         }

         TrulyEnoughItems.LOGGER.info(
            "[TEI] {} MB of {} MB heap in use: the recipe index is let go while it rebuilds (keeping it needs about {} MB more, over the {} MB limit)",
            used >> 20, max >> 20, need >> 20, limit >> 20
         );
         fireSwap();
      }
   }

   public static void onRecipes() {
      Minecraft mc = Minecraft.getInstance();
      boolean inBuild = pending != null || building;
      if (inBuild || hasFullIndex()) {
         long t = System.nanoTime();
         long stamp = recipeStamp(mc);
         long ms = (System.nanoTime() - t) / 1000000L;
         if (stamp == (inBuild ? buildingStamp : builtStamp)) {
            TrulyEnoughItems.LOGGER.info("[TEI] Recipe sync with the same recipes as the {}: no rebuild ({} ms to compare)", inBuild ? "build in progress" : "index", ms);
            return;
         }

         if (inBuild && !hasFullIndex() && restarts < 2) {
            // Nothing usable is shown yet: finishing this build would only show recipes that are about to be replaced.
            cancelBuild("the server sent changed recipes");
         }
      }

      if (!dirty) {
         dirtyReason = "recipes";
      }

      dirty = true;
      dirtyAt = System.nanoTime();
      recipesSinceJoin = true;
      if (joinHold) {
         tick();
      }
   }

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
      failedBuilds = 0;
      joinHold = false;
      recipesSinceJoin = false;
      builtStamp = 0L;
      buildingStamp = 0L;
      restarts = 0;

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
         if (joinHold && !recipesSinceJoin && System.nanoTime() - joinedAt < RECIPE_WAIT_LIMIT_NS) {
            return;
         }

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
            releaseForRebuild();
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
      TrulyEnoughItems.LOGGER.info("[TEI] Index build {} started (requested by {})", ++buildCount, dirtyReason.isEmpty() ? "?" : dirtyReason);
      dirtyReason = "";
      buildingStamp = recipeStamp(mc);
      pending = new IndexManager.Build(gen, t0, sample, mc.level.getRecipeManager(), mc.level.registryAccess(), enabledPlugins());
      pending.stamp = buildingStamp;
   }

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
                  if (failedBuilds++ < 1) {
                     TrulyEnoughItems.LOGGER.warn("[TEI] Retrying the index preparation once");
                     dirty = true;
                     dirtyAt = System.nanoTime();
                  }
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
      long stamp = b.stamp;
      long buildStart = System.nanoTime();
      java.util.function.Predicate<dev.lorp.tei.api.TeiDisplay> removed = RecipeIndex.removalFilter;
      CompletableFuture<?> f = CompletableFuture.<RecipeIndex>supplyAsync(
            () -> RecipeIndex.build(plugins, recipes, access, items, removed, () -> gen != GENERATION.get()), POOL
         )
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
                        index.search().adoptTooltips(current.search());
                     }

                     current = index;
                     itemsOnly = false;
                     joinHold = false;
                     failedBuilds = 0;
                     restarts = 0;
                     builtStamp = stamp;
                     logSummary(index);

                     if (IndexTimings.itemListNs == 0L) {
                        IndexTimings.itemListNs = IndexTimings.sinceDirtyNs;
                     }

                     fireSwap();
                  }
               }
            }));
      // Not f itself: a finished future keeps its result, and that would keep this index alive after the next swap.
      background = f.handle((r, e) -> null);
   }

   private static void refreshCreativeSearch(Minecraft mc, RegistryAccess access) {
      try {
         ClientPacketListener conn = mc.getConnection();
         if (conn != null) {
            SessionSearchTrees trees = conn.searchTrees();

            for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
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
      long stamp;

      Build(int gen, long t0, boolean sample, RecipeManager recipes, RegistryAccess access, List<ITeiPlugin> plugins) {
         this.gen = gen;
         this.t0 = t0;
         this.sample = sample;
         this.recipes = recipes;
         this.access = access;
         this.plugins = plugins;
      }
   }

   private static void logSummary(RecipeIndex index) {
      try {
         int slots = 0;
         long refs = 0L;
         for (dev.lorp.tei.api.TeiDisplay d : index.displays()) {
            for (dev.lorp.tei.api.TeiSlot s : d.slots()) {
               slots++;
               refs += s.stacks().size();
            }
         }

         Runtime rt = Runtime.getRuntime();
         TrulyEnoughItems.LOGGER.info(
            "[TEI] Index ready in {} ms: {} displays, {} slots ({} stack refs, {} distinct shared stacks, {} distinct lists); heap in use {} MB of {} MB",
            new Object[]{IndexTimings.sinceDirtyNs / 1000000L, index.displays().size(), slots, refs, StackPool.size(), StackPool.lists(), heapInUse() >> 20,
            rt.maxMemory() >> 20}
         );
      } catch (Throwable ignored) {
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
