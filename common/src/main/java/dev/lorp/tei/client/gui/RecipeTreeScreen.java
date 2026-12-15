package dev.lorp.tei.client.gui;

import dev.lorp.tei.api.CategoryIcons;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.DefaultRecipes;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.TeiKeys;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.core.RecipeTree;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import dev.lorp.tei.core.TreeKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class RecipeTreeScreen extends Screen {
   // Translatable components resolve against the current language at draw time, so sharing them is invisible.
   private static final Component TOTAL_COST = Component.translatable("tei.tree.total_cost");
   private static final Component LEFTOVERS = Component.translatable("tei.tree.leftovers");
   private static final Component AUTO_SHORT = Component.translatable("tei.tree.auto_short");
   private static final Component AUTO_EDITED = Component.translatable("tei.tree.auto_edited");
   private static final Component WELCOME = Component.translatable("tei.tree.welcome");
   private static final Component NO_TREE = Component.translatable("tei.tree.no_tree");
   private static final int NODE_HORIZONTAL_SPACING = 8;
   private static final int NODE_VERTICAL_SPACING = 20;
   private static final int COST_HORIZONTAL_SPACING = 8;
   private static final int MAX_DEPTH = 16;
   private static final int MAX_NODES = 1500;
   private static final int AUTO_W = 90;
   @Nullable
   private static TeiDisplay goal;
   private static ItemStack goalStack = ItemStack.EMPTY;
   private static long batches = 1L;
   private static int zoom = 0;
   private static boolean autoResolve = false;
   private static boolean craftingMode = false;
   private static boolean loaded = false;
   private static int stateVersion = 0;
   private static final Set<String> FOLDED = new HashSet<>();
   private static final Map<Object, TeiDisplay> RESOLUTIONS = new HashMap<>();
   /** Recipes removed from Auto, per item: recipe ids, or the display itself when it has none (not saved then). */
   private static final Map<Object, Set<Object>> EXCLUDED = new HashMap<>();
   /** Items whose resolution was picked with Shift + wheel: those count as Auto edits, other picks do not. */
   private static final Set<Object> CYCLED = new HashSet<>();
   /** Which item a slot taking several (a tag) uses, keyed by those items in shown order; for every tree. */
   private static final Map<List<Object>, Object> TAG_PICKS = new HashMap<>();

   static {
      RecipeTree.slotPick = TAG_PICKS::get;
   }
   /** Rows shown at most (1 = only the goal); folding by level lowers it, like a fold on every node of a row. */
   private static int levelCap = Integer.MAX_VALUE;
   /** Recipes the tree can use per item, for Shift + wheel; dropped when the index or recipe visibility changes. */
   private static final Map<Object, List<TeiDisplay>> CANDIDATES = new HashMap<>();
   private static int candidatesVersion = -1;
   private final Screen parent;
   /** Shift + wheel picks waiting for the next frame's rebuild. */
   private boolean pendingRebuild;
   /** Until when the wheel keeps folding rows after it was turned over the level counter. */
   private long levelsWheelUntil;
   /** When to write tree.json after Shift + wheel picks (0 = nothing waiting). */
   private long saveAt;
   /** Item being cycled with Shift + wheel while Shift stays down. */
   @Nullable
   private Object cycleTarget;
   /** Tag slot being stepped with Alt + wheel while Alt stays down. */
   @Nullable
   private List<Object> pickTarget;
   @Nullable
   private RecipeTreeScreen.MNode root;
   private List<RecipeTreeScreen.Node> nodes = List.of();
   private final List<RecipeTreeScreen.CostEntry> costs = new ArrayList<>();
   private boolean hasLeftovers;
   /** Items some step keeps, marked in the cost rows' tooltips. */
   private final Set<Object> kept = new HashSet<>();
   private int nodeHeight;
   private int bx;
   private int by;
   private int bw;
   private int bh;
   private int ax;
   private int aw;
   private double offX;
   private double offY;
   private double scrollAcc;
   private int lastMouseX;
   private int lastMouseY;
   private boolean placed;
   private int lx;
   private int lw;
   /** Rows of the tree with every node open: the level counter reads visible rows out of these. */
   private int fullHeight;
   private int mx0;
   private int my0;
   /** Item last cycled with Shift + wheel: while shift stays down its tooltip shows the picked recipe, not the shift-click preview. */
   @Nullable
   private Object cycled;
   private final Map<RecipeTreeScreen.MNode, ProgressState> progress = new java.util.IdentityHashMap<>();

   public static void onIndexSwap() {
      RecipeIndex index = IndexManager.get();
      // The items-only index (and the empty one after logout) resolves no recipe ids: loading or saving against it
      // would restore nothing and then overwrite tree.json with an empty state.
      if (IndexManager.isItemsOnly() || index.displays().isEmpty()) {
         return;
      }

      if (!loaded) {
         loaded = true;
         load(index);
      }

      if (goal != null) {
         TeiDisplay now = goal.id() != null ? index.byRecipeId(goal.id()) : null;
         if (now == null) {
            goal = null;
            goalStack = ItemStack.EMPTY;
            clearGoalState();
            return;
         }

         goal = now;
      }

      Iterator<Entry<Object, TeiDisplay>> it = RESOLUTIONS.entrySet().iterator();

      while (it.hasNext()) {
         Entry<Object, TeiDisplay> e = it.next();
         TeiDisplay now = e.getValue().id() != null ? index.byRecipeId(e.getValue().id()) : null;
         if (now == null) {
            it.remove();
         } else {
            e.setValue(now);
         }
      }

      CYCLED.retainAll(RESOLUTIONS.keySet());
      // Displays without an id cannot be found again in the new index.
      EXCLUDED.values().forEach(set -> set.removeIf(k -> k instanceof TeiDisplay));
      EXCLUDED.values().removeIf(Set::isEmpty);
      CANDIDATES.clear();
      if (goal == null) {
         FOLDED.clear();
         levelCap = Integer.MAX_VALUE;
         craftingMode = false;
      }

      changed();
   }

   public static boolean craftingMode() {
      return craftingMode && goal != null;
   }

   public static void setCraftingMode(boolean on) {
      if (craftingMode != on) {
         craftingMode = on;
         changed();
      }
   }

   /** Bumped whenever the goal, resolutions, batches or mode change, so sidebar caches can follow. */
   public static int stateVersion() {
      return stateVersion;
   }

   private static void changed() {
      stateVersion++;
      save();
   }

   /** Per-goal state: folds, picks and Auto edits belong to the tree they were made in. */
   private static void clearGoalState() {
      FOLDED.clear();
      RESOLUTIONS.clear();
      EXCLUDED.clear();
      CYCLED.clear();
      levelCap = Integer.MAX_VALUE;
   }

   private static java.nio.file.Path file() {
      return dev.lorp.tei.platform.Services.PLATFORM.configDir().resolve("tei").resolve("tree.json");
   }

   private static void save() {
      if (!loaded) {
         return;
      }

      try {
         com.google.gson.JsonObject o = new com.google.gson.JsonObject();
         if (goal != null && goal.id() != null && !goalStack.isEmpty()) {
            o.addProperty("goal", goal.id().toString());
            o.addProperty("item", TreeKey.save(TreeKey.of(goalStack)));
            o.addProperty("batches", batches);
            o.addProperty("crafting", craftingMode);
         }

         o.addProperty("auto", autoResolve);
         com.google.gson.JsonObject res = new com.google.gson.JsonObject();
         RESOLUTIONS.forEach((item, d) -> {
            if (d.id() != null) {
               res.addProperty(TreeKey.save(item), d.id().toString());
            }
         });
         o.add("resolutions", res);
         com.google.gson.JsonObject ex = new com.google.gson.JsonObject();
         EXCLUDED.forEach((item, set) -> {
            com.google.gson.JsonArray ids = new com.google.gson.JsonArray();
            set.forEach(k -> {
               if (k instanceof net.minecraft.resources.ResourceLocation id) {
                  ids.add(id.toString());
               }
            });
            if (!ids.isEmpty()) {
               ex.add(TreeKey.save(item), ids);
            }
         });
         o.add("excluded", ex);
         com.google.gson.JsonArray cyc = new com.google.gson.JsonArray();
         CYCLED.forEach(item -> cyc.add(TreeKey.save(item)));
         o.add("cycled", cyc);
         com.google.gson.JsonArray picks = new com.google.gson.JsonArray();
         TAG_PICKS.forEach((alts, pick) -> {
            com.google.gson.JsonObject e = new com.google.gson.JsonObject();
            com.google.gson.JsonArray a = new com.google.gson.JsonArray();
            alts.forEach(k -> a.add(TreeKey.save(k)));
            e.add("items", a);
            e.addProperty("pick", TreeKey.save(pick));
            picks.add(e);
         });
         o.add("tagPicks", picks);
         dev.lorp.tei.client.ConfigIO.writeAtomic(file(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o));
      } catch (Exception e) {
         dev.lorp.tei.TrulyEnoughItems.LOGGER.warn("[TEI] Could not save recipe tree", e);
      }
   }

   private static void load(RecipeIndex index) {
      java.nio.file.Path f = file();
      if (!java.nio.file.Files.exists(f)) {
         return;
      }

      try {
         com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f)).getAsJsonObject();
         autoResolve = o.has("auto") && o.get("auto").getAsBoolean();
         if (o.has("resolutions")) {
            for (Entry<String, com.google.gson.JsonElement> e : o.getAsJsonObject("resolutions").entrySet()) {
               Object key = TreeKey.parse(e.getKey());
               net.minecraft.resources.ResourceLocation recipeId = net.minecraft.resources.ResourceLocation.tryParse(e.getValue().getAsString());
               if (key != null && recipeId != null) {
                  TeiDisplay d = index.byRecipeId(recipeId);
                  if (d != null) {
                     RESOLUTIONS.put(key, d);
                  }
               }
            }
         }

         if (o.has("excluded")) {
            for (Entry<String, com.google.gson.JsonElement> e : o.getAsJsonObject("excluded").entrySet()) {
               Object key = TreeKey.parse(e.getKey());
               if (key != null) {
                  for (com.google.gson.JsonElement id : e.getValue().getAsJsonArray()) {
                     net.minecraft.resources.ResourceLocation recipeId = net.minecraft.resources.ResourceLocation.tryParse(id.getAsString());
                     if (recipeId != null) {
                        EXCLUDED.computeIfAbsent(key, k -> new HashSet<>()).add(recipeId);
                     }
                  }
               }
            }
         }

         if (o.has("tagPicks")) {
            for (com.google.gson.JsonElement e : o.getAsJsonArray("tagPicks")) {
               com.google.gson.JsonObject po = e.getAsJsonObject();
               List<Object> alts = new ArrayList<>();
               for (com.google.gson.JsonElement a : po.getAsJsonArray("items")) {
                  Object k = TreeKey.parse(a.getAsString());
                  if (k == null) {
                     alts = null;
                     break;
                  }

                  alts.add(k);
               }

               Object pick = TreeKey.parse(po.get("pick").getAsString());
               if (alts != null && pick != null && alts.contains(pick)) {
                  TAG_PICKS.put(List.copyOf(alts), pick);
               }
            }
         }

         if (o.has("cycled")) {
            for (com.google.gson.JsonElement e : o.getAsJsonArray("cycled")) {
               Object key = TreeKey.parse(e.getAsString());
               if (key != null && RESOLUTIONS.containsKey(key)) {
                  CYCLED.add(key);
               }
            }
         }

         if (o.has("goal") && o.has("item")) {
            net.minecraft.resources.ResourceLocation recipeId = net.minecraft.resources.ResourceLocation.tryParse(o.get("goal").getAsString());
            Object key = TreeKey.parse(o.get("item").getAsString());
            TeiDisplay d = recipeId != null ? index.byRecipeId(recipeId) : null;
            if (d != null && key != null) {
               goal = d;
               goalStack = TreeKey.stack(key);
               batches = o.has("batches") ? Math.max(1L, o.get("batches").getAsLong()) : 1L;
               craftingMode = o.has("crafting") && o.get("crafting").getAsBoolean();
            }
         }
      } catch (Exception e) {
         dev.lorp.tei.TrulyEnoughItems.LOGGER.warn("[TEI] Could not read recipe tree from {}", f, e);
      }
   }

   public static void setResolution(Object item, @Nullable TeiDisplay recipe) {
      // A pick made outside Shift + wheel is the player's own choice, not an Auto edit.
      CYCLED.remove(item);
      putResolution(item, recipe);
   }

   private static void putResolution(Object item, @Nullable TeiDisplay recipe) {
      if (recipe == null) {
         RESOLUTIONS.remove(item);
      } else {
         RESOLUTIONS.put(item, recipe);
      }

      if (recipe != null && goal != null && item == TreeKey.of(goalStack)) {
         goal = recipe;
      }

      changed();
   }

   public static void setGoal(TeiDisplay display, ItemStack stack) {
      if (goal != display) {
         clearGoalState();
      }

      goal = display;
      goalStack = stack.copyWithCount(1);
      batches = 1L;
      changed();
   }

   public static boolean isGoal(TeiDisplay d) {
      return goal == d;
   }

   /** Auto has edits once a recipe was removed from it or picked with Shift + wheel. */
   private static boolean edited() {
      return !EXCLUDED.isEmpty() || !CYCLED.isEmpty();
   }

   private static Object exclusionKey(TeiDisplay d) {
      return d.id() != null ? d.id() : d;
   }

   private static void resetEdits() {
      for (Object item : CYCLED) {
         RESOLUTIONS.remove(item);
      }

      CYCLED.clear();
      EXCLUDED.clear();
      changed();
   }

   /** Recipes that make {@code item} and that the tree can use, in index order: what Shift + wheel steps through. */
   private static List<TeiDisplay> candidates(Object item) {
      int v = dev.lorp.tei.core.RecipeVisibility.version();
      if (v != candidatesVersion) {
         CANDIDATES.clear();
         candidatesVersion = v;
      }

      return CANDIDATES.computeIfAbsent(item, k -> {
         RecipeIndex index = IndexManager.get();
         List<TeiDisplay> out = new ArrayList<>();
         for (TeiDisplay d : index.recipesFor(TreeKey.stack(k))) {
            if (d.usableForRecipeTree() && index.isVisible(d) && !out.contains(d) && RecipeTree.planOf(k, d) != null) {
               out.add(d);
            }
         }

         return List.copyOf(out);
      });
   }

   /** The planner's pick for {@code item}, or the next usable recipe when the player removed it from Auto. */
   @Nullable
   private static RecipeTree.Plan autoPlan(RecipeTree tree, Object item, Set<Object> path) {
      RecipeTree.Plan p = tree.plan(item);
      Set<Object> ex = EXCLUDED.get(item);
      if (p == null || ex == null || !ex.contains(exclusionKey(p.display()))) {
         return p;
      }

      // Prefer a recipe that does not loop back up the tree, as the planner does; any left one beats none.
      RecipeTree.Plan fallback = null;
      for (TeiDisplay d : candidates(item)) {
         if (ex.contains(exclusionKey(d))) {
            continue;
         }

         RecipeTree.Plan c = RecipeTree.planOf(item, d);
         if (c == null) {
            continue;
         }

         boolean loops = false;
         for (RecipeTree.Part part : c.parts()) {
            if (path.contains(part.item())) {
               loops = true;
               break;
            }
         }

         if (!loops) {
            return c;
         }

         if (fallback == null) {
            fallback = c;
         }
      }

      return fallback;
   }

   public RecipeTreeScreen(Screen parent) {
      super(Component.translatable("tei.tree.title"));
      this.parent = parent;
   }

   protected void init() {
      if (!this.placed) {
         this.offY = goal != null ? (double)this.height / -3.0 : 0.0;
      }

      this.placed = true;
      this.rebuildTree();
   }

   private void rebuildTree() {
      this.root = null;
      if (goal != null && !goalStack.isEmpty()) {
         RecipeTree tree = IndexManager.get().tree();
         RecipeTree.Plan rootPlan = RecipeTree.planOf(TreeKey.of(goalStack), goal);
         if (rootPlan == null) {
            this.nodes = List.of();
         } else {
            this.root = buildRoot();
            this.relayout();
         }
      } else {
         this.nodes = List.of();
         this.costs.clear();
      }
   }

   @Nullable
   private static RecipeTreeScreen.MNode buildRoot() {
      if (goal == null || goalStack.isEmpty()) {
         return null;
      }

      RecipeTree.Plan rootPlan = RecipeTree.planOf(TreeKey.of(goalStack), goal);
      if (rootPlan == null) {
         return null;
      }

      return build(IndexManager.get().tree(), TreeKey.of(goalStack), null, rootPlan, 0, new HashSet<>(), "", new int[]{1500});
   }

   private static RecipeTreeScreen.MNode build(
      RecipeTree tree, Object item, @Nullable RecipeTree.Part part, @Nullable RecipeTree.Plan forced, int depth, Set<Object> path, String parentPath, int[] budget
   ) {
      String p = Integer.toHexString(31 * parentPath.hashCode() + TreeKey.id(item)) + ":" + depth;
      budget[0]--;
      TeiDisplay chosen = forced == null ? RESOLUTIONS.get(item) : null;
      RecipeTree.Plan plan = forced != null
         ? forced
         : (chosen != null
            ? RecipeTree.planOf(item, chosen)
            : (autoResolve ? autoPlan(tree, item, path) : (RecipeTree.defaultRecipe.apply(item) == null ? null : tree.plan(item))));
      if (plan != null && !path.contains(item) && depth < 16 && budget[0] > 0) {
         RecipeTreeScreen.MNode n = new RecipeTreeScreen.MNode(item, part, plan, p, depth);
         path.add(item);

         // One child per plan part, in order, so the cost ledger can pair them.
         for (RecipeTree.Part in : plan.parts()) {
            n.children.add(build(tree, in.item(), in, null, depth + 1, path, p, budget));
         }

         path.remove(item);
         return n;
      } else {
         return new RecipeTreeScreen.MNode(item, part, null, p, depth);
      }
   }

   private void relayout() {
      if (this.root != null) {
         RecipeTreeScreen.Volume v = this.addNodes(this.root, this.root.plan.outputCount() * batches, 1.0, 0);
         int center = (v.maxRight() + v.minLeft()) / 2;

         for (RecipeTreeScreen.Node n : v.nodes) {
            n.x -= center;
         }

         this.nodes = v.nodes;
         RecipeTreeScreen.Node head = this.nodes.getFirst();
         this.bw = this.font.width("x" + batches) + 12;
         this.bh = 22;
         this.bx = head.x + head.width / 2 + 6;
         this.aw = this.font.width(autoResolve && edited() ? AUTO_EDITED : AUTO_SHORT) + 10;
         this.ax = head.x - head.width / 2 - 6 - this.aw;
         this.by = head.y - 10;
         this.nodeHeight = this.height(this.root);
         this.fullHeight = fullHeight(this.root);
         this.lw = this.font.width(this.levelsText()) + 10;
         this.lx = this.ax - 6 - this.lw;
         this.costs.clear();
         this.progress.clear();
         RecipeTree.Plan rootPlan = this.root.plan;
         RecipeTree.Ledger ledger = this.ledgerOf(rootPlan.outputCount() * batches);
         RecipeTree.Cost cost = ledger.cost();
         this.kept.clear();
         this.kept.addAll(ledger.kept);
         int cy = this.nodeHeight * 20 * 2;
         Map<Object, Double> remaining = null;
         if (craftingMode) {
            RecipeTree.Ledger progress = new RecipeTree.Ledger(inventory(), true);
            progress.need(this.root, rootPlan.outputCount() * batches, 1.0);
            remaining = progress.raw;
            fillProgress(this.root, progress.stats, this.progress);
         }

         this.layoutRow(cost.materials(), cy, remaining);
         this.layoutRow(cost.leftovers(), cy + 40, null);
         this.hasLeftovers = !cost.leftovers().isEmpty();
         this.mx0 = this.font.width(TOTAL_COST) / 2 + 4;
         this.my0 = cy - 20;
      }
   }

   private void layoutRow(List<RecipeTree.Amount> list, int cy, @Nullable Map<Object, Double> remaining) {
      List<RecipeTreeScreen.CostEntry> row = new ArrayList<>();
      int cx = 0;

      for (RecipeTree.Amount in : list) {
         String t = RecipeTree.amountText(in.item(), in.count());
         int color = -1;
         if (remaining != null) {
            // Progress counts what has to be at hand, so expected amounts are rounded up.
            long total = RecipeTree.ceil(in.count());
            long done = total - RecipeTree.ceil(remaining.getOrDefault(in.item(), 0.0));
            if (done < total) {
               t = Math.max(0L, done) + "/" + total;
               color = -43691;
            }
         }

         row.add(new RecipeTreeScreen.CostEntry(TreeKey.stack(in.item()), t, cx, cy, color));
         cx += 24 + TeiDraw.amountOverflow(t);
      }

      int off = (cx - 8) / 2;

      for (RecipeTreeScreen.CostEntry e : row) {
         this.costs.add(new RecipeTreeScreen.CostEntry(e.stack(), e.text(), e.x() - off, e.y(), e.color()));
      }
   }

   private Component levelsText() {
      // Levels are ingredient rows: the goal's own row is not one.
      return Component.literal((this.nodeHeight - 1) + "/" + (this.fullHeight - 1));
   }

   /** Rows with every fold and the level cap ignored. */
   private static int fullHeight(RecipeTreeScreen.MNode n) {
      int i = 0;
      if (n.plan != null) {
         for (RecipeTreeScreen.MNode c : n.children) {
            i = Math.max(i, fullHeight(c));
         }
      }

      return i + 1;
   }

   private boolean overLevels(int mx, int my) {
      return mx >= this.lx && mx < this.lx + this.lw && my >= this.by && my < this.by + this.bh;
   }

   private void foldLevel() {
      if (this.nodeHeight > 1) {
         levelCap = this.nodeHeight - 1;
         this.relayout();
      }
   }

   private void unfoldLevel() {
      int vis = this.nodeHeight;
      if (vis >= this.fullHeight) {
         return;
      }

      levelCap = vis + 1 >= this.fullHeight ? Integer.MAX_VALUE : vis + 1;
      this.relayout();
      // Manual folds above the bottom row can hide every deeper row: open the shallowest ones until one more row shows.
      while (this.nodeHeight <= vis) {
         List<RecipeTreeScreen.MNode> folded = new ArrayList<>();
         collectFolded(this.root, folded);
         if (folded.isEmpty()) {
            break;
         }

         RecipeTreeScreen.MNode top = folded.getFirst();
         for (RecipeTreeScreen.MNode f : folded) {
            if (f.depth < top.depth) {
               top = f;
            }
         }

         FOLDED.remove(top.path);
         this.relayout();
      }
   }

   private static void collectFolded(RecipeTreeScreen.MNode n, List<RecipeTreeScreen.MNode> out) {
      if (n.expanded()) {
         for (RecipeTreeScreen.MNode c : n.children) {
            collectFolded(c, out);
         }
      } else if (n.plan != null && !n.children.isEmpty() && n.depth + 1 < levelCap && FOLDED.contains(n.path)) {
         out.add(n);
      }
   }

   private void cycle(RecipeTreeScreen.MNode n, int steps) {
      List<TeiDisplay> list = candidates(n.item);
      if (list.isEmpty() || steps == 0) {
         return;
      }

      // A choice not built yet (several wheel steps in one frame) counts from itself, not from the old tree.
      TeiDisplay shown = RESOLUTIONS.containsKey(n.item) && CYCLED.contains(n.item) ? RESOLUTIONS.get(n.item) : (n.plan != null ? n.plan.display() : null);
      int cur = shown != null ? list.indexOf(shown) : -1;
      int next = cur < 0 ? (steps > 0 ? 0 : list.size() - 1) : Math.floorMod(cur + steps, list.size());
      TeiDisplay d = list.get(next);
      this.cycled = n.item;
      this.cycleTarget = n.item;
      if (d == shown) {
         return;
      }

      // Picking a removed recipe by hand brings it back.
      Set<Object> ex = EXCLUDED.get(n.item);
      if (ex != null && ex.remove(exclusionKey(d)) && ex.isEmpty()) {
         EXCLUDED.remove(n.item);
      }

      CYCLED.add(n.item);
      // Big trees take a while to build and to write out: one rebuild per frame however fast the wheel turns, the
      // file once the wheel has stopped.
      RESOLUTIONS.put(n.item, d);
      if (goal != null && n.item == TreeKey.of(goalStack)) {
         goal = d;
      }

      stateVersion++;
      this.pendingRebuild = true;
      this.saveAt = System.currentTimeMillis() + 600L;
      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   /** Steps a tag slot to another of its items, for every tree; the rebuild waits for the next frame. */
   private void pickTag(List<Object> alts, Object current, int steps) {
      Object shown = TAG_PICKS.getOrDefault(alts, current);
      int at = alts.indexOf(shown);
      Object next = alts.get(Math.floorMod((at < 0 ? 0 : at) + steps, alts.size()));
      this.pickTarget = alts;
      if (next == shown) {
         return;
      }

      if (next == alts.getFirst()) {
         // The first item is what an unpicked slot uses anyway.
         TAG_PICKS.remove(alts);
      } else {
         TAG_PICKS.put(alts, next);
      }

      stateVersion++;
      this.pendingRebuild = true;
      this.saveAt = System.currentTimeMillis() + 600L;
      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   /** A node fed from the tag slot {@code alts}, nearest the goal. */
   @Nullable
   private RecipeTreeScreen.MNode nodeWithAlts(List<Object> alts) {
      if (this.root == null) {
         return null;
      }

      java.util.ArrayDeque<RecipeTreeScreen.MNode> queue = new java.util.ArrayDeque<>();
      queue.add(this.root);
      while (!queue.isEmpty()) {
         RecipeTreeScreen.MNode n = queue.poll();
         if (n.part != null && n.part.alts().equals(alts)) {
            return n;
         }

         queue.addAll(n.children);
      }

      return null;
   }

   /** The node showing {@code item}, nearest the goal; null if the tree no longer has it. */
   @Nullable
   private RecipeTreeScreen.MNode nodeOf(Object item) {
      if (this.root == null) {
         return null;
      }

      java.util.ArrayDeque<RecipeTreeScreen.MNode> queue = new java.util.ArrayDeque<>();
      queue.add(this.root);
      while (!queue.isEmpty()) {
         RecipeTreeScreen.MNode n = queue.poll();
         if (n.item == item) {
            return n;
         }

         queue.addAll(n.children);
      }

      return null;
   }

   private void exclude(RecipeTreeScreen.MNode n) {
      TeiDisplay d = n.plan.display();
      EXCLUDED.computeIfAbsent(n.item, k -> new HashSet<>()).add(exclusionKey(d));
      if (RESOLUTIONS.get(n.item) == d) {
         // A pick of the removed recipe would keep it in the tree.
         CYCLED.remove(n.item);
         putResolution(n.item, null);
      } else {
         changed();
      }

      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
      this.rebuildTree();
   }

   private int height(RecipeTreeScreen.MNode n) {
      if (!n.expanded()) {
         return 1;
      } else {
         int i = 1;

         for (RecipeTreeScreen.MNode c : n.children) {
            i = Math.max(i, this.height(c));
         }

         return i + 1;
      }
   }

   /** {@code amount} whole items of {@code n}, times {@code factor} for chances (see {@link RecipeTree.Ledger}). */
   private RecipeTreeScreen.Volume addNodes(RecipeTreeScreen.MNode n, long count, double factor, int depth) {
      double amount = count * factor;
      if (n.expanded()) {
         RecipeTreeScreen.Volume left = null;
         long runs = (count + n.plan.outputCount() - 1L) / n.plan.outputCount();
         double down = factor / (double)n.plan.outputChance();

         for (RecipeTreeScreen.MNode c : n.children) {
            // Kept ingredients are needed once, whatever the batch count.
            RecipeTreeScreen.Volume v = c.part.kept()
               ? this.addNodes(c, c.part.count(), 1.0, depth + 1)
               : this.addNodes(c, runs * c.part.count(), down * c.part.chance(), depth + 1);
            if (left == null) {
               left = v;
            } else {
               left.addToRight(v);
            }
         }

         left.addHead(n, amount, depth * 20);
         return left;
      } else {
         return new RecipeTreeScreen.Volume(n, amount, depth * 20);
      }
   }

   private float scale() {
      zoom = Mth.clamp(zoom, -6, 4);
      int s = (int)this.minecraft.getWindow().getGuiScale();
      int desired = s + zoom;
      if (desired < 1) {
         zoom -= desired - 1;
         desired = 1;
      }

      return (float)desired / (float)s;
   }

   private int treeX(double mouseX) {
      return (int)((mouseX - (double)this.width / 2.0) / (double)this.scale() - this.offX);
   }

   private int treeY(double mouseY) {
      return (int)((mouseY - (double)this.height / 2.0) / (double)this.scale() - this.offY);
   }

   private static void line(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
      g.fill(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2) + 1, Math.max(y1, y2) + 1, color);
   }

   public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
   }

   public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
      if (this.pendingRebuild) {
         this.pendingRebuild = false;
         this.rebuildTree();
      }

      if (!hasShiftDown()) {
         this.cycleTarget = null;
      }

      if (!hasAltDown()) {
         this.pickTarget = null;
      }

      g.fill(0, 0, this.width, this.height, -587202560);
      this.lastMouseX = mouseX;
      this.lastMouseY = mouseY;
      float s = this.scale();
      int sw = (int)((float)this.width / s);
      int sh = (int)((float)this.height / s);
      int contentW = this.nodes.isEmpty() ? 0 : this.nodes.stream().mapToInt(n -> Math.abs(n.x) + n.width).max().orElse(0);
      int contentH = this.nodeHeight * 20 + 80;
      int xBound = sw / 2 + contentW;
      this.offX = Mth.clamp(this.offX, (double)(-xBound), (double)xBound);
      this.offY = Mth.clamp(this.offY, -((double)contentH + (double)sh / 2.0 - 20.0), -((double)sh / -2.0 + 20.0));
      int mx = this.treeX((double)mouseX);
      int my = this.treeY((double)mouseY);
      int vl = (int)((double)(-sw) / 2.0 - this.offX) - 60;
      int vr = (int)((double)sw / 2.0 - this.offX) + 60;
      int vt = (int)((double)(-sh) / 2.0 - this.offY) - 40;
      int vb = (int)((double)sh / 2.0 - this.offY) + 40;
      RecipeTreeScreen.Hover hover = null;
      g.pose().pushPose();
      g.pose().translate((float)this.width / 2.0F, (float)this.height / 2.0F, 0.0F);
      g.pose().scale(s, s, 1.0F);
      g.pose().translate((float)this.offX, (float)this.offY, 0.0F);
      if (this.root != null) {
         int cy = this.nodeHeight * 20 * 2;
         TeiDraw.centered(g, this.font, TOTAL_COST, 0, cy - 16, -1);
         if (this.hasLeftovers) {
            TeiDraw.centered(g, this.font, LEFTOVERS, 0, cy - 16 + 40, -1);
         }

         for (RecipeTreeScreen.CostEntry c : this.costs) {
            g.renderItem(c.stack(), c.x(), c.y());
            amount(g, c.x(), c.y(), c.text(), c.color());
            if (mx >= c.x() && mx < c.x() + 16 && my >= c.y() && my < c.y() + 16) {
               hover = new RecipeTreeScreen.Hover(c.stack(), null, false);
            }
         }

         for (RecipeTreeScreen.Node n : this.nodes) {
            if (n.parent != null) {
               int off = 19;
               int py = n.parent.y + off;
               if (Math.max(n.x, n.parent.x) >= vl && Math.min(n.x, n.parent.x) <= vr && n.y >= vt && py <= vb) {
                  line(g, n.x, n.y - 11, n.x, py, -1);
                  line(g, Mth.clamp(n.parent.x, vl, vr), py, Mth.clamp(n.x, vl, vr), py, -1);
               }
            }
         }

         for (RecipeTreeScreen.Node nx : this.nodes) {
            if (nx.x + nx.width >= vl && nx.x - nx.width <= vr && nx.y + 30 >= vt && nx.y - 30 <= vb) {
               RecipeTreeScreen.Hover h = this.renderNode(g, nx, mx, my);
               if (h != null) {
                  hover = h;
               }
            }
         }

         // Edits only change what Auto picks: while Auto is off the button stays plain.
         boolean edited = autoResolve && edited();
         boolean autoHover = mx >= this.ax && mx < this.ax + this.aw && my >= this.by && my < this.by + this.bh;
         // Blue marks an Auto that no longer follows the planner alone.
         int ac = autoHover ? -8414721 : (edited ? 0xFF55AAFF : (autoResolve ? -11141291 : -1));
         int ay0 = this.by + 2;
         int ay1 = this.by + this.bh - 3;
         line(g, this.ax, ay0, this.ax + this.aw - 1, ay0, ac);
         line(g, this.ax, ay1, this.ax + this.aw - 1, ay1, ac);
         line(g, this.ax, ay0, this.ax, ay1, ac);
         line(g, this.ax + this.aw - 1, ay0, this.ax + this.aw - 1, ay1, ac);
         Component autoText = edited ? AUTO_EDITED : AUTO_SHORT;
         int atc = edited ? 0xFF55AAFF : (autoResolve ? -11141291 : -5592406);
         g.drawString(this.font, autoText, this.ax + 5, this.by + this.bh / 2 - 4, atc, true);
         g.drawString(this.font, this.levelsText(), this.lx + 5, this.by + this.bh / 2 - 4, this.overLevels(mx, my) ? -8349185 : -5592406, true);
         // Row numbers left of everything, the deepest shown row at the bottom.
         int left = this.lx;
         for (RecipeTreeScreen.Node n : this.nodes) {
            left = Math.min(left, n.x - n.width / 2);
         }

         // Level 1 is the goal's direct ingredients; the goal's row has no number.
         for (int row = 1; row < this.nodeHeight; row++) {
            String num = String.valueOf(row);
            g.drawString(this.font, num, left - 8 - this.font.width(num), row * 40 - 4, -10066330, false);
         }

         int color = mx >= this.bx && mx < this.bx + this.bw && my >= this.by && my < this.by + this.bh ? -8349185 : -1;
         g.drawString(this.font, "x" + batches, this.bx + 6, this.by + this.bh / 2 - 4, color, true);
         if (this.overMode(mx, my)) {
            g.setColor(0.5F, 0.6F, 1.0F, 1.0F);
         }

         TeiDraw.tex(g, TeiDraw.WIDGETS, this.mx0, this.my0, craftingMode ? 16 : 0, 146, 16, 16);
         g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      } else {
         TeiDraw.centered(g, this.font, WELCOME, 0, -48, -1);
         TeiDraw.centered(g, this.font, NO_TREE, 0, -24, -1);
      }

      g.pose().popPose();
      boolean helpHovered = mouseX >= this.width - 18 && mouseX < this.width - 2 && mouseY >= this.height - 18 && mouseY < this.height - 2;
      if (helpHovered) {
         g.setColor(0.5F, 0.6F, 1.0F, 1.0F);
      }

      TeiDraw.tex(g, TeiDraw.WIDGETS, this.width - 18, this.height - 18, 0, 200, 16, 16);
      g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      if (hover != null) {
         List<Component> lines = new ArrayList<>(getTooltipFromItem(this.minecraft, hover.stack));
         this.addTreeLines(lines, hover);
         TeiDisplay shown = null;
         if (!hasShiftDown()) {
            this.cycled = null;
         }

         if (hasShiftDown() && hover.node != null && !hover.node.item.equals(this.cycled)) {
            // Like EMI: holding shift previews what shift-click would pick from the inventory.
            shown = autoPick(hover.node.item);
            if (shown != null) {
               lines.add(Component.translatable("tei.tree.auto_pick", shown.category().title()).withStyle(ChatFormatting.AQUA));
            } else {
               lines.add(Component.translatable("tei.tree.auto_pick_none").withStyle(ChatFormatting.RED));
            }
         } else if (hover.node != null && hover.node.plan != null) {
            shown = hover.node.plan.display();
            lines.add(Component.translatable("tei.tree.via", new Object[]{shown.category().title()}).withStyle(ChatFormatting.GRAY));
         }

         if (hover.node != null && hover.node.part != null && hover.node.part.alts().size() > 1) {
            List<Object> alts = hover.node.part.alts();
            lines.add(
               Component.translatable("tei.tree.tag_pick", alts.indexOf(hover.node.item) + 1, alts.size()).withStyle(ChatFormatting.LIGHT_PURPLE)
            );
         }

         if (hover.node != null) {
            List<TeiDisplay> options = candidates(hover.node.item);
            int at = hover.node.plan != null ? options.indexOf(hover.node.plan.display()) : -1;
            if (at >= 0 && options.size() > 1) {
               lines.add(Component.translatable("tei.tree.cycle", at + 1, options.size()).withStyle(ChatFormatting.YELLOW));
            } else if (at < 0 && !options.isEmpty()) {
               lines.add(Component.translatable("tei.tree.cycle_none", options.size()).withStyle(ChatFormatting.YELLOW));
            }

            Set<Object> ex = EXCLUDED.get(hover.node.item);
            if (ex != null && !ex.isEmpty()) {
               lines.add(Component.translatable("tei.tree.excluded", ex.size()).withStyle(ChatFormatting.BLUE));
            }
         }

         lines.add(Component.translatable("tei.tree.click_hint").withStyle(ChatFormatting.DARK_GRAY));
         lines.add(Component.translatable("tei.tree.shift_hint").withStyle(ChatFormatting.DARK_GRAY));
         if (autoResolve && hover.node != null && hover.node.plan != null && hover.node.part != null) {
            lines.add(Component.translatable("tei.tree.exclude_hint").withStyle(ChatFormatting.DARK_GRAY));
         }
         java.util.Optional<net.minecraft.world.inventory.tooltip.TooltipComponent> image = shown != null
            ? java.util.Optional.of(new dev.lorp.tei.client.RecipeTooltip(shown))
            : java.util.Optional.empty();
         g.renderTooltip(this.font, lines, image, mouseX, mouseY);
      } else if (this.root != null && this.overMode(mx, my)) {
         List<Component> tip = new ArrayList<>();
         for (String line : Component.translatable(craftingMode ? "tei.tree.mode.craft" : "tei.tree.mode.view").getString().split("\n")) {
            tip.add(Component.literal(line));
         }

         g.renderComponentTooltip(this.font, tip, mouseX, mouseY);
      } else if (this.root != null && mx >= this.ax && mx < this.ax + this.aw && my >= this.by && my < this.by + this.bh) {
         List<Component> tip = new ArrayList<>(
            List.of(
               Component.translatable("tei.tree.auto"),
               Component.translatable(autoResolve ? "tei.tree.auto_on" : "tei.tree.auto_off")
                  .withStyle(autoResolve ? ChatFormatting.GREEN : ChatFormatting.RED)
            )
         );

         for (String line : Component.translatable("tei.tree.auto_hint").getString().split("\n")) {
            tip.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
         }

         if (edited()) {
            int removed = EXCLUDED.values().stream().mapToInt(Set::size).sum();
            tip.add(Component.translatable("tei.tree.auto_edits", removed, CYCLED.size()).withStyle(ChatFormatting.BLUE));
            tip.add(Component.translatable("tei.tree.auto_reset").withStyle(ChatFormatting.AQUA));
         }

         g.renderComponentTooltip(this.font, tip, mouseX, mouseY);
      } else if (this.root != null && this.overLevels(mx, my)) {
         List<Component> tip = new ArrayList<>();
         tip.add(Component.translatable("tei.tree.levels", this.nodeHeight - 1, this.fullHeight - 1));
         for (String line : Component.translatable("tei.tree.levels_hint").getString().split("\n")) {
            tip.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
         }

         g.renderComponentTooltip(this.font, tip, mouseX, mouseY);
      } else if (this.root != null && mx >= this.bx && mx < this.bx + this.bw && my >= this.by && my < this.by + this.bh) {
         g.renderComponentTooltip(
            this.font,
            List.of(
               Component.translatable("tei.tree.batch", new Object[]{batches}), Component.translatable("tei.tree.batch_hint").withStyle(ChatFormatting.GRAY)
            ),
            mouseX,
            mouseY
         );
      } else if (helpHovered) {
         List<Component> help = new ArrayList<>();

         for (String l : Component.translatable("tei.tree.help").getString().split("\n")) {
            help.add(Component.literal(l));
         }

         g.renderComponentTooltip(this.font, help, mouseX, mouseY);
      }
   }

   private RecipeTreeScreen.Hover renderNode(GuiGraphics g, RecipeTreeScreen.Node n, int mx, int my) {
      int white = -1;
      RecipeTreeScreen.Hover hover = null;
      int xo = 0;
      if (n.node.plan != null) {
         int lx = n.x - n.width / 2;
         int ly = n.y - 11;
         int hx = n.x + n.width / 2;
         int hy = n.y + 10;
         line(g, n.x, hy + 1, n.x, n.node.expanded() ? hy + 8 : hy + 3, white);
         boolean hovered = mx >= lx && my >= ly && mx <= hx && my <= hy;
         ProgressState ps = craftingMode ? this.progress.getOrDefault(n.node, ProgressState.NONE) : ProgressState.NONE;
         int c = hovered ? -8414721 : (ps == ProgressState.COMPLETED ? -15020928 : (ps == ProgressState.PARTIAL ? -3394586 : white));
         line(g, lx, ly, lx, hy, c);
         line(g, hx, ly, hx, hy, c);
         line(g, lx, ly, hx, ly, c);
         line(g, lx, hy, hx, hy, c);
         ItemStack icon = n.node.plan.display().category().icon();
         CategoryIcons.draw(g, n.node.plan.display().category(), n.x - 18 + n.midOffset, n.y - 8);
         if (mx >= n.x - 18 + n.midOffset && mx < n.x - 2 + n.midOffset && my >= n.y - 8 && my < n.y + 8) {
            hover = new RecipeTreeScreen.Hover(icon, n.node, true);
         }

         xo = 11;
      }

      int sx = n.x + xo - 8 + n.midOffset;
      int sy = n.y - 8;
      g.renderItem(n.node.stack, sx, sy);
      TeiDraw.amount(g, sx, sy, n.amountText);
      if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) {
         hover = new RecipeTreeScreen.Hover(n.node.stack, n.node, false);
      }

      return hover;
   }

   @Nullable
   private RecipeTreeScreen.Hover hoverAt(double mouseX, double mouseY) {
      int mx = this.treeX(mouseX);
      int my = this.treeY(mouseY);

      for (RecipeTreeScreen.CostEntry c : this.costs) {
         if (mx >= c.x() && mx < c.x() + 16 && my >= c.y() && my < c.y() + 16) {
            return new RecipeTreeScreen.Hover(c.stack(), null, false);
         }
      }

      for (RecipeTreeScreen.Node n : this.nodes) {
         int xo = 0;
         if (n.node.plan != null) {
            if (mx >= n.x - 18 + n.midOffset && mx < n.x - 2 + n.midOffset && my >= n.y - 8 && my < n.y + 8) {
               return new RecipeTreeScreen.Hover(n.node.plan.display().category().icon(), n.node, true);
            }

            xo = 11;
         }

         int sx = n.x + xo - 8 + n.midOffset;
         int sy = n.y - 8;
         if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) {
            return new RecipeTreeScreen.Hover(n.node.stack, n.node, false);
         }

         if (n.node.plan != null && mx >= n.x - n.width / 2 && mx <= n.x + n.width / 2 && my >= n.y - 11 && my <= n.y + 10) {
            return new RecipeTreeScreen.Hover(ItemStack.EMPTY, n.node, true);
         }
      }

      return null;
   }

   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      int amx = this.treeX(mouseX);
      int amy = this.treeY(mouseY);
      if (this.root != null && button == 0 && this.overMode(amx, amy)) {
         setCraftingMode(!craftingMode);
         this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
         this.relayout();
         return true;
      } else if (this.root != null && this.overLevels(amx, amy) && (button == 0 || button == 1)) {
         if (button == 0) {
            this.foldLevel();
         } else {
            this.unfoldLevel();
         }

         this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
         return true;
      } else if (this.root != null && amx >= this.ax && amx < this.ax + this.aw && amy >= this.by && amy < this.by + this.bh) {
         if (button == 1 && edited()) {
            resetEdits();
         } else {
            autoResolve = !autoResolve;
            changed();
         }

         this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
         this.rebuildTree();
         return true;
      } else {
         int mx = this.treeX(mouseX);
         int my = this.treeY(mouseY);
         RecipeTreeScreen.Hover h = this.hoverAt(mouseX, mouseY);
         if (autoResolve && h != null && h.node != null && h.node.plan != null && h.node.part != null && button == 0 && hasControlDown()) {
            // Ctrl + click: middle click already pans, and plain or shift clicks pick recipes.
            this.exclude(h.node);
            return true;
         } else if (h != null && h.node != null && h.node.plan != null && button == 1 && hasShiftDown()) {
            // EMI: shift + right click clears the recipe chosen for this node.
            setResolution(h.node.item, null);
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            this.rebuildTree();
            return true;
         } else if (h != null && h.node != null && button == 0 && hasShiftDown()) {
            // EMI: shift + left click picks a recipe automatically, preferring what the inventory can craft.
            TeiDisplay pick = autoPick(h.node.item);
            if (pick != null) {
               setResolution(h.node.item, pick);
               this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
               this.rebuildTree();
            }

            return true;
         } else if (h != null && h.node != null && h.node.plan != null && button == 1) {
            if (!FOLDED.remove(h.node.path)) {
               FOLDED.add(h.node.path);
            }

            this.relayout();
            return true;
         } else if (h != null && button == 0) {
            ItemStack target = h.node != null ? h.node.stack : h.stack;
            if (!target.isEmpty()) {
               RecipeScreen.openResolve(target, h.node != null && h.node.plan != null ? h.node.plan.display() : null);
            }

            return true;
         } else if (this.root != null && mx >= this.bx && mx < this.bx + this.bw && my >= this.by && my < this.by + this.bh) {
            long ideal = this.idealBatch();
            if (ideal != batches) {
               this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
               batches = ideal;
               changed();
               this.relayout();
            }

            return true;
         } else {
            return super.mouseClicked(mouseX, mouseY, button);
         }
      }
   }

   /**
    * EMI's preferred recipe: craftable from the inventory first, then the default recipe, then crafting-table
    * recipes, then the earliest category.
    */
   @Nullable
   private static TeiDisplay autoPick(Object item) {
      RecipeIndex index = IndexManager.get();
      List<ItemStack> inv = new ArrayList<>();
      net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
      if (player != null) {
         for (ItemStack s : player.getInventory().items) {
            if (!s.isEmpty()) {
               inv.add(s);
            }
         }
      }

      TeiDisplay best = null;
      int bestWeight = -1;

      for (TeiDisplay d : index.recipesFor(TreeKey.stack(item))) {
         if (!d.usableForRecipeTree() || !index.isVisible(d) || RecipeTree.planOf(item, d) == null) {
            continue;
         }

         int w = 0;
         List<List<ItemStack>> ingredients = new ArrayList<>();

         for (dev.lorp.tei.api.TeiSlot s : d.slots()) {
            if (s.role() == dev.lorp.tei.api.TeiSlot.Role.INPUT && !s.stacks().isEmpty()) {
               ingredients.add(s.stacks());
            }
         }

         try {
            if (!ingredients.isEmpty() && dev.lorp.tei.client.transfer.SlotFill.maxBatches(ingredients, inv) > 0L) {
               w += 8;
            }
         } catch (RuntimeException ignored) {
         }

         if (DefaultRecipes.isDefaultFor(d, item)) {
            w += 4;
         }

         if (d.category().id().equals(net.minecraft.resources.ResourceLocation.withDefaultNamespace("crafting"))) {
            w += 2;
         }

         if (w > bestWeight || w == bestWeight && best != null && d.category().order() < best.category().order()) {
            best = d;
            bestWeight = w;
         }
      }

      return best;
   }

   private boolean overMode(int mx, int my) {
      return mx >= this.mx0 && mx < this.mx0 + 16 && my >= this.my0 && my < this.my0 + 16;
   }

   private static void amount(GuiGraphics g, int x, int y, String text, int color) {
      if (color == -1) {
         TeiDraw.amount(g, x, y, text);
      } else {
         net.minecraft.client.gui.Font font = net.minecraft.client.Minecraft.getInstance().font;
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 200.0F);
         g.drawString(font, text, x + 17 - Math.min(14, font.width(text)), y + 9, color, true);
         g.pose().popPose();
      }
   }

   private static ProgressState fillProgress(
      RecipeTreeScreen.MNode n, Map<RecipeTree.TreeNode, double[]> stats, Map<RecipeTreeScreen.MNode, ProgressState> out
   ) {
      double[] st = stats.get(n);
      ProgressState ps = ProgressState.NONE;
      if (st != null && st[0] > 0.0 && st[1] >= st[0] - 1.0E-6) {
         ps = ProgressState.COMPLETED;
      } else if (st != null && st[1] > 1.0E-6) {
         ps = ProgressState.PARTIAL;
      }

      for (RecipeTreeScreen.MNode c : n.children) {
         ProgressState cs = fillProgress(c, stats, out);
         if (ps == ProgressState.NONE && cs != ProgressState.NONE) {
            ps = ProgressState.PARTIAL;
         }
      }

      out.put(n, ps);
      return ps;
   }

   /** Counts of every item in the player's main inventory, used as already-gathered progress. */
   public static Map<Object, Long> inventory() {
      Map<Object, Long> inv = new HashMap<>();
      net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
      if (player != null) {
         for (ItemStack s : player.getInventory().items) {
            if (!s.isEmpty()) {
               inv.merge(s.getItem(), (long)s.getCount(), Long::sum);
            }
         }
      }

      return inv;
   }

   /** One crafting step or missing material of the current tree, as shown on the sidebar in crafting mode. */
   public static record Step(ItemStack stack, @Nullable TeiDisplay display, long remaining, long total, long batches) {
   }

   /**
    * Steps still left in the tree after taking the player's inventory into account.
    * Recipes come first (deepest first, like crafting order), then raw materials still to gather.
    */
   public static List<Step> remainingSteps(Map<Object, Long> inventory) {
      RecipeTreeScreen.MNode root = buildRoot();
      if (root == null || root.plan == null) {
         return List.of();
      }

      long goalAmount = root.plan.outputCount() * batches;
      RecipeTree.Ledger all = new RecipeTree.Ledger(null, true);
      all.need(root, goalAmount, 1.0);
      RecipeTree.Ledger left = new RecipeTree.Ledger(inventory, true);
      left.need(root, goalAmount, 1.0);
      Map<TeiDisplay, double[]> perRecipe = new LinkedHashMap<>();
      Map<TeiDisplay, Object> outputs = new HashMap<>();
      collectRecipes(root, left.stats, all.stats, perRecipe, outputs);
      List<Step> out = new ArrayList<>();
      List<Entry<TeiDisplay, double[]>> recipes = new ArrayList<>(perRecipe.entrySet());
      java.util.Collections.reverse(recipes);

      for (Entry<TeiDisplay, double[]> e : recipes) {
         // Expected runs and items are rounded up: that is what still has to be crafted at least.
         long remaining = RecipeTree.ceil(e.getValue()[0]);
         if (remaining > 0L) {
            long total = Math.max(remaining, RecipeTree.ceil(e.getValue()[1]));
            out.add(new Step(TreeKey.stack(outputs.get(e.getKey())), e.getKey(), remaining, total, Math.max(1L, RecipeTree.ceil(e.getValue()[2]))));
         }
      }

      if (out.isEmpty()) {
         return List.of();
      }

      left.raw.forEach((item, amount) -> {
         long need = RecipeTree.ceil(amount);
         if (need > 0L) {
            out.add(new Step(TreeKey.stack(item), null, need, Math.max(need, RecipeTree.ceil(all.raw.getOrDefault(item, amount))), 0L));
         }
      });
      return out;
   }

   private static void collectRecipes(
      RecipeTreeScreen.MNode n,
      Map<RecipeTree.TreeNode, double[]> st,
      Map<RecipeTree.TreeNode, double[]> st0,
      Map<TeiDisplay, double[]> out,
      Map<TeiDisplay, Object> outputs
   ) {
      if (n.plan != null && !n.children.isEmpty()) {
         TeiDisplay d = n.plan.display();
         double[] now = st.get(n);
         double[] orig = st0.get(n);
         // Expected items per run: a chanced output yields less on average.
         double per = n.plan.outputCount() * (double)n.plan.outputChance();
         double[] acc = out.computeIfAbsent(d, k -> new double[3]);
         outputs.putIfAbsent(d, n.item);
         if (now != null) {
            acc[0] += now[2] * per;
            acc[2] += now[2];
         }

         if (orig != null) {
            acc[1] += orig[2] * per;
         }

         for (RecipeTreeScreen.MNode c : n.children) {
            collectRecipes(c, st, st0, out, outputs);
         }
      }
   }

   private RecipeTree.Ledger ledgerOf(long amount) {
      RecipeTree.Ledger l = new RecipeTree.Ledger(null, false);
      l.need(this.root, amount, 1.0);
      return l;
   }

   /** Chance, kept and expected-amount notes for a hovered node or cost entry. */
   private void addTreeLines(List<Component> lines, RecipeTreeScreen.Hover hover) {
      RecipeTreeScreen.MNode n = hover.node;
      if (hover.category) {
         if (n != null && n.plan != null && n.plan.outputChance() < 1.0F) {
            lines.add(Component.translatableWithFallback("tooltip.emi.chance.produce", "Production chance: %s%%", percent(n.plan.outputChance()))
               .withStyle(ChatFormatting.GOLD));
         }

         return;
      }

      Object item = n != null ? n.item : TreeKey.of(hover.stack);
      if (n != null && n.part != null && n.part.kept() || n == null && item != null && this.kept.contains(item)) {
         lines.add(Component.translatable("tei.tree.kept").withStyle(ChatFormatting.GRAY));
      }

      if (n != null && n.part != null && n.part.chance() < 1.0F) {
         lines.add(Component.translatableWithFallback("tooltip.emi.chance.consume", "Consumption chance: %s%%", percent(n.part.chance()))
            .withStyle(ChatFormatting.GOLD));
      }
   }

   private static String percent(float chance) {
      float p = chance * 100.0F;
      return p == Math.round(p) ? String.valueOf(Math.round(p)) : String.format(java.util.Locale.ROOT, "%.1f", p);
   }

   private long idealBatch() {
      RecipeTree tree = IndexManager.get().tree();
      long best = 1L;
      double bestLeft = Double.MAX_VALUE;

      for (long b = 1L; b <= 64L; b++) {
         RecipeTree.Cost c = this.ledgerOf(this.root.plan.outputCount() * b).cost();
         double left = c.leftovers().stream().mapToDouble(RecipeTree.Amount::count).sum();
         if (left < bestLeft) {
            bestLeft = left;
            best = b;
            if (left < 1.0E-6) {
               break;
            }
         }
      }

      return best;
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
      this.scrollAcc += dy;
      int amount = (int)this.scrollAcc;
      this.scrollAcc %= 1.0;
      if (amount == 0) {
         return true;
      } else {
         int mx = this.treeX(mouseX);
         int my = this.treeY(mouseY);
         // Folding a row reshapes the tree and moves the counter: the wheel stays with it while it keeps turning.
         if (this.root != null && (this.overLevels(mx, my) || System.currentTimeMillis() < this.levelsWheelUntil)) {
            this.levelsWheelUntil = System.currentTimeMillis() + 500L;
            for (int i = 0; i < Math.abs(amount); i++) {
               if (amount > 0) {
                  this.unfoldLevel();
               } else {
                  this.foldLevel();
               }
            }

            return true;
         }

         if (this.root != null && hasAltDown()) {
            RecipeTreeScreen.Hover h = this.hoverAt(mouseX, mouseY);
            RecipeTreeScreen.MNode target = h != null && h.node != null ? h.node : null;
            if (target == null && this.pickTarget != null) {
               target = this.nodeWithAlts(this.pickTarget);
            }

            if (target != null && target.part != null && target.part.alts().size() > 1) {
               this.pickTag(target.part.alts(), target.item, -amount);
            }

            // Alt + wheel belongs to tag picks, as Shift + wheel to recipes.
            return true;
         }

         boolean overBatch = this.root != null && mx >= this.bx && mx < this.bx + this.bw && my >= this.by && my < this.by + this.bh;
         if (this.root != null && hasShiftDown() && !overBatch) {
            RecipeTreeScreen.Hover h = this.hoverAt(mouseX, mouseY);
            RecipeTreeScreen.MNode target = h != null && h.node != null ? h.node : null;
            if (target == null && this.cycleTarget != null) {
               // The tree moved under the cursor after the last step: keep cycling the same item.
               target = this.nodeOf(this.cycleTarget);
            }

            if (target != null) {
               // Wheel down steps to the next recipe.
               this.cycle(target, -amount);
            }

            // Shift + wheel never zooms: on a big tree it kept sliding into the zoom between nodes.
            return true;
         }

         if (this.root != null && mx >= this.bx && mx < this.bx + this.bw && my >= this.by && my < this.by + this.bh) {
            long adj = (long)amount;
            if (hasShiftDown()) {
               adj *= 16L;
            } else if (hasControlDown()) {
               adj = amount > 0 ? batches : -batches / 2L;
            }

            if (batches == 1L && adj > 1L) {
               batches = adj;
            } else {
               batches += adj;
            }

            batches = Math.max(1L, batches);
            changed();
            this.relayout();
            return true;
         } else {
            zoom += amount;
            return true;
         }
      }
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
      if (button != 0 && button != 2) {
         return super.mouseDragged(mouseX, mouseY, button, dx, dy);
      } else {
         float s = this.scale();
         this.offX += dx / (double)s;
         this.offY += dy / (double)s;
         return true;
      }
   }

   public boolean keyPressed(int key, int scan, int mods) {
      if (key != 256 && !TeiKeys.matches(TeiKeys.BACK, key, scan) && !this.minecraft.options.keyInventory.matches(key, scan)) {
         RecipeTreeScreen.Hover h = this.hoverAt((double)this.lastMouseX, (double)this.lastMouseY);
         if (h != null && !h.stack.isEmpty()) {
            if (TeiKeys.matches(TeiKeys.SHOW_RECIPES, key, scan)) {
               RecipeScreen.open(h.stack, false);
               return true;
            }

            if (TeiKeys.matches(TeiKeys.SHOW_USES, key, scan)) {
               RecipeScreen.open(h.stack, true);
               return true;
            }

            if (TeiKeys.matches(TeiKeys.FAVORITE, key, scan)) {
               Favorites.toggle(new Favorites.Entry(h.stack, null));
               return true;
            }
         }

         if (hasControlDown() && key == 67) {
            goal = null;
            craftingMode = false;
            changed();
            this.rebuildTree();
            return true;
         } else {
            return super.keyPressed(key, scan, mods);
         }
      } else {
         this.onClose();
         return true;
      }
   }

   public void onClose() {
      if (this.saveAt != 0L) {
         this.saveAt = 0L;
         save();
      }

      this.minecraft.setScreen(this.parent);
   }

   private Map<Object, Long> lastInventory = Map.of();

   public void tick() {
      if (this.saveAt != 0L && System.currentTimeMillis() >= this.saveAt) {
         this.saveAt = 0L;
         save();
      }

      if (craftingMode && this.root != null && this.minecraft.player != null && this.minecraft.player.tickCount % 10 == 0) {
         Map<Object, Long> inv = inventory();
         if (!inv.equals(this.lastInventory)) {
            this.lastInventory = inv;
            this.relayout();
         }
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   private static record CostEntry(ItemStack stack, String text, int x, int y, int color) {
   }

   enum ProgressState {
      NONE,
      PARTIAL,
      COMPLETED
   }

   private static record Hover(ItemStack stack, @Nullable RecipeTreeScreen.MNode node, boolean category) {
   }

   private static final class MNode implements RecipeTree.TreeNode {
      /** A {@link TreeKey}: Item, or Fluid. */
      final Object item;
      final ItemStack stack;
      /** How the parent recipe uses this node; null for the goal. */
      @Nullable
      final RecipeTree.Part part;
      @Nullable
      final RecipeTree.Plan plan;
      final List<RecipeTreeScreen.MNode> children = new ArrayList<>();
      final String path;
      /** Row in the tree, 0 for the goal. */
      final int depth;

      MNode(Object item, @Nullable RecipeTree.Part part, @Nullable RecipeTree.Plan plan, String path, int depth) {
         this.depth = depth;
         this.item = item;
         this.stack = TreeKey.stack(item);
         this.part = part;
         this.plan = plan;
         this.path = path;
      }

      @Override
      public Object item() {
         return this.item;
      }

      @Nullable
      @Override
      public RecipeTree.Plan plan() {
         return this.plan;
      }

      @Override
      public List<RecipeTreeScreen.MNode> children() {
         return this.children;
      }

      boolean expanded() {
         return this.plan != null
            && !this.children.isEmpty()
            && this.depth + 1 < RecipeTreeScreen.levelCap
            && !RecipeTreeScreen.FOLDED.contains(this.path);
      }
   }

   private final class Node {
      @Nullable
      RecipeTreeScreen.Node parent;
      final RecipeTreeScreen.MNode node;
      int width;
      int x;
      int y;
      int midOffset;
      final double amount;
      final String amountText;

      Node(RecipeTreeScreen.MNode node, double amount, int x, int y) {
         this.node = node;
         this.amount = amount;
         this.x = x;
         this.y = y;
         this.amountText = RecipeTree.amountText(node.item, amount);
         this.width = node.plan != null ? 42 : 16;
         int tw = TeiDraw.amountOverflow(this.amountText);
         this.width += tw;
         this.midOffset = tw / -2;
      }
   }

   private final class Volume {
      final List<int[]> widths = new ArrayList<>();
      final List<RecipeTreeScreen.Node> nodes = new ArrayList<>();

      Volume(RecipeTreeScreen.MNode n, double amount, int y) {
         RecipeTreeScreen.Node head = RecipeTreeScreen.this.new Node(n, amount, 0, y);
         int l = head.width / 2;
         this.widths.add(new int[]{-l, head.width - l});
         this.nodes.add(head);
      }

      void addHead(RecipeTreeScreen.MNode n, double amount, int y) {
         int hx = (this.widths.getFirst()[0] + this.widths.getFirst()[1]) / 2;
         RecipeTreeScreen.Node head = RecipeTreeScreen.this.new Node(n, amount, hx, y);

         for (RecipeTreeScreen.Node o : this.nodes) {
            if (o.parent == null) {
               o.parent = head;
            }

            o.y += 20;
         }

         int l = head.width / 2;
         this.widths.addFirst(new int[]{hx - l, hx + head.width - l});
         this.nodes.addFirst(head);
      }

      int minLeft() {
         int m = Integer.MAX_VALUE;

         for (int[] w : this.widths) {
            m = Math.min(m, w[0]);
         }

         return m;
      }

      int maxRight() {
         int m = Integer.MIN_VALUE;

         for (int[] w : this.widths) {
            m = Math.max(m, w[1]);
         }

         return m;
      }

      void addToRight(RecipeTreeScreen.Volume o) {
         int rOff = this.widths.getFirst()[1] - o.widths.getFirst()[0] + 8;

         for (int i = 1; i < this.widths.size() && i < o.widths.size(); i++) {
            rOff = Math.max(rOff, this.widths.get(i)[1] - o.widths.get(i)[0] + 8);
         }

         for (int i = 0; i < o.widths.size(); i++) {
            if (i < this.widths.size()) {
               this.widths.get(i)[1] = o.widths.get(i)[1] + rOff;
            } else {
               this.widths.add(new int[]{o.widths.get(i)[0] + rOff, o.widths.get(i)[1] + rOff});
            }
         }

         for (RecipeTreeScreen.Node n : o.nodes) {
            n.x += rOff;
            this.nodes.add(n);
         }
      }
   }
}
