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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class RecipeTreeScreen extends Screen {
   // Translatable components resolve against the current language at draw time, so sharing them is invisible.
   private static final Component TOTAL_COST = Component.translatable("tei.tree.total_cost");
   private static final Component LEFTOVERS = Component.translatable("tei.tree.leftovers");
   private static final Component AUTO_SHORT = Component.translatable("tei.tree.auto_short");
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
   private static final Map<Item, TeiDisplay> RESOLUTIONS = new HashMap<>();
   private final Screen parent;
   @Nullable
   private RecipeTreeScreen.MNode root;
   private List<RecipeTreeScreen.Node> nodes = List.of();
   private final List<RecipeTreeScreen.CostEntry> costs = new ArrayList<>();
   private boolean hasLeftovers;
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
   private int mx0;
   private int my0;
   private final Map<RecipeTreeScreen.MNode, ProgressState> progress = new java.util.IdentityHashMap<>();

   public static void onIndexSwap() {
      RecipeIndex index = IndexManager.get();
      if (!loaded) {
         loaded = true;
         load(index);
      }

      if (goal != null) {
         TeiDisplay now = goal.id() != null ? index.byRecipeId(goal.id()) : null;
         if (now == null) {
            goal = null;
            goalStack = ItemStack.EMPTY;
            FOLDED.clear();
            RESOLUTIONS.clear();
            return;
         }

         goal = now;
      }

      Iterator<Entry<Item, TeiDisplay>> it = RESOLUTIONS.entrySet().iterator();

      while (it.hasNext()) {
         Entry<Item, TeiDisplay> e = it.next();
         TeiDisplay now = e.getValue().id() != null ? index.byRecipeId(e.getValue().id()) : null;
         if (now == null) {
            it.remove();
         } else {
            e.setValue(now);
         }
      }

      if (goal == null) {
         FOLDED.clear();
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
            o.addProperty("item", BuiltInRegistries.ITEM.getKey(goalStack.getItem()).toString());
            o.addProperty("batches", batches);
            o.addProperty("crafting", craftingMode);
         }

         o.addProperty("auto", autoResolve);
         com.google.gson.JsonObject res = new com.google.gson.JsonObject();
         RESOLUTIONS.forEach((item, d) -> {
            if (d.id() != null) {
               res.addProperty(BuiltInRegistries.ITEM.getKey(item).toString(), d.id().toString());
            }
         });
         o.add("resolutions", res);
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
               net.minecraft.resources.ResourceLocation itemId = net.minecraft.resources.ResourceLocation.tryParse(e.getKey());
               net.minecraft.resources.ResourceLocation recipeId = net.minecraft.resources.ResourceLocation.tryParse(e.getValue().getAsString());
               if (itemId != null && recipeId != null && BuiltInRegistries.ITEM.containsKey(itemId)) {
                  TeiDisplay d = index.byRecipeId(recipeId);
                  if (d != null) {
                     RESOLUTIONS.put(BuiltInRegistries.ITEM.get(itemId), d);
                  }
               }
            }
         }

         if (o.has("goal") && o.has("item")) {
            net.minecraft.resources.ResourceLocation recipeId = net.minecraft.resources.ResourceLocation.tryParse(o.get("goal").getAsString());
            net.minecraft.resources.ResourceLocation itemId = net.minecraft.resources.ResourceLocation.tryParse(o.get("item").getAsString());
            TeiDisplay d = recipeId != null ? index.byRecipeId(recipeId) : null;
            if (d != null && itemId != null && BuiltInRegistries.ITEM.containsKey(itemId)) {
               goal = d;
               goalStack = new ItemStack(BuiltInRegistries.ITEM.get(itemId));
               batches = o.has("batches") ? Math.max(1L, o.get("batches").getAsLong()) : 1L;
               craftingMode = o.has("crafting") && o.get("crafting").getAsBoolean();
            }
         }
      } catch (Exception e) {
         dev.lorp.tei.TrulyEnoughItems.LOGGER.warn("[TEI] Could not read recipe tree from {}", f, e);
      }
   }

   public static void setResolution(Item item, @Nullable TeiDisplay recipe) {
      if (recipe == null) {
         RESOLUTIONS.remove(item);
      } else {
         RESOLUTIONS.put(item, recipe);
      }

      if (recipe != null && goal != null && item == goalStack.getItem()) {
         goal = recipe;
      }

      changed();
   }

   public static void setGoal(TeiDisplay display, ItemStack stack) {
      if (goal != display) {
         FOLDED.clear();
         RESOLUTIONS.clear();
      }

      goal = display;
      goalStack = stack.copyWithCount(1);
      batches = 1L;
      changed();
   }

   public static boolean isGoal(TeiDisplay d) {
      return goal == d;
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
         RecipeTree.Plan rootPlan = RecipeTree.planOf(goalStack.getItem(), goal);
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

      RecipeTree.Plan rootPlan = RecipeTree.planOf(goalStack.getItem(), goal);
      if (rootPlan == null) {
         return null;
      }

      return build(IndexManager.get().tree(), goalStack.getItem(), rootPlan.outputCount(), rootPlan, 0, new HashSet<>(), "", new int[]{1500});
   }

   private static RecipeTreeScreen.MNode build(
      RecipeTree tree, Item item, long amount, @Nullable RecipeTree.Plan forced, int depth, Set<Item> path, String parentPath, int[] budget
   ) {
      String p = Integer.toHexString(31 * parentPath.hashCode() + BuiltInRegistries.ITEM.getId(item)) + ":" + depth;
      budget[0]--;
      TeiDisplay chosen = forced == null ? RESOLUTIONS.get(item) : null;
      RecipeTree.Plan plan = forced != null
         ? forced
         : (chosen != null ? RecipeTree.planOf(item, chosen) : (!autoResolve && DefaultRecipes.get(item) == null ? null : tree.plan(item)));
      if (plan != null && !path.contains(item) && depth < 16 && budget[0] > 0) {
         RecipeTreeScreen.MNode n = new RecipeTreeScreen.MNode(item, amount, plan, p);
         path.add(item);

         for (RecipeTree.Input in : plan.inputs()) {
            n.children.add(build(tree, in.item(), in.count(), null, depth + 1, path, p, budget));
         }

         path.remove(item);
         return n;
      } else {
         return new RecipeTreeScreen.MNode(item, amount, null, p);
      }
   }

   private void relayout() {
      if (this.root != null) {
         RecipeTreeScreen.Volume v = this.addNodes(this.root, batches, 1L, 0);
         int center = (v.maxRight() + v.minLeft()) / 2;

         for (RecipeTreeScreen.Node n : v.nodes) {
            n.x -= center;
         }

         this.nodes = v.nodes;
         RecipeTreeScreen.Node head = this.nodes.getFirst();
         this.bw = this.font.width("x" + batches) + 12;
         this.bh = 22;
         this.bx = head.x + head.width / 2 + 6;
         this.aw = this.font.width(Component.translatable("tei.tree.auto_short")) + 10;
         this.ax = head.x - head.width / 2 - 6 - this.aw;
         this.by = head.y - 10;
         this.nodeHeight = this.height(this.root);
         this.costs.clear();
         this.progress.clear();
         RecipeTree.Plan rootPlan = this.root.plan;
         RecipeTree.Cost cost = this.costOf(rootPlan.outputCount() * batches);
         int cy = this.nodeHeight * 20 * 2;
         Map<Item, Long> remaining = null;
         if (craftingMode) {
            Map<Item, Long> raw = new LinkedHashMap<>();
            Map<RecipeTreeScreen.MNode, long[]> stats = new java.util.IdentityHashMap<>();
            walk(this.root, rootPlan.outputCount() * batches, raw, inventory(), stats);
            remaining = raw;
            fillProgress(this.root, stats, this.progress);
         }

         this.layoutRow(cost.materials(), cy, remaining);
         this.layoutRow(cost.leftovers(), cy + 40, null);
         this.hasLeftovers = !cost.leftovers().isEmpty();
         this.mx0 = this.font.width(TOTAL_COST) / 2 + 4;
         this.my0 = cy - 20;
      }
   }

   private void layoutRow(List<RecipeTree.Input> list, int cy, @Nullable Map<Item, Long> remaining) {
      List<RecipeTreeScreen.CostEntry> row = new ArrayList<>();
      int cx = 0;

      for (RecipeTree.Input in : list) {
         String t = String.valueOf(in.count());
         int color = -1;
         if (remaining != null) {
            long done = in.count() - remaining.getOrDefault(in.item(), 0L);
            if (done < in.count()) {
               t = Math.max(0L, done) + "/" + in.count();
               color = -43691;
            }
         }

         row.add(new RecipeTreeScreen.CostEntry(new ItemStack(in.item()), t, cx, cy, color));
         cx += 24 + TeiDraw.amountOverflow(t);
      }

      int off = (cx - 8) / 2;

      for (RecipeTreeScreen.CostEntry e : row) {
         this.costs.add(new RecipeTreeScreen.CostEntry(e.stack(), e.text(), e.x() - off, e.y(), e.color()));
      }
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

   private RecipeTreeScreen.Volume addNodes(RecipeTreeScreen.MNode n, long multiplier, long divisor, int depth) {
      long amount = n.amount * (long)Math.ceil((double)multiplier / (double)divisor);
      if (n.expanded()) {
         RecipeTreeScreen.Volume left = null;

         for (RecipeTreeScreen.MNode c : n.children) {
            RecipeTreeScreen.Volume v = this.addNodes(c, amount, n.plan.outputCount(), depth + 1);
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

         boolean autoHover = mx >= this.ax && mx < this.ax + this.aw && my >= this.by && my < this.by + this.bh;
         int ac = autoHover ? -8414721 : (autoResolve ? -11141291 : -1);
         int ay0 = this.by + 2;
         int ay1 = this.by + this.bh - 3;
         line(g, this.ax, ay0, this.ax + this.aw - 1, ay0, ac);
         line(g, this.ax, ay1, this.ax + this.aw - 1, ay1, ac);
         line(g, this.ax, ay0, this.ax, ay1, ac);
         line(g, this.ax + this.aw - 1, ay0, this.ax + this.aw - 1, ay1, ac);
         Component autoText = AUTO_SHORT;
         g.drawString(this.font, autoText, this.ax + 5, this.by + this.bh / 2 - 4, autoResolve ? -11141291 : -5592406, true);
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
         TeiDisplay shown = null;
         if (hasShiftDown() && hover.node != null) {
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

         lines.add(Component.translatable("tei.tree.click_hint").withStyle(ChatFormatting.DARK_GRAY));
         lines.add(Component.translatable("tei.tree.shift_hint").withStyle(ChatFormatting.DARK_GRAY));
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
      } else if (this.root != null && amx >= this.ax && amx < this.ax + this.aw && amy >= this.by && amy < this.by + this.bh) {
         autoResolve = !autoResolve;
         changed();
         this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
         this.rebuildTree();
         return true;
      } else {
         int mx = this.treeX(mouseX);
         int my = this.treeY(mouseY);
         RecipeTreeScreen.Hover h = this.hoverAt(mouseX, mouseY);
         if (h != null && h.node != null && h.node.plan != null && button == 1 && hasShiftDown()) {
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
   private static TeiDisplay autoPick(Item item) {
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

      for (TeiDisplay d : index.recipesFor(new ItemStack(item))) {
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

   private static ProgressState fillProgress(RecipeTreeScreen.MNode n, Map<RecipeTreeScreen.MNode, long[]> stats, Map<RecipeTreeScreen.MNode, ProgressState> out) {
      long[] st = stats.get(n);
      ProgressState ps = ProgressState.NONE;
      if (st != null && st[0] > 0L && st[1] >= st[0]) {
         ps = ProgressState.COMPLETED;
      } else if (st != null && st[1] > 0L) {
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
   public static Map<Item, Long> inventory() {
      Map<Item, Long> inv = new HashMap<>();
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
   public static List<Step> remainingSteps(Map<Item, Long> inventory) {
      RecipeTreeScreen.MNode root = buildRoot();
      if (root == null || root.plan == null) {
         return List.of();
      }

      long goalAmount = root.plan.outputCount() * batches;
      Map<Item, Long> raw0 = new LinkedHashMap<>();
      Map<RecipeTreeScreen.MNode, long[]> st0 = new java.util.IdentityHashMap<>();
      walk(root, goalAmount, raw0, new HashMap<>(), st0);
      Map<Item, Long> raw = new LinkedHashMap<>();
      Map<RecipeTreeScreen.MNode, long[]> st = new java.util.IdentityHashMap<>();
      walk(root, goalAmount, raw, new HashMap<>(inventory), st);
      Map<TeiDisplay, long[]> perRecipe = new LinkedHashMap<>();
      Map<TeiDisplay, Item> outputs = new HashMap<>();
      collectRecipes(root, st, st0, perRecipe, outputs);
      List<Step> out = new ArrayList<>();
      List<Entry<TeiDisplay, long[]>> recipes = new ArrayList<>(perRecipe.entrySet());
      java.util.Collections.reverse(recipes);

      for (Entry<TeiDisplay, long[]> e : recipes) {
         long[] v = e.getValue();
         if (v[0] > 0L) {
            out.add(new Step(new ItemStack(outputs.get(e.getKey())), e.getKey(), v[0], Math.max(v[0], v[1]), v[2]));
         }
      }

      if (out.isEmpty()) {
         return List.of();
      }

      raw.forEach((item, left) -> {
         if (left > 0L) {
            out.add(new Step(new ItemStack(item), null, left, Math.max(left, raw0.getOrDefault(item, left)), 0L));
         }
      });
      return out;
   }

   private static void collectRecipes(
      RecipeTreeScreen.MNode n,
      Map<RecipeTreeScreen.MNode, long[]> st,
      Map<RecipeTreeScreen.MNode, long[]> st0,
      Map<TeiDisplay, long[]> out,
      Map<TeiDisplay, Item> outputs
   ) {
      if (n.plan != null && !n.children.isEmpty()) {
         TeiDisplay d = n.plan.display();
         long[] now = st.get(n);
         long[] orig = st0.get(n);
         long per = n.plan.outputCount();
         long[] acc = out.computeIfAbsent(d, k -> new long[3]);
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

   private RecipeTree.Cost costOf(long amount) {
      Map<Item, Long> raw = new LinkedHashMap<>();
      Map<Item, Long> surplus = new HashMap<>();
      walk(this.root, amount, raw, surplus, null);
      List<RecipeTree.Input> materials = new ArrayList<>();
      List<RecipeTree.Input> leftovers = new ArrayList<>();
      raw.forEach((i, c) -> materials.add(new RecipeTree.Input(i, c)));
      surplus.forEach((i, c) -> {
         if (c > 0L) {
            leftovers.add(new RecipeTree.Input(i, c));
         }
      });
      materials.sort((a, b) -> Long.compare(b.count(), a.count()));
      return new RecipeTree.Cost(materials, leftovers, false);
   }

   private static void walk(
      RecipeTreeScreen.MNode n, long amount, Map<Item, Long> raw, Map<Item, Long> surplus, @Nullable Map<RecipeTreeScreen.MNode, long[]> stats
   ) {
      long[] st = null;
      if (stats != null) {
         st = new long[3];
         st[0] = amount;
         stats.put(n, st);
      }

      long have = surplus.getOrDefault(n.item, 0L);
      if (have > 0L) {
         long use = Math.min(have, amount);
         surplus.put(n.item, have - use);
         amount -= use;
         if (st != null) {
            st[1] = use;
         }

         if (amount == 0L) {
            return;
         }
      }

      if (n.plan != null && !n.children.isEmpty()) {
         long out = n.plan.outputCount();
         long crafts = (amount + out - 1L) / out;
         long extra = crafts * out - amount;
         if (st != null) {
            st[2] = crafts;
         }

         if (extra > 0L) {
            surplus.merge(n.item, extra, Long::sum);
         }

         for (RecipeTreeScreen.MNode c : n.children) {
            walk(c, c.amount * crafts, raw, surplus, stats);
         }
      } else {
         raw.merge(n.item, amount, Long::sum);
      }
   }

   private long idealBatch() {
      RecipeTree tree = IndexManager.get().tree();
      long best = 1L;
      long bestLeft = Long.MAX_VALUE;

      for (long b = 1L; b <= 64L; b++) {
         RecipeTree.Cost c = this.costOf(this.root.plan.outputCount() * b);
         long left = c.leftovers().stream().mapToLong(RecipeTree.Input::count).sum();
         if (left < bestLeft) {
            bestLeft = left;
            best = b;
            if (left == 0L) {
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
      this.minecraft.setScreen(this.parent);
   }

   private Map<Item, Long> lastInventory = Map.of();

   public void tick() {
      if (craftingMode && this.root != null && this.minecraft.player != null && this.minecraft.player.tickCount % 10 == 0) {
         Map<Item, Long> inv = inventory();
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

   private static final class MNode {
      final Item item;
      final ItemStack stack;
      final long amount;
      @Nullable
      final RecipeTree.Plan plan;
      final List<RecipeTreeScreen.MNode> children = new ArrayList<>();
      final String path;

      MNode(Item item, long amount, @Nullable RecipeTree.Plan plan, String path) {
         this.item = item;
         this.stack = new ItemStack(item);
         this.amount = amount;
         this.plan = plan;
         this.path = path;
      }

      boolean expanded() {
         return this.plan != null && !this.children.isEmpty() && !RecipeTreeScreen.FOLDED.contains(this.path);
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
      final long amount;
      final String amountText;

      Node(RecipeTreeScreen.MNode node, long amount, int x, int y) {
         this.node = node;
         this.amount = amount;
         this.x = x;
         this.y = y;
         this.amountText = String.valueOf(amount);
         this.width = node.plan != null ? 42 : 16;
         int tw = TeiDraw.amountOverflow(this.amountText);
         this.width += tw;
         this.midOffset = tw / -2;
      }
   }

   private final class Volume {
      final List<int[]> widths = new ArrayList<>();
      final List<RecipeTreeScreen.Node> nodes = new ArrayList<>();

      Volume(RecipeTreeScreen.MNode n, long amount, int y) {
         RecipeTreeScreen.Node head = RecipeTreeScreen.this.new Node(n, amount, 0, y);
         int l = head.width / 2;
         this.widths.add(new int[]{-l, head.width - l});
         this.nodes.add(head);
      }

      void addHead(RecipeTreeScreen.MNode n, long amount, int y) {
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
