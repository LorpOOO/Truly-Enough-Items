package dev.lorp.tei.client;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.IndexTimings;
import dev.lorp.tei.core.RecipeIndex;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

public final class TeiBenchmark {
   public static final boolean ENABLED = Boolean.getBoolean("tei.benchmark");
   private static final String[] QUERIES = new String[]{
      "a", "iron", "diamond", "ingot", "electric_macerator", "@mekanism", "#c:ingots", "$energy", "-a", "iron|gold"
   };
   private static final int REBUILDS = 3;
   private static final int SEARCH_RUNS = 20;
   private static final int FRAMES = 300;
   private static final List<String> report = new ArrayList<>();
   private static int phase;
   private static int wait;
   private static int rebuilds;
   private static int shotIndex;
   private static boolean shotPending;
   @Nullable
   private static final String SEARCH = System.getProperty("tei.benchmark.search");
   private static int searchShot;
   @Nullable
   private static final String USE = System.getProperty("tei.benchmark.use");
   private static int useShot;
   private static List<TeiCategory> shotCats;
   private static final List<String> SHOTS = List.of(System.getProperty("tei.benchmark.shots", "").split(",")).stream().filter(s -> !s.isBlank()).toList();
   private static long coldSinceDirty;
   private static long coldMain;
   private static long coldBuild;
   private static long coldCollect;
   private static long coldMaxSlice;
   private static String coldStep = "";
   private static final List<String> warmSteps = new java.util.ArrayList<>();
   private static long coldItemList;
   private static int coldSlices;
   private static final List<long[]> warmSlices = new ArrayList<>();
   private static final Map<String, Long> coldPrepare = new HashMap<>();
   private static final Map<String, Long> coldRegister = new HashMap<>();
   private static final List<Long> warm = new ArrayList<>();
   private static String frameLabel;
   private static final List<Long> screenNs = new ArrayList<>();
   private static final List<Long> overlayNs = new ArrayList<>();
   private static final List<Long> frameNs = new ArrayList<>();
   private static long preAt;
   private static long lastFrameAt;
   private static int savedFps;
   private static boolean savedVsync;
   private static final Map<String, Integer> FRAME_SAMPLES = new ConcurrentHashMap<>();

   private TeiBenchmark() {
   }

   public static void onRenderPre() {
      if (frameLabel != null) {
         preAt = System.nanoTime();
      }
   }

   public static void onRenderPost() {
      if (frameLabel != null && preAt != 0L) {
         long now = System.nanoTime();
         screenNs.add(now - preAt);
         if (lastFrameAt != 0L) {
            frameNs.add(now - lastFrameAt);
         }

         lastFrameAt = now;
      }
   }

   public static void overlaySampling(boolean on) {
      if (frameLabel != null) {
         IndexTimings.sampleActive = on;
      }
   }

   public static void overlay(long ns) {
      if (frameLabel != null) {
         overlayNs.add(ns);
      }
   }

   public static void tick() {
      if (ENABLED) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            if (wait > 0) {
               wait--;
            } else {
               try {
                  step(mc);
               } catch (Throwable var2) {
                  TrulyEnoughItems.LOGGER.error("[TEI] benchmark step {} failed", phase, var2);
                  phase = 100;
               }
            }
         }
      }
   }

   private static void step(Minecraft mc) {
      switch (phase) {
         case 0:
            if (IndexManager.isBuilding() || IndexManager.get().displays().isEmpty()) {
               return;
            }

            coldSinceDirty = IndexTimings.sinceDirtyNs;
            coldMain = IndexTimings.mainThreadNs;
            coldBuild = IndexTimings.buildNs;
            coldCollect = IndexTimings.collectItemsNs;
            coldMaxSlice = IndexTimings.maxSliceNs;
            coldStep = stepText();
            coldSlices = IndexTimings.slices;
            coldItemList = IndexTimings.itemListNs;
            coldPrepare.putAll(IndexTimings.PREPARE_NS);
            coldRegister.putAll(IndexTimings.REGISTER_NS);
            savedFps = (Integer)mc.options.framerateLimit().get();
            savedVsync = (Boolean)mc.options.enableVsync().get();
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            mc.getWindow().updateVsync(false);
            wait = 60;
            phase = 1;
            break;
         case 1:
            if (rebuilds > 0) {
               // Dirty but not started yet counts as busy: builds start after a short settle delay.
               if (IndexManager.isBuilding() || IndexManager.isDirty() || IndexManager.get().displays().isEmpty()) {
                  return;
               }

               warm.add(IndexTimings.sinceDirtyNs);
               warmSlices.add(new long[]{IndexTimings.mainThreadNs, IndexTimings.maxSliceNs, (long)IndexTimings.slices});
               warmSteps.add(stepText());
            }

            if (rebuilds++ < 3) {
               IndexManager.markDirty();
               wait = 5;
               return;
            }

            phase = 50;
            break;
         case 50:
         case 51:
         case 52:
            reloadStep(mc);
            break;
         case 2:
            searches();
            lookups();
            phase = 3;
            break;
         case 3:
            mc.setScreen(new InventoryScreen(mc.player));
            startFrames("Inventory + item list");
            phase = 4;
            break;
         case 4:
            if (!framesDone()) {
               return;
            }

            RecipeScreen.open(new ItemStack(Items.IRON_INGOT), true);
            startFrames("Recipe screen: uses of iron ingot");
            phase = 5;
            break;
         case 5:
            if (!framesDone()) {
               return;
            }

            RecipeScreen.open(new ItemStack(Items.PISTON), false);
            startFrames("Recipe screen: piston recipes");
            phase = 6;
            break;
         case 6:
            if (!framesDone()) {
               return;
            }

            mc.setScreen(null);
            memory();
            phase = 7;
            break;
         case 7:
            if (SEARCH != null && searchShot < 2) {
               if (searchShot == 0) {
                  mc.setScreen(new InventoryScreen(mc.player));
                  ItemListOverlay.INSTANCE.setSearchText(SEARCH);
                  wait = 40;
                  searchShot = 1;
                  return;
               }

               Screenshot.grab(mc.gameDirectory, "tei-shot-search.png", mc.getMainRenderTarget(), msg -> {
               });
               ItemListOverlay.INSTANCE.setSearchText("");
               mc.setScreen(null);
               searchShot = 2;
               return;
            }

            if (USE != null && useShot < 3) {
               if (useShot == 0) {
                  Item item = (Item)BuiltInRegistries.ITEM.get(ResourceLocation.parse(USE));
                  IntegratedServer server = mc.getSingleplayerServer();
                  if (server != null) {
                     server.execute(() -> {
                        ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                        if (sp != null) {
                           sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                        }
                     });
                  }

                  wait = 20;
                  useShot = 1;
                  return;
               }

               if (useShot == 1) {
                  mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                  wait = 60;
                  useShot = 2;
                  return;
               }

               TrulyEnoughItems.LOGGER.info("[TEI] benchmark use screen: {}", mc.screen == null ? "none" : mc.screen.getClass().getName());
               TrulyEnoughItems.LOGGER.info("[TEI] benchmark use layout: {}", ItemListOverlay.INSTANCE.debugLayout());
               Screenshot.grab(mc.gameDirectory, "tei-shot-use.png", mc.getMainRenderTarget(), msg -> {
               });
               mc.setScreen(null);
               useShot = 3;
               return;
            }

            if (shotCats == null) {
               shotCats = IndexManager.get()
                  .categories()
                  .stream()
                  .filter(c -> SHOTS.contains(c.id().getPath()) || SHOTS.contains(c.id().getNamespace()))
                  .toList();
            }

            if (shotIndex >= shotCats.size()) {
               mc.setScreen(null);
               phase = 100;
               return;
            }

            if (!shotPending) {
               TeiCategory cat = shotCats.get(shotIndex);
               if (!RecipeScreen.openCategory(cat)) {
                  shotIndex++;
                  return;
               }

               wait = 40;
               shotPending = true;
               return;
            }

            shotPending = false;
            Screenshot.grab(
               mc.gameDirectory,
               "tei-shot-" + shotCats.get(shotIndex).id().toString().replace(':', '_').replace('/', '_') + ".png",
               mc.getMainRenderTarget(),
               msg -> {
               }
            );
            shotIndex++;
            break;
         case 100:
            finish(mc);
            phase = 101;
      }
   }

   private static final List<long[]> RELOAD_GAPS = new ArrayList<>();
   private static boolean reloadWatch;
   private static long reloadFrameAt;
   private static long reloadStart;
   private static int reloadRuns;
   private static int reloadQuietTicks;
   private static boolean reloadSawWork;
   private static final List<String> reloadReport = new ArrayList<>();

   public static void onFrameStart() {
      if (reloadWatch) {
         long now = System.nanoTime();
         if (reloadFrameAt != 0L) {
            RELOAD_GAPS.add(new long[]{now - reloadFrameAt, now - reloadStart});
         }

         reloadFrameAt = now;
      }
   }

   private static void reloadStep(Minecraft mc) {
      IntegratedServer server = mc.getSingleplayerServer();
      if (server == null) {
         reloadReport.add("(no integrated server: reload skipped)");
         phase = 2;
         return;
      }

      if (phase == 50) {
         mc.setScreen(new InventoryScreen(mc.player));
         RELOAD_GAPS.clear();
         reloadFrameAt = 0L;
         reloadStart = System.nanoTime();
         reloadWatch = true;
         reloadQuietTicks = 0;
         reloadSawWork = false;
         server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload"));
         phase = 51;
         return;
      }

      boolean busy = IndexManager.isBuilding() || IndexManager.isDirty();
      reloadSawWork |= busy;
      if (busy || !reloadSawWork) {
         reloadQuietTicks = 0;
         if (System.nanoTime() - reloadStart < 60_000_000_000L) {
            return;
         }
      } else if (++reloadQuietTicks < 40) {
         return;
      }

      reloadWatch = false;
      long total = System.nanoTime() - reloadStart;
      List<long[]> gaps = new ArrayList<>(RELOAD_GAPS);
      gaps.sort((a, b) -> Long.compare(b[0], a[0]));
      int over50 = 0;
      int over100 = 0;
      long sum = 0L;

      for (long[] g : gaps) {
         sum += g[0];
         if (g[0] > 50_000_000L) {
            over50++;
         }

         if (g[0] > 100_000_000L) {
            over100++;
         }
      }

      reloadRuns++;
      reloadReport.add(
         String.format(
            Locale.ROOT,
            "reload %d: %.0f ms watched, %d frames (avg %.1f ms), %d frames over 50 ms, %d over 100 ms; TEI main thread %.0f ms in %d slices, largest %.1f ms",
            reloadRuns,
            ms(total),
            gaps.size(),
            gaps.isEmpty() ? 0.0 : ms(sum / gaps.size()),
            over50,
            over100,
            ms(IndexTimings.mainThreadNs),
            IndexTimings.slices,
            ms(IndexTimings.maxSliceNs)
         )
      );
      StringBuilder worst = new StringBuilder("  longest frames (ms @ ms after /reload):");

      for (int i = 0; i < Math.min(8, gaps.size()); i++) {
         worst.append(String.format(Locale.ROOT, " %.0f@%.0f", ms(gaps.get(i)[0]), ms(gaps.get(i)[1])));
      }

      reloadReport.add(worst.toString());
      reloadReport.add("  longest TEI step: " + stepText());
      TrulyEnoughItems.LOGGER.info("[TEI-BENCH] {}", reloadReport.get(reloadReport.size() - 3));
      if (reloadRuns < 3) {
         wait = 40;
         phase = 50;
      } else {
         mc.setScreen(null);
         wait = 20;
         phase = 2;
      }
   }

   private static void searches() {
      RecipeIndex index = IndexManager.get();
      report.add("");
      report.add("== Search (" + index.itemList().size() + " list entries, 20 runs each) ==");
      report.add(String.format(Locale.ROOT, "%-22s %8s %8s %8s %7s", "query", "first ms", "avg ms", "min ms", "hits"));

      for (String q : QUERIES) {
         long first = 0L;
         long total = 0L;
         long min = Long.MAX_VALUE;
         int hits = 0;

         for (int r = 0; r < 20; r++) {
            long s = System.nanoTime();
            hits = index.search().query(q).length;
            long d = System.nanoTime() - s;
            if (r == 0) {
               first = d;
            } else {
               total += d;
               min = Math.min(min, d);
            }
         }

         report.add(String.format(Locale.ROOT, "%-22s %8.2f %8.2f %8.2f %7d", q, ms(first), ms(total / 19L), ms(min), hits));
      }
   }

   private static void lookups() {
      RecipeIndex index = IndexManager.get();
      List<ItemStack> items = index.itemList();
      int step = Math.max(1, items.size() / 1000);
      int n = 0;
      long rec = 0L;
      long use = 0L;
      long maxRec = 0L;
      long maxUse = 0L;
      int recHits = 0;
      int useHits = 0;

      for (int i = 0; i < items.size(); i += step) {
         ItemStack st = items.get(i);
         long s = System.nanoTime();
         List<TeiDisplay> r = index.recipesFor(st);
         long a = System.nanoTime();
         List<TeiDisplay> u = index.usesOf(st);
         long b = System.nanoTime();
         rec += a - s;
         use += b - a;
         maxRec = Math.max(maxRec, a - s);
         maxUse = Math.max(maxUse, b - a);
         recHits += r.size();
         useHits += u.size();
         n++;
      }

      report.add("");
      report.add("== Lookups (" + n + " list entries) ==");
      report.add(String.format(Locale.ROOT, "recipes: avg %.1f us, max %.2f ms, %d displays total", (double)rec / 1000.0 / (double)n, ms(maxRec), recHits));
      report.add(String.format(Locale.ROOT, "uses:    avg %.1f us, max %.2f ms, %d displays total", (double)use / 1000.0 / (double)n, ms(maxUse), useHits));
   }

   private static long framesStartedAt;

   private static void startFrames(String label) {
      screenNs.clear();
      overlayNs.clear();
      frameNs.clear();
      preAt = 0L;
      lastFrameAt = 0L;
      frameLabel = label;
      framesStartedAt = System.nanoTime();
      wait = 20;
      FRAME_SAMPLES.clear();
      IndexTimings.sink = FRAME_SAMPLES;
      IndexTimings.startSampling(Thread.currentThread());
   }

   private static boolean framesDone() {
      if (frameNs.size() < 300) {
         if (framesStartedAt != 0L && System.nanoTime() - framesStartedAt > 60_000_000_000L) {
            // No screen frames reached the benchmark in 60 s (screen closed, or no render hook): note it and go on, so the
            // run still ends with a report instead of waiting forever.
            report.add("");
            report.add("== Frames: " + frameLabel + ": only " + frameNs.size() + " frames in 60 s, skipped ==");
            IndexTimings.stopSampling();
            IndexTimings.sink = IndexTimings.SAMPLES;
            frameLabel = null;
            return true;
         }

         return false;
      } else {
         report.add("");
         report.add("== Frames: " + frameLabel + " (" + frameNs.size() + " frames, FPS unlimited) ==");
         report.add(stat("whole frame", frameNs));
         report.add(stat("screen render (vanilla + TEI)", screenNs));
         if (!overlayNs.isEmpty()) {
            report.add(stat("TEI item list overlay", overlayNs));
         }

         report.add("  item list overlay samples (top frames, ~1 ms each):");
         FRAME_SAMPLES.entrySet()
            .stream()
            .sorted(Entry.<String, Integer>comparingByValue().reversed())
            .limit(25L)
            .forEach(e -> report.add(String.format(Locale.ROOT, "    %6d  %s", e.getValue(), e.getKey())));
         IndexTimings.stopSampling();
         IndexTimings.sink = IndexTimings.SAMPLES;
         frameLabel = null;
         return true;
      }
   }

   private static String stat(String label, List<Long> ns) {
      List<Long> s = new ArrayList<>(ns.subList(Math.min(10, ns.size() / 10), ns.size()));
      s.sort(Comparator.naturalOrder());
      double avg = s.stream().mapToLong(Long::longValue).average().orElse(0.0);
      long p50 = s.get(s.size() / 2);
      long p95 = s.get(Math.min(s.size() - 1, s.size() * 95 / 100));
      long max = s.getLast();
      return String.format(
         Locale.ROOT,
         "%-32s avg %6.3f ms  p50 %6.3f  p95 %6.3f  max %6.3f%s",
         label,
         avg / 1000000.0,
         ms(p50),
         ms(p95),
         ms(max),
         label.equals("whole frame") ? String.format(Locale.ROOT, "  (~%.0f FPS)", 1.0E9 / avg) : ""
      );
   }

   private static void memory() {
      Runtime rt = Runtime.getRuntime();
      System.gc();
      long used = rt.totalMemory() - rt.freeMemory();
      report.add("");
      report.add(String.format(Locale.ROOT, "== Memory == heap used after GC: %d MB of %d MB max", used >> 20, rt.maxMemory() >> 20));
   }

   private static void finish(Minecraft mc) {
      RecipeIndex index = IndexManager.get();
      List<String> head = new ArrayList<>();
      head.add("TEI benchmark  " + LocalDateTime.now().withNano(0));
      head.add(
         String.format(
            Locale.ROOT, "Index: %d displays, %d categories, %d list entries", index.displays().size(), index.categories().size(), index.itemList().size()
         )
      );
      head.add("");
      head.add("== Index build (first, cold) ==");
      head.add(
         String.format(
            Locale.ROOT,
            "total until swap %.0f ms  (main thread %.0f ms, of which item collection %.0f ms; background build %.0f ms)",
            ms(coldSinceDirty),
            ms(coldMain),
            ms(coldCollect),
            ms(coldBuild)
         )
      );
      head.add(
         String.format(
            Locale.ROOT, "main thread in %d slices, largest slice %.1f ms; item list visible after %.0f ms", coldSlices, ms(coldMaxSlice), ms(coldItemList)
         )
      );
      head.add("longest single step: " + coldStep);
      head.add("main-thread prepare per plugin:");
      top(head, coldPrepare);
      head.add("register per plugin (parallel, wall time each):");
      top(head, coldRegister);
      head.add("");
      head.add("== Index rebuilds (warm) ==");

      for (int i = 0; i < warm.size(); i++) {
         long[] sl = i < warmSlices.size() ? warmSlices.get(i) : new long[3];
         head.add(
            String.format(
               Locale.ROOT,
               "rebuild %d: %.0f ms  (main thread %.0f ms in %d slices, largest slice %.1f ms)",
               i + 1,
               ms(warm.get(i)),
               ms(sl[0]),
               sl[2],
               ms(sl[1])
            )
         );
         if (i < warmSteps.size()) {
            head.add("  longest single step: " + warmSteps.get(i));
         }
      }

      head.add("");
      head.add("== Server /reload (inventory open, item list shown) ==");
      head.addAll(reloadReport);
      head.add("");
      head.add("last warm prepare per plugin:");
      top(head, IndexTimings.PREPARE_NS);
      head.add("last warm register per plugin:");
      top(head, IndexTimings.REGISTER_NS);
      Map<String, Integer> perNs = new HashMap<>();

      for (TeiDisplay d : index.displays()) {
         perNs.merge(d.category().id().getNamespace(), 1, Integer::sum);
      }

      head.add("displays per category namespace:");
      perNs.entrySet()
         .stream()
         .sorted(Entry.<String, Integer>comparingByValue().reversed())
         .limit(15L)
         .forEach(ex -> head.add(String.format(Locale.ROOT, "  %-28s %6d", ex.getKey(), ex.getValue())));
      head.add("main-thread samples during the first build (top frames outside the JDK, 1 sample ~1 ms):");
      IndexTimings.SAMPLES
         .entrySet()
         .stream()
         .sorted(Entry.<String, Integer>comparingByValue().reversed())
         .limit(40L)
         .forEach(ex -> head.add(String.format(Locale.ROOT, "  %6d  %s", ex.getValue(), ex.getKey())));
      head.addAll(report);
      Path file = mc.gameDirectory.toPath().resolve("tei-benchmark.txt");

      try {
         Files.write(file, head, StandardCharsets.UTF_8);
      } catch (Exception var7) {
         TrulyEnoughItems.LOGGER.warn("[TEI] could not write benchmark", var7);
      }

      for (String l : head) {
         TrulyEnoughItems.LOGGER.info("[TEI-BENCH] {}", l);
      }

      mc.options.framerateLimit().set(savedFps);
      mc.options.enableVsync().set(savedVsync);
      mc.getWindow().updateVsync(savedVsync);
      mc.setScreen(null);
      TrulyEnoughItems.LOGGER.info("[TEI-BENCH] done, report written to {}", file);
   }

   private static void top(List<String> out, Map<String, Long> m) {
      m.entrySet()
         .stream()
         .sorted(Entry.<String, Long>comparingByValue().reversed())
         .limit(40L)
         .forEach(e -> out.add(String.format(Locale.ROOT, "  %-28s %8.1f ms", e.getKey(), ms(e.getValue()))));
   }

   private static double ms(long ns) {
      return (double)ns / 1000000.0;
   }

   private static String stepText() {
      return String.format(Locale.ROOT, "%.1f ms in %s", ms(IndexTimings.maxStepNs), IndexTimings.maxStepAt);
   }
}
