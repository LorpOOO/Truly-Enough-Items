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
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import dev.lorp.tei.core.TreeKey;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "DataFlowIssue", "NullableProblems"
})
public final class RecipeTreeScreen extends Screen {
   private static final Component TOTAL_COST = Component.translatable("tei.tree.total_cost");
   private static final Component LEFTOVERS = Component.translatable("tei.tree.leftovers");
   private static final Component AUTO_SHORT = Component.translatable("tei.tree.auto_short");
   private static final Component AUTO_EDITED = Component.translatable("tei.tree.auto_edited");
   private static final Component WELCOME = Component.translatable("tei.tree.welcome");
   private static final Component NO_TREE = Component.translatable("tei.tree.no_tree");
   @Nullable
   private static TeiDisplay goal;
   private static ItemStack goalStack = ItemStack.EMPTY;
   private static long batches = 1L;
   private static int zoom = 0;
   private static boolean autoResolve = false;
   private static final Set<net.minecraft.resources.ResourceLocation> AUTO_RECIPES = new java.util.LinkedHashSet<>();
   private static boolean craftingMode = false;
   private static boolean loaded = false;
   private static int stateVersion = 0;
   private static final Set<String> FOLDED = new HashSet<>();
   private static final Map<Object, TeiDisplay> RESOLUTIONS = new HashMap<>();
   private static final Map<Object, Set<Object>> EXCLUDED = new HashMap<>();
   private static final Set<Object> CLEARED = new HashSet<>();
   private static final Set<Object> CYCLED = new HashSet<>();
   private static final Map<List<Object>, Object> TAG_PICKS = new HashMap<>();

   static {
      RecipeTree.slotPick = TAG_PICKS::get;
   }
   private static int levelCap = Integer.MAX_VALUE;
   @Nullable
   private static com.google.gson.JsonObject unresolved;
   private static boolean readOnly;
   private static final Map<Object, List<TeiDisplay>> CANDIDATES = new HashMap<>();
   private static int candidatesVersion = -1;
   private final Screen parent;
   private boolean pendingRebuild;
   private long saveAt;
   @Nullable
   private List<Object> pickTarget;
   @Nullable
   private RecipeTreeScreen.MNode root;
   private List<RecipeTreeScreen.Node> nodes = List.of();
   private final List<RecipeTreeScreen.CostEntry> costs = new ArrayList<>();
   private boolean hasLeftovers;
   private Map<Object, Double> kept = Map.of();
   private Map<Object, dev.lorp.tei.core.Reuse> wearing = Map.of();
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
   private int fullHeight;
   private int mx0;
   private int my0;
   @Nullable
   private Object shiftItem;
   @Nullable
   private TeiDisplay shiftChoice;
   private final Map<RecipeTreeScreen.MNode, ProgressState> progress = new java.util.IdentityHashMap<>();
   private long clearArmedAt;
   private final ItemBatch batch = new ItemBatch();
   private final List<RecipeTreeScreen.Node> shown = new ArrayList<>();

   public static void forgetIndex() {
      pickItem = null;
      pickIndex = null;
      pickResult = null;
      CANDIDATES.clear();
      candidatesVersion = -1;
   }

   public static void onIndexSwap() {
      forgetIndex();
      RecipeIndex index = IndexManager.get();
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
            if (goal.id() != null && !goalStack.isEmpty()) {
               com.google.gson.JsonObject g = new com.google.gson.JsonObject();
               g.addProperty("goal", goal.id().toString());
               g.addProperty("item", TreeKey.save(TreeKey.of(goalStack)));
               g.addProperty("batches", batches);
               g.addProperty("crafting", craftingMode);
               stashGoal(g);
            }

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
      EXCLUDED.values().forEach(set -> set.removeIf(k -> k instanceof TeiDisplay));
      EXCLUDED.values().removeIf(Set::isEmpty);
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

   public static int stateVersion() {
      return stateVersion;
   }

   private static void changed() {
      stateVersion++;
      save();
   }

   private static void clearGoalState() {
      FOLDED.clear();
      RESOLUTIONS.clear();
      EXCLUDED.clear();
      CLEARED.clear();
      CYCLED.clear();
      levelCap = Integer.MAX_VALUE;
   }

   private static java.nio.file.Path file() {
      return dev.lorp.tei.platform.Services.PLATFORM.configDir().resolve("tei").resolve("tree.json");
   }

   private static void save() {
      if (!loaded || readOnly) {
         return;
      }

      try {
         com.google.gson.JsonObject o = new com.google.gson.JsonObject();
         if (goal != null && goal.id() != null && !goalStack.isEmpty()) {
            o.addProperty("goal", goal.id().toString());
            o.addProperty("item", TreeKey.save(TreeKey.of(goalStack)));
            o.addProperty("batches", batches);
            o.addProperty("crafting", craftingMode);
         } else if (unresolved != null && unresolved.has("goal")) {
            for (String k : new String[]{"goal", "item", "batches", "crafting"}) {
               if (unresolved.has(k)) {
                  o.add(k, unresolved.get(k));
               }
            }
         }

         o.addProperty("auto", autoResolve);
         com.google.gson.JsonArray autoRecipes = new com.google.gson.JsonArray();
         AUTO_RECIPES.forEach(id -> autoRecipes.add(id.toString()));
         o.add("autoRecipes", autoRecipes);
         com.google.gson.JsonObject res = new com.google.gson.JsonObject();
         RESOLUTIONS.forEach((item, d) -> {
            if (d.id() != null) {
               res.addProperty(TreeKey.save(item), d.id().toString());
            }
         });
         if (unresolved != null && unresolved.has("resolutions")) {
            for (Entry<String, com.google.gson.JsonElement> e : unresolved.getAsJsonObject("resolutions").entrySet()) {
               if (!res.has(e.getKey())) {
                  res.add(e.getKey(), e.getValue());
               }
            }
         }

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
         com.google.gson.JsonArray cleared = new com.google.gson.JsonArray();
         CLEARED.forEach(item -> cleared.add(TreeKey.save(item)));
         o.add("cleared", cleared);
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
         com.google.gson.JsonObject keep = new com.google.gson.JsonObject();
         com.google.gson.JsonObject keepRes = new com.google.gson.JsonObject();
         autoResolve = o.has("auto") && o.get("auto").getAsBoolean();
         if (o.has("autoRecipes")) {
            for (com.google.gson.JsonElement e : o.getAsJsonArray("autoRecipes")) {
               net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(e.getAsString());
               if (id != null) {
                  AUTO_RECIPES.add(id);
               }
            }
         }

         if (o.has("resolutions")) {
            for (Entry<String, com.google.gson.JsonElement> e : o.getAsJsonObject("resolutions").entrySet()) {
               Object key = TreeKey.parse(e.getKey());
               net.minecraft.resources.ResourceLocation recipeId = net.minecraft.resources.ResourceLocation.tryParse(e.getValue().getAsString());
               TeiDisplay d = key != null && recipeId != null ? index.byRecipeId(recipeId) : null;
               if (d != null) {
                  RESOLUTIONS.put(key, d);
               } else if (recipeId != null) {
                  keepRes.add(e.getKey(), e.getValue());
               }
            }
         }

         if (!keepRes.isEmpty()) {
            keep.add("resolutions", keepRes);
         }

         unresolved = keep;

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

         if (o.has("cleared")) {
            for (com.google.gson.JsonElement e : o.getAsJsonArray("cleared")) {
               Object key = TreeKey.parse(e.getAsString());
               if (key != null) {
                  CLEARED.add(key);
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
               rememberAuto();
            } else {
               stashGoal(o);
            }
         }
      } catch (Exception e) {
         dev.lorp.tei.TrulyEnoughItems.LOGGER.warn("[TEI] Could not read recipe tree from {}", f, e);
         readOnly = !dev.lorp.tei.client.ConfigIO.backupCorrupt(f);
      }
   }

   private static void stashGoal(com.google.gson.JsonObject from) {
      if (unresolved == null) {
         unresolved = new com.google.gson.JsonObject();
      }

      for (String k : new String[]{"goal", "item", "batches", "crafting"}) {
         if (from.has(k)) {
            unresolved.add(k, from.get(k));
         }
      }
   }

   private static void rememberAuto() {
      if (goal != null && goal.id() != null) {
         if (autoResolve) {
            AUTO_RECIPES.add(goal.id());
         } else {
            AUTO_RECIPES.remove(goal.id());
         }
      }
   }

   private static void dropStashedGoal() {
      if (unresolved != null) {
         for (String k : new String[]{"goal", "item", "batches", "crafting"}) {
            unresolved.remove(k);
         }
      }
   }

   public static void resetStatics() {
      goal = null;
      goalStack = ItemStack.EMPTY;
      batches = 1L;
      craftingMode = false;
      loaded = false;
      readOnly = false;
      unresolved = null;
      clearGoalState();
      AUTO_RECIPES.clear();
      TAG_PICKS.clear();
      forgetIndex();
      stateVersion++;
      dev.lorp.tei.client.TreeProgress.reset();
   }

   public static void setResolution(Object item, @Nullable TeiDisplay recipe) {
      CYCLED.remove(item);
      if (recipe != null) {
         CLEARED.remove(item);
      }

      putResolution(item, recipe);
   }

   private static void clearRecipe(Object item) {
      CYCLED.remove(item);
      CLEARED.add(item);
      putResolution(item, null);
   }

   private static void putResolution(Object item, @Nullable TeiDisplay recipe) {
      if (recipe == null) {
         RESOLUTIONS.remove(item);
      } else {
         RESOLUTIONS.put(item, recipe);
      }

      if (recipe != null && goal != null && item == TreeKey.of(goalStack)) {
         goal = recipe;
         rememberAuto();
      }

      changed();
   }

   public static void setGoal(TeiDisplay display, ItemStack stack) {
      if (goal != display) {
         clearGoalState();
         autoResolve = display.id() != null && AUTO_RECIPES.contains(display.id());
      }

      goal = display;
      goalStack = stack.copyWithCount(1);
      batches = 1L;
      dropStashedGoal();
      changed();
   }

   public static boolean isGoal(TeiDisplay d) {
      return goal == d || goal != null && d.id() != null && d.id().equals(goal.id()) && goal.category() == d.category();
   }

   private static boolean edited() {
      return !EXCLUDED.isEmpty() || !CYCLED.isEmpty() || !CLEARED.isEmpty();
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
      CLEARED.clear();
      changed();
   }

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

   @Nullable
   private static RecipeTree.Plan autoPlan(RecipeTree tree, Object item, Set<Object> path) {
      RecipeTree.Plan p = tree.plan(item);
      Set<Object> ex = EXCLUDED.get(item);
      if (p == null || ex == null || !ex.contains(exclusionKey(p.display()))) {
         return p;
      }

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
            : CLEARED.contains(item) ? null : (autoResolve ? autoPlan(tree, item, path) : (RecipeTree.defaultRecipe.apply(item) == null ? null : tree.plan(item))));
      if (plan != null && !path.contains(item) && depth < 16 && budget[0] > 0) {
         RecipeTreeScreen.MNode n = new RecipeTreeScreen.MNode(item, part, plan, p, depth);
         path.add(item);

         for (RecipeTree.Part in : plan.parts()) {
            n.children.add(build(tree, in.item(), in, null, depth + 1, path, p, budget));
         }

         path.remove(item);
         return n;
      } else {
         return new RecipeTreeScreen.MNode(item, part, null, p, depth);
      }
   }

   @Nullable
   private TeiDisplay shiftPick(Object item) {
      return this.shiftChoice != null && item.equals(this.shiftItem) && candidates(item).contains(this.shiftChoice) ? this.shiftChoice : autoPick(item);
   }

   private void cycleShiftPick(Object item, int by) {
      List<TeiDisplay> options = candidates(item);
      if (options.size() > 1) {
         int at = Math.max(0, options.indexOf(this.shiftPick(item)));
         this.shiftItem = item;
         this.shiftChoice = options.get(Math.floorMod(at + by, options.size()));
      }
   }

   private boolean overAuto(int mx, int my) {
      return mx >= this.ax && mx < this.ax + this.aw && my >= this.by && my < this.by + this.bh;
   }

   private boolean overBatches(int mx, int my) {
      return mx >= this.bx && mx < this.bx + this.bw && my >= this.by && my < this.by + this.bh;
   }

   private void relayout() {
      int mx = this.treeX(this.lastMouseX);
      int my = this.treeY(this.lastMouseY);
      boolean levels = this.overLevels(mx, my);
      boolean auto = this.overAuto(mx, my);
      boolean amount = this.overBatches(mx, my);
      int from = mx - (levels ? this.lx : auto ? this.ax : this.bx);
      this.layoutTree();
      if (this.root != null && (levels || auto || amount)) {
         int left = levels ? this.lx : auto ? this.ax : this.bx;
         int width = levels ? this.lw : auto ? this.aw : this.bw;
         this.offX += (mx - left - Mth.clamp(from, 1, width - 2));
      }
   }

   private void layoutTree() {
      if (this.root != null) {
         RecipeTree.Ledger ledger = this.ledgerOf(this.root.plan.outputCount() * batches);
         this.kept = ledger.kept;
         this.wearing = ledger.wearing;
         markRepeats(this.root, java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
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
         this.fullHeight = Math.max(this.nodeHeight, fullHeight(this.root, java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>())));
         this.lw = this.font.width(this.levelsText()) + 10;
         this.lx = this.ax - 6 - this.lw;
         this.costs.clear();
         this.progress.clear();
         RecipeTree.Plan rootPlan = this.root.plan;
         RecipeTree.Cost cost = ledger.cost();
         int cy = this.nodeHeight * 20 * 2;
         Map<Object, Double> remaining = null;
         if (craftingMode) {
            RecipeTree.Ledger progress = new RecipeTree.Ledger(inventory(), true).damaged(inventoryDamage());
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
      return Component.literal((this.nodeHeight - 1) + "/" + (this.fullHeight - 1));
   }

   private static void markRepeats(RecipeTreeScreen.MNode n, Set<Object> seen) {
      if (n.open()) {
         for (RecipeTreeScreen.MNode c : n.children) {
            c.repeat = c.part.kept() && !seen.add(c.item);
            if (!c.repeat) {
               markRepeats(c, seen);
            }
         }
      }
   }

   private static int fullHeight(RecipeTreeScreen.MNode n, Set<Object> seen) {
      int i = 0;
      if (n.plan != null) {
         for (RecipeTreeScreen.MNode c : n.children) {
            if (!c.part.kept() || seen.add(c.item)) {
               i = Math.max(i, fullHeight(c, seen));
            }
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
            if (!c.repeat) {
               collectFolded(c, out);
            }
         }
      } else if (n.plan != null && !n.children.isEmpty() && n.depth + 1 < levelCap && FOLDED.contains(n.path)) {
         out.add(n);
      }
   }

   public static void setPick(List<Object> alts, Object pick) {
      if (alts.size() < 2 || !alts.contains(pick)) {
         return;
      }

      if (pick == alts.getFirst()) {
         TAG_PICKS.remove(alts);
      } else {
         TAG_PICKS.put(List.copyOf(alts), pick);
      }

      changed();
   }

   private void pickTag(List<Object> alts, Object current, int steps) {
      Object shown = TAG_PICKS.getOrDefault(alts, current);
      int at = alts.indexOf(shown);
      Object next = alts.get(Math.floorMod(Math.max(0, at) + steps, alts.size()));
      this.pickTarget = alts;
      if (next == shown) {
         return;
      }

      if (next == alts.getFirst()) {
         TAG_PICKS.remove(alts);
      } else {
         TAG_PICKS.put(alts, next);
      }

      stateVersion++;
      this.pendingRebuild = true;
      this.saveAt = System.currentTimeMillis() + 600L;
      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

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

   private void exclude(RecipeTreeScreen.MNode n) {
      TeiDisplay d = n.plan.display();
      EXCLUDED.computeIfAbsent(n.item, k -> new HashSet<>()).add(exclusionKey(d));
      if (RESOLUTIONS.get(n.item) == d) {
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
            i = Math.max(i, c.repeat ? 0 : this.height(c));
         }

         return i + 1;
      }
   }

   private RecipeTreeScreen.Volume addNodes(RecipeTreeScreen.MNode n, long count, double factor, int depth) {
      double amount = count * factor;
      if (n.expanded()) {
         RecipeTreeScreen.Volume left = null;
         long runs = (count + n.plan.outputCount() - 1L) / n.plan.outputCount();
         double down = factor / (double)n.plan.outputChance();

         for (RecipeTreeScreen.MNode c : n.children) {
            if (c.repeat) {
               continue;
            }

            RecipeTreeScreen.Volume v = c.part.kept()
               ? this.addNodes(c, Math.max(1L, RecipeTree.ceil(this.kept.getOrDefault(c.item, (double)c.part.count()))), 1.0, depth + 1)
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
      dev.lorp.tei.client.SmoothTextures.draw(() -> this.renderContents(g, mouseX, mouseY));
   }

   private void renderContents(GuiGraphics g, int mouseX, int mouseY) {
      if (this.pendingRebuild) {
         this.pendingRebuild = false;
         this.rebuildTree();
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
      contentW = Math.max(contentW, Math.max(Math.abs(this.lx), Math.abs(this.bx + this.bw)));
      int contentH = this.nodeHeight * 20 + 80;
      int xBound = sw / 2 + contentW;
      this.offX = Mth.clamp(this.offX, (-xBound), xBound);
      this.offY = Mth.clamp(this.offY, -((double)contentH + (double)sh / 2.0 - 20.0), -((double)sh / -2.0 + 20.0));
      int mx = this.treeX(mouseX);
      int my = this.treeY(mouseY);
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
            this.item(g, c.stack(), c.x(), c.y());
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

         this.shown.clear();
         for (RecipeTreeScreen.Node nx : this.nodes) {
            if (nx.x + nx.width >= vl && nx.x - nx.width <= vr && nx.y + 30 >= vt && nx.y - 30 <= vb) {
               this.shown.add(nx);
               RecipeTreeScreen.Hover h = this.renderNode(g, nx, mx, my);
               if (h != null) {
                  hover = h;
               }
            }
         }

         this.batch.flush(g);
         com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
         for (RecipeTreeScreen.CostEntry c : this.costs) {
            amount(g, c.x(), c.y(), c.text(), c.color());
         }

         for (RecipeTreeScreen.Node n : this.shown) {
            TeiDraw.amount(g, n.x + (n.node.plan != null ? 11 : 0) - 8 + n.midOffset, n.y - 8, n.amountText);
         }

         boolean edited = autoResolve && edited();
         boolean autoHover = this.overAuto(mx, my);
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
         int left = this.lx;
         for (RecipeTreeScreen.Node n : this.nodes) {
            left = Math.min(left, n.x - n.width / 2);
         }

         for (int row = 1; row < this.nodeHeight; row++) {
            String num = String.valueOf(row);
            g.drawString(this.font, num, left - 8 - this.font.width(num), row * 40 - 4, -10066330, false);
         }

         int color = this.overBatches(mx, my) ? -8349185 : -1;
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
      if (this.clearArmedAt != 0L && System.currentTimeMillis() - this.clearArmedAt < 3000L) {
         TeiDraw.centered(
            g, this.font, Component.translatableWithFallback("tei.tree.clear_confirm", "Press Ctrl + C again to clear the tree"), this.width / 2, 8, -43691
         );
      }

      if (hover != null) {
         List<Component> lines = new ArrayList<>(getTooltipFromItem(this.minecraft, hover.stack));
         this.addTreeLines(lines, hover);
         TeiDisplay shown = null;
         if (!hasShiftDown()) {
            this.shiftItem = null;
            this.shiftChoice = null;
         }

         if (hasShiftDown() && hover.node != null) {
            shown = this.shiftPick(hover.node.item);
            if (shown != null) {
               lines.add(Component.translatable("tei.tree.auto_pick", shown.category().title()).withStyle(ChatFormatting.AQUA));
               List<TeiDisplay> options = candidates(hover.node.item);
               if (options.size() > 1) {
                  lines.add(
                     Component.translatable("tei.tree.recipe_pick", options.indexOf(shown) + 1, options.size()).withStyle(ChatFormatting.AQUA)
                  );
               }
            } else {
               lines.add(Component.translatable("tei.tree.auto_pick_none").withStyle(ChatFormatting.RED));
            }
         } else if (hover.node != null && hover.node.plan != null) {
            shown = hover.node.plan.display();
            lines.add(Component.translatable("tei.tree.via", shown.category().title()).withStyle(ChatFormatting.GRAY));
         }

         if (hover.node != null && hover.node.part != null && hover.node.part.alts().size() > 1) {
            List<Object> alts = hover.node.part.alts();
            lines.add(
               Component.translatable(isTag(alts) ? "tei.tree.tag_pick" : "tei.tree.alt_pick", alts.indexOf(hover.node.item) + 1, alts.size()).withStyle(ChatFormatting.LIGHT_PURPLE)
            );
         }

         if (hover.node != null) {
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
      } else if (this.root != null && this.overAuto(mx, my)) {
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
            tip.add(Component.translatable("tei.tree.auto_edits", removed, CLEARED.size(), CYCLED.size()).withStyle(ChatFormatting.BLUE));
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
      } else if (this.root != null && this.overBatches(mx, my)) {
         g.renderComponentTooltip(
            this.font,
            List.of(
               Component.translatable("tei.tree.batch", batches), Component.translatable("tei.tree.batch_hint").withStyle(ChatFormatting.GRAY)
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

   private void item(GuiGraphics g, ItemStack stack, int x, int y) {
      if (dev.lorp.tei.client.ModIngredientStacks.isCarrier(stack)) {
         g.renderItem(stack, x, y);
      } else if (!stack.isEmpty()) {
         this.batch.add(stack, x, y);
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
      this.item(g, n.node.stack, sx, sy);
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
      } else if (this.root != null && this.overAuto(amx, amy)) {
         if (button == 1 && edited()) {
            resetEdits();
         } else {
            autoResolve = !autoResolve;
            rememberAuto();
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
            this.exclude(h.node);
            return true;
         } else if (h != null && h.node != null && h.node.plan != null && button == 1 && hasShiftDown()) {
            clearRecipe(h.node.item);
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            this.rebuildTree();
            return true;
         } else if (h != null && h.node != null && button == 0 && hasShiftDown()) {
            TeiDisplay pick = this.shiftPick(h.node.item);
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
         } else if (h != null && button == 0 && h.node != null && h.node.part != null && h.node.part.alts().size() > 1) {
            List<ItemStack> choices = new ArrayList<>();
            for (Object k : h.node.part.alts()) {
               ItemStack st = TreeKey.stack(k);
               if (!st.isEmpty()) {
                  choices.add(st);
               }
            }

            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            if (!RecipeScreen.openAlternatives(choices, h.node.part.alts())) {
               RecipeScreen.openResolve(h.node.stack, h.node.plan != null ? h.node.plan.display() : null);
            }

            return true;
         } else if (h != null && button == 0) {
            ItemStack target = h.node != null ? h.node.stack : h.stack;
            if (!target.isEmpty()) {
               RecipeScreen.openResolve(target, h.node != null && h.node.plan != null ? h.node.plan.display() : null);
            }

            return true;
         } else if (this.root != null && this.overBatches(mx, my)) {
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

   @Nullable
   private static Object pickItem;
   private static Object pickIndex;
   private static int pickInventory = -1;
   private static int pickState = -1;
   private static TeiDisplay pickResult;

   private static TeiDisplay autoPick(Object item) {
      RecipeIndex index = IndexManager.get();
      net.minecraft.client.player.LocalPlayer me = net.minecraft.client.Minecraft.getInstance().player;
      int invTimes = me == null ? -1 : me.getInventory().getTimesChanged();
      if (item.equals(pickItem) && index == pickIndex && invTimes == pickInventory && stateVersion == pickState) {
         return pickResult;
      }

      TeiDisplay result = computeAutoPick(item, index);
      pickItem = item;
      pickIndex = index;
      pickInventory = invTimes;
      pickState = stateVersion;
      pickResult = result;
      return result;
   }

   private static TeiDisplay computeAutoPick(Object item, RecipeIndex index) {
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

         if (w > bestWeight || w == bestWeight && d.category().order() < best.category().order()) {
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

   public static Map<Object, List<Integer>> inventoryDamage() {
      Map<Object, List<Integer>> out = new HashMap<>();
      net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
      if (player != null) {
         for (ItemStack s : player.getInventory().items) {
            if (s.isDamaged()) {
               out.computeIfAbsent(s.getItem(), k -> new ArrayList<>()).add(s.getDamageValue());
            }
         }
      }

      out.values().forEach(l -> l.sort(java.util.Comparator.reverseOrder()));
      return out;
   }

   public record Step(ItemStack stack, @Nullable TeiDisplay display, long remaining, long total, long batches) {
   }

   public static List<Step> remainingSteps(Map<Object, Long> inventory) {
      RecipeTreeScreen.MNode root = buildRoot();
      if (root == null || root.plan == null) {
         return List.of();
      }

      long goalAmount = root.plan.outputCount() * batches;
      RecipeTree.Ledger all = new RecipeTree.Ledger(null, true);
      all.need(root, goalAmount, 1.0);
      RecipeTree.Ledger left = new RecipeTree.Ledger(inventory, true).damaged(inventoryDamage());
      left.need(root, goalAmount, 1.0);
      Map<TeiDisplay, double[]> perRecipe = new LinkedHashMap<>();
      Map<TeiDisplay, Object> outputs = new HashMap<>();
      collectRecipes(root, left.stats, all.stats, perRecipe, outputs);
      List<Step> out = new ArrayList<>();
      List<Entry<TeiDisplay, double[]>> recipes = new ArrayList<>(perRecipe.entrySet());
      java.util.Collections.reverse(recipes);

      for (Entry<TeiDisplay, double[]> e : recipes) {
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
      if (n != null && n.part != null && n.part.kept() || n == null && item != null && this.kept.containsKey(item)) {
         dev.lorp.tei.core.Reuse reuse = this.wearing.get(item);
         lines.add(
            (reuse == dev.lorp.tei.core.Reuse.FUEL
                  ? Component.translatable("tei.tree.fuel")
                  : reuse != null ? Component.translatable("tei.tree.wears", reuse.uses(0)) : Component.translatable("tei.tree.kept"))
               .withStyle(ChatFormatting.GRAY)
         );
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
      this.scrollAcc += dy == 0.0 && hasShiftDown() ? dx : dy;
      int amount = (int)this.scrollAcc;
      this.scrollAcc %= 1.0;
      if (amount == 0) {
         return true;
      } else {
         this.lastMouseX = (int)mouseX;
         this.lastMouseY = (int)mouseY;
         int mx = this.treeX(mouseX);
         int my = this.treeY(mouseY);
         if (this.root != null && this.overLevels(mx, my)) {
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

            return true;
         }

         RecipeTreeScreen.Hover over = this.root != null ? this.hoverAt(mouseX, mouseY) : null;
         if (over != null) {
            if (over.node != null && hasShiftDown()) {
               this.cycleShiftPick(over.node.item, -amount);
            }

            return true;
         } else if (this.root != null && this.overAuto(mx, my)) {
            return true;
         } else if (this.root != null && this.overBatches(mx, my)) {
            long adj = amount;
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
         RecipeTreeScreen.Hover h = this.hoverAt(this.lastMouseX, this.lastMouseY);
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
            long now = System.currentTimeMillis();
            if (goal != null && now - this.clearArmedAt < 3000L) {
               this.clearArmedAt = 0L;
               dropStashedGoal();
               goal = null;
               craftingMode = false;
               changed();
               this.rebuildTree();
            } else {
               this.clearArmedAt = goal != null ? now : 0L;
            }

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

   private record CostEntry(ItemStack stack, String text, int x, int y, int color) {
   }

   enum ProgressState {
      NONE,
      PARTIAL,
      COMPLETED
   }

   private record Hover(ItemStack stack, @Nullable RecipeTreeScreen.MNode node, boolean category) {
   }

   private static final class MNode implements RecipeTree.TreeNode {
      final Object item;
      final ItemStack stack;
      @Nullable
      final RecipeTree.Part part;
      @Nullable
      final RecipeTree.Plan plan;
      final List<RecipeTreeScreen.MNode> children = new ArrayList<>();
      final String path;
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

      boolean repeat;

      boolean expanded() {
         return this.open() && this.children.stream().anyMatch(c -> !c.repeat);
      }

      boolean open() {
         return this.plan != null
            && !this.children.isEmpty()
            && this.depth + 1 < RecipeTreeScreen.levelCap
            && !RecipeTreeScreen.FOLDED.contains(this.path);
      }
   }

   private static final class Node {
      @Nullable
      RecipeTreeScreen.Node parent;
      final RecipeTreeScreen.MNode node;
      int width;
      int x;
      int y;
      final int midOffset;
      final String amountText;

      Node(RecipeTreeScreen.MNode node, double amount, int x, int y) {
         this.node = node;
         this.x = x;
         this.y = y;
         this.amountText = RecipeTree.amountText(node.item, amount);
         this.width = node.plan != null ? 42 : 16;
         int tw = TeiDraw.amountOverflow(this.amountText);
         this.width += tw;
         this.midOffset = tw / -2;
      }
   }

   private static final class Volume {
      final List<int[]> widths = new ArrayList<>();
      final List<RecipeTreeScreen.Node> nodes = new ArrayList<>();

      Volume(RecipeTreeScreen.MNode n, double amount, int y) {
         RecipeTreeScreen.Node head = new RecipeTreeScreen.Node(n, amount, 0, y);
         int l = head.width / 2;
         this.widths.add(new int[]{-l, head.width - l});
         this.nodes.add(head);
      }

      void addHead(RecipeTreeScreen.MNode n, double amount, int y) {
         int hx = (this.widths.getFirst()[0] + this.widths.getFirst()[1]) / 2;
         RecipeTreeScreen.Node head = new RecipeTreeScreen.Node(n, amount, hx, y);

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

   private static boolean isTag(List<Object> alts) {
      Set<net.minecraft.world.item.Item> items = new java.util.HashSet<>();
      for (Object o : alts) {
         if (!(o instanceof net.minecraft.world.item.Item item)) {
            return false;
         }

         items.add(item);
      }

      return dev.lorp.tei.client.TeiTags.exactItems(items) != null;
   }
}
