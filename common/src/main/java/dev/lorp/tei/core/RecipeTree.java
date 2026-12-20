package dev.lorp.tei.core;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.ModIngredientStacks;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import dev.lorp.tei.platform.Services;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class RecipeTree {
   private static final int MAX_DEPTH = 24;
   public static volatile Function<Object, ResourceLocation> defaultRecipe = item -> null;
   private final RecipeIndex index;
   private static final double EPS = 1.0E-6;
   private final Map<Object, TeiDisplay> plans;
   private final Map<Object, RecipeTree.Cost> costCache = new ConcurrentHashMap<>();
   private final Map<Object, Optional<TeiDisplay>> replanned = new ConcurrentHashMap<>();
   private final LongOpenHashSet edges;
   private volatile int visibilityVersion = RecipeVisibility.version();

   RecipeTree(RecipeIndex index) {
      this.index = index;
      List<TeiDisplay> displays = index.displays();
      LongOpenHashSet edges = new LongOpenHashSet();
      this.edges = edges;
      List<Object> outs = new ArrayList<>();
      List<Object> ins = new ArrayList<>();

      for (TeiDisplay dx : displays) {
         if (!dx.usableForRecipeTree()) {
            continue;
         }

         outs.clear();
         ins.clear();

         for (TeiSlot sx : dx.slots()) {
            Object first = sx.stacks().isEmpty() || sx.hidden() && sx.role() != TeiSlot.Role.OUTPUT ? null : TreeKey.of(sx.stacks().getFirst());
            if (first != null) {
               if (sx.role() == TeiSlot.Role.OUTPUT) {
                  outs.add(first);
               } else if (sx.role() == TeiSlot.Role.INPUT) {
                  ins.add(first);
               }
            }
         }

         for (Object in : ins) {
            for (Object o : outs) {
               edges.add(edge(in, o));
            }
         }
      }

      Set<Object> craftable = new ReferenceOpenHashSet();

      for (TeiDisplay d : displays) {
         for (TeiSlot s : d.slots()) {
            if (s.role() == TeiSlot.Role.OUTPUT) {
               for (ItemStack st : s.stacks()) {
                  Object k = TreeKey.of(st);
                  if (k != null) {
                     craftable.add(k);
                  }
               }
            }
         }
      }

      Map<Object, TeiDisplay> computed = new ConcurrentHashMap<>();
      craftable.parallelStream().forEach(item -> {
         TeiDisplay p = choose(item, index, edges, false);
         if (p != null) {
            computed.put(item, p);
         }
      });
      this.plans = new Reference2ObjectOpenHashMap(computed);
   }

   private static long edge(Object from, Object to) {
      return (long)TreeKey.id(from) << 32 | (long)TreeKey.id(to) & 4294967295L;
   }

   @Nullable
   private static TeiDisplay choose(Object item, RecipeIndex index, LongOpenHashSet edges, boolean visibleOnly) {
      for (int i : outputIndices(index, item)) {
         TeiDisplay d = index.displays().get(i);
         if (d.usableForRecipeTree() && (!visibleOnly || index.isVisible(d))) {
            RecipeTree.Plan p = planOf(item, d, false);
            if (p != null) {
               boolean rejected = false;

               for (RecipeTree.Input in : p.inputs()) {
                  if (edges.contains(edge(item, in.item()))
                     || TreeKey.isOre(in.item())) {
                     rejected = true;
                     break;
                  }
               }

               if (!rejected) {
                  return d;
               }
            }
         }
      }

      return null;
   }

   private static int[] outputIndices(RecipeIndex index, Object key) {
      if (key instanceof Item item) {
         return index.outputIndices(item);
      }

      List<TeiDisplay> all = index.displays();
      List<TeiDisplay> rs = index.recipesFor(TreeKey.stack(key));
      it.unimi.dsi.fastutil.ints.IntArrayList out = new it.unimi.dsi.fastutil.ints.IntArrayList(rs.size());
      it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<TeiDisplay> pos = FLUID_POS.get(index);
      if (pos == null) {
         pos = new it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<>(all.size());
         pos.defaultReturnValue(-1);

         for (int i = 0; i < all.size(); i++) {
            pos.put(all.get(i), i);
         }

         FLUID_POS.put(index, pos);
      }

      for (TeiDisplay d : rs) {
         int i = pos.getInt(d);
         if (i >= 0) {
            out.add(i);
         }
      }

      return out.toIntArray();
   }

   private static final Map<RecipeIndex, it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<TeiDisplay>> FLUID_POS =
      new com.google.common.collect.MapMaker().weakKeys().makeMap();

   @Nullable
   public static volatile java.util.function.Function<List<Object>, Object> slotPick;

   public static RecipeTree.Plan planOf(Object item, TeiDisplay d) {
      return planOf(item, d, true);
   }

   @Nullable
   private static dev.lorp.tei.api.TeiMenus.Menu menuOf(TeiDisplay d) {
      try {
         return dev.lorp.tei.api.TeiMenus.get(d.category().id());
      } catch (Throwable t) {
         return null;
      }
   }

   public static boolean alternativeInputs(TeiDisplay d) {
      dev.lorp.tei.api.TeiMenus.Menu m = menuOf(d);
      return m != null && m.alternativeInputs();
   }

   public static List<Object> alternatives(TeiDisplay d) {
      List<Object> out = new ArrayList<>();
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.hidden()) {
            for (ItemStack st : s.stacks()) {
               Object k = TreeKey.of(st);
               if (k != null && !out.contains(k)) {
                  out.add(k);
               }
            }
         }
      }

      return List.copyOf(out);
   }

   @Nullable
   private static RecipeTree.Plan alternativePlan(Object item, TeiDisplay d, boolean full) {
      long out = 0L;
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.OUTPUT) {
            for (ItemStack st : s.stacks()) {
               if (TreeKey.of(st) == item) {
                  out += TreeKey.amount(d, s, st, item);
                  break;
               }
            }
         }
      }

      List<Object> alts = alternatives(d);
      if (out <= 0L || alts.isEmpty() || alts.contains(item)) {
         return null;
      }

      java.util.function.Function<List<Object>, Object> pick = slotPick;
      Object chosen = pick == null ? null : pick.apply(alts);
      if (chosen == null || !alts.contains(chosen)) {
         chosen = alts.getFirst();
      }

      ItemStack rep = ItemStack.EMPTY;
      TeiSlot repSlot = null;
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.hidden()) {
            for (ItemStack st : s.stacks()) {
               if (TreeKey.of(st) == chosen) {
                  rep = st;
                  repSlot = s;
                  break;
               }
            }
         }

         if (repSlot != null) {
            break;
         }
      }

      if (repSlot == null) {
         return null;
      }

      dev.lorp.tei.api.TeiMenus.Menu m = menuOf(d);
      long c;
      if (m != null && m.inputCountIsOutput()) {
         out *= Math.max(1, rep.getCount());
         c = 1L;
      } else {
         c = TreeKey.amount(d, repSlot, rep, chosen);
      }

      List<RecipeTree.Input> inputs = List.of(new RecipeTree.Input(chosen, c));
      if (!full) {
         return new RecipeTree.Plan(d, out, inputs, 1.0F, List.of());
      }

      float[] f = facts(d, repSlot);
      List<Object> shownAlts = alts.size() > 1 ? alts : List.of();
      return new RecipeTree.Plan(d, out, inputs, 1.0F, List.of(new RecipeTree.Part(chosen, c, f[0], false, null, 0L, shownAlts)));
   }

   @Nullable
   private static RecipeTree.Plan planOf(Object item, TeiDisplay d, boolean full) {
      if (item == null || item == ModIngredientStacks.CARRIER) {
         return null;
      }

      if (alternativeInputs(d)) {
         return alternativePlan(item, d, full);
      }

      long out = 0L;
      double produced = 0.0;
      boolean anyInput = false;
      boolean remainders = full && showsRemainders(d);
      Reference2LongLinkedOpenHashMap<Object> inputs = new Reference2LongLinkedOpenHashMap();
      List<RecipeTree.Part> parts = new ArrayList<>();

      for (TeiSlot s : d.slots()) {
         if (s.stacks().isEmpty() || s.hidden() && s.role() != TeiSlot.Role.OUTPUT) {
            continue;
         }

         if (s.role() == TeiSlot.Role.OUTPUT) {
            for (ItemStack st : s.stacks()) {
               if (TreeKey.of(st) == item) {
                  long c = TreeKey.amount(d, s, st, item);
                  out += c;
                  produced += c * (full ? facts(d, s)[0] : 1.0);
                  break;
               }
            }

            continue;
         }

         boolean catalyst = s.role() == TeiSlot.Role.CATALYST;
         if (catalyst && !catalystMark(d, s)) {
            continue;
         }

         for (ItemStack stx : s.stacks()) {
            if (TreeKey.of(stx) == item) {
               return null;
            }
         }

         ItemStack rep = s.stacks().getFirst();
         List<Object> alts = List.of();
         if (full && s.stacks().size() > 1) {
            List<Object> distinct = new ArrayList<>();
            for (ItemStack st : s.stacks()) {
               Object k = TreeKey.of(st);
               if (k != null && !distinct.contains(k)) {
                  distinct.add(k);
               }
            }

            if (distinct.size() > 1) {
               alts = List.copyOf(distinct);
               java.util.function.Function<List<Object>, Object> pick = slotPick;
               Object chosen = pick == null ? null : pick.apply(alts);
               if (chosen != null) {
                  for (ItemStack st : s.stacks()) {
                     if (TreeKey.of(st) == chosen) {
                        rep = st;
                        break;
                     }
                  }
               }
            }
         }

         Object key = TreeKey.of(rep);
         if (key == null) {
            continue;
         }

         anyInput |= !catalyst;
         long c = TreeKey.amount(d, s, rep, key);
         if (!full) {
            if (!catalyst) {
               inputs.addTo(key, c);
            }

            continue;
         }

         float[] f = facts(d, s);
         boolean kept = catalyst || f[1] != 0.0F;
         Object rem = null;
         long remCount = 0L;
         if (!kept && remainders && !TreeKey.isFluid(key) && !TreeKey.isMod(key)) {
            ItemStack r = remainderOf(rep);
            if (!r.isEmpty()) {
               if (r.getItem() == rep.getItem()) {
                  kept = true;
               } else {
                  rem = TreeKey.of(r);
                  remCount = rem != null ? c * r.getCount() : 0L;
               }
            }
         }

         addPart(parts, new RecipeTree.Part(key, c, kept ? 1.0F : f[0], kept, rem, remCount, alts));
         if (!kept) {
            inputs.addTo(key, c);
         }
      }

      if (out <= 0L || !anyInput) {
         return null;
      }

      List<RecipeTree.Input> list = new ArrayList<>(inputs.size());
      inputs.reference2LongEntrySet().forEach(e -> list.add(new RecipeTree.Input(e.getKey(), e.getLongValue())));
      if (!full) {
         return new RecipeTree.Plan(d, out, List.copyOf(list), 1.0F, List.of());
      }

      return new RecipeTree.Plan(d, out, List.copyOf(list), (float)(produced / (double)out), List.copyOf(parts));
   }

   private static void addPart(List<RecipeTree.Part> parts, RecipeTree.Part p) {
      for (int i = 0; i < parts.size(); i++) {
         RecipeTree.Part o = parts.get(i);
         if (o.item() == p.item() && o.kept() == p.kept() && o.chance() == p.chance() && o.remainder() == p.remainder()) {
            parts.set(i, new RecipeTree.Part(o.item(), o.count() + p.count(), o.chance(), o.kept(), o.remainder(), o.remainderCount() + p.remainderCount(), o.alts()));
            return;
         }
      }

      parts.add(p);
   }

   private static final Map<TeiSlot, float[]> FACTS = new com.google.common.collect.MapMaker().weakKeys().concurrencyLevel(4).makeMap();

   private static float[] facts(TeiDisplay d, TeiSlot s) {
      float[] f = FACTS.get(s);
      if (f != null) {
         return f;
      }

      float chance;
      try {
         chance = d.chance(s);
      } catch (Throwable e) {
         chance = 1.0F;
      }

      boolean kept = false;
      if (s.role() == TeiSlot.Role.INPUT) {
         kept = chance <= 0.0F || catalystMark(d, s) || notConsumedNote(d, s);
      }

      if (!(chance > 0.0F) || Float.isInfinite(chance)) {
         chance = 1.0F;
      }

      f = new float[]{chance, kept ? 1.0F : 0.0F};
      FACTS.put(s, f);
      return f;
   }

   private static boolean catalystMark(TeiDisplay d, TeiSlot s) {
      try {
         return d.catalystMark(s);
      } catch (Throwable e) {
         return s.role() == TeiSlot.Role.CATALYST;
      }
   }

   private static boolean showsRemainders(TeiDisplay d) {
      try {
         return d.showsRemainders();
      } catch (Throwable e) {
         return false;
      }
   }

   private static boolean notConsumedNote(TeiDisplay d, TeiSlot s) {
      try {
         for (Component c : d.slotTooltip(s)) {
            if (c.getContents() instanceof TranslatableContents t) {
               String key = t.getKey().toLowerCase(Locale.ROOT);
               if (key.endsWith("notconsumed") || key.endsWith("not_consumed")) {
                  return true;
               }
            }
         }
      } catch (Throwable ignored) {
      }

      return false;
   }

   private static ItemStack remainderOf(ItemStack st) {
      try {
         return Services.PLATFORM.craftingRemainder(st.copyWithCount(1));
      } catch (Throwable e) {
         return ItemStack.EMPTY;
      }
   }

   @Nullable
   public RecipeTree.Plan plan(Object item) {
      ResourceLocation chosen = defaultRecipe.apply(item);
      if (chosen != null) {
         TeiDisplay d = this.index.byRecipeId(chosen);
         if (d != null) {
            RecipeTree.Plan p = planOf(item, d);
            if (p != null) {
               return p;
            }
         }
      }

      TeiDisplay d = this.plans.get(item);
      if (d != null && !this.index.isVisible(d)) {
         this.checkVisibility();
         d = this.replanned.computeIfAbsent(item, i -> Optional.ofNullable(choose(i, this.index, this.edges, true))).orElse(null);
      }

      return d != null ? planOf(item, d) : null;
   }

   private void checkVisibility() {
      int v = RecipeVisibility.version();
      if (v != this.visibilityVersion) {
         this.visibilityVersion = v;
         this.replanned.clear();
         this.costCache.clear();
      }
   }

   public void invalidate() {
      this.costCache.clear();
      this.invalidations++;
   }

   private volatile int invalidations;

   public int invalidations() {
      return this.invalidations;
   }

   public RecipeTree.Cost rawCost(Object item) {
      this.checkVisibility();
      return this.costCache.computeIfAbsent(item, i -> this.cost(i, 1L, null));
   }

   public RecipeTree.Cost cost(Object item, long amount, @Nullable RecipeTree.Plan rootPlan) {
      boolean[] truncated = new boolean[1];
      RecipeTree.TreeNode root = this.resolve(item, rootPlan, 0, new ReferenceOpenHashSet<>(), new int[]{1500}, truncated);
      if (root.plan() == null) {
         return RecipeTree.Cost.NONE;
      }

      RecipeTree.Ledger l = new RecipeTree.Ledger(null, false);
      l.need(root, amount, 1.0);
      RecipeTree.Cost c = l.cost();
      return new RecipeTree.Cost(c.materials(), c.leftovers(), truncated[0]);
   }

   private RecipeTree.TreeNode resolve(Object item, @Nullable RecipeTree.Plan forced, int depth, Set<Object> path, int[] budget, boolean[] truncated) {
      budget[0]--;
      RecipeTree.Plan p = forced != null ? forced : this.plan(item);
      if (p == null) {
         return new RecipeTree.Resolved(item, null, List.of());
      } else if (path.contains(item) || depth >= MAX_DEPTH || budget[0] <= 0) {
         truncated[0] = true;
         return new RecipeTree.Resolved(item, null, List.of());
      }

      path.add(item);
      List<RecipeTree.TreeNode> children = new ArrayList<>(p.parts().size());

      for (RecipeTree.Part part : p.parts()) {
         children.add(this.resolve(part.item(), null, depth + 1, path, budget, truncated));
      }

      path.remove(item);
      return new RecipeTree.Resolved(item, p, children);
   }

   public static String amountText(Object key, double amount) {
      if (isWhole(amount)) {
         return TreeKey.amountText(key, Math.round(amount));
      } else if (TreeKey.isFluid(key)) {
         return "≈" + TreeKey.amountText(key, Math.max(1L, Math.round(amount)));
      } else if (amount < 0.01) {
         return "<0.01";
      } else if (amount < 10.0) {
         return "≈" + trim(String.format(Locale.ROOT, "%.2f", amount));
      } else if (amount < 100.0) {
         return "≈" + trim(String.format(Locale.ROOT, "%.1f", amount));
      } else {
         return "≈" + Math.round(amount);
      }
   }

   private static String trim(String s) {
      return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
   }

   public static boolean isWhole(double v) {
      return Math.abs(v - Math.rint(v)) < EPS;
   }

   public static long ceil(double v) {
      return (long)Math.ceil(v - EPS);
   }

   public static record Cost(List<RecipeTree.Amount> materials, List<RecipeTree.Amount> leftovers, boolean truncated) {
      public static final RecipeTree.Cost NONE = new RecipeTree.Cost(List.of(), List.of(), false);
   }

   public static record Input(Object item, long count) {
   }

   public static record Amount(Object item, double count) {
   }

   public static record Part(Object item, long count, float chance, boolean kept, @Nullable Object remainder, long remainderCount, List<Object> alts) {
   }

   public static record Plan(TeiDisplay display, long outputCount, List<RecipeTree.Input> inputs, float outputChance, List<RecipeTree.Part> parts) {
   }

   public interface TreeNode {
      Object item();

      @Nullable
      RecipeTree.Plan plan();

      List<? extends RecipeTree.TreeNode> children();
   }

   private static record Resolved(Object item, @Nullable RecipeTree.Plan plan, List<RecipeTree.TreeNode> children) implements RecipeTree.TreeNode {
   }

   public static final class Ledger {
      public final Map<Object, Double> raw = new LinkedHashMap<>();
      public final Map<Object, Double> surplus = new LinkedHashMap<>();
      public final Set<Object> kept = new ReferenceOpenHashSet<>();
      @Nullable
      public final Map<RecipeTree.TreeNode, double[]> stats;

      public Ledger(@Nullable Map<Object, Long> stock, boolean track) {
         if (stock != null) {
            stock.forEach((k, v) -> this.surplus.put(k, (double)v));
         }

         this.stats = track ? new java.util.IdentityHashMap<>() : null;
      }

      public void need(RecipeTree.TreeNode n, long amount, double factor) {
         Object item = n.item();
         double desired = amount * factor;
         double[] st = null;
         if (this.stats != null) {
            st = new double[]{desired, 0.0, 0.0};
            this.stats.put(n, st);
         }

         double have = this.surplus.getOrDefault(item, 0.0);
         if (have > EPS) {
            if (have >= desired - EPS) {
               this.take(item, desired);
               if (st != null) {
                  st[1] = desired;
               }

               return;
            }

            this.surplus.remove(item);
            if (st != null) {
               st[1] = have;
            }

            if (factor == 1.0 && isWhole(have)) {
               amount -= Math.round(have);
            } else {
               factor *= (desired - have) / desired;
            }
         }

         RecipeTree.Plan p = n.plan();
         List<? extends RecipeTree.TreeNode> children = n.children();
         if (p == null || children.isEmpty()) {
            this.raw.merge(item, amount * factor, Double::sum);
            return;
         }

         long runs = (amount + p.outputCount() - 1L) / p.outputCount();
         double down = factor / (double)p.outputChance();
         if (st != null) {
            st[2] = runs * down;
         }

         double extra = (double)(runs * p.outputCount() - amount) * factor;
         if (extra > EPS) {
            this.surplus.merge(item, extra, Double::sum);
         }

         List<RecipeTree.Part> parts = p.parts();
         int count = Math.min(parts.size(), children.size());

         for (int i = 0; i < count; i++) {
            RecipeTree.Part part = parts.get(i);
            if (part.kept()) {
               this.keep(children.get(i), part.count());
            } else {
               this.need(children.get(i), runs * part.count(), down * part.chance());
            }
         }

         for (int i = 0; i < count; i++) {
            RecipeTree.Part part = parts.get(i);
            if (!part.kept() && part.remainder() != null && part.remainderCount() > 0L) {
               this.surplus.merge(part.remainder(), runs * part.remainderCount() * down * part.chance(), Double::sum);
            }
         }
      }

      private void keep(RecipeTree.TreeNode n, long count) {
         this.kept.add(n.item());
         this.need(n, count, 1.0);
         this.surplus.merge(n.item(), (double)count, Double::sum);
      }

      private void take(Object item, double amount) {
         double left = this.surplus.getOrDefault(item, 0.0) - amount;
         if (left > EPS) {
            this.surplus.put(item, left);
         } else {
            this.surplus.remove(item);
         }
      }

      public RecipeTree.Cost cost() {
         List<RecipeTree.Amount> materials = new ArrayList<>(this.raw.size());
         this.raw.forEach((k, v) -> {
            if (v > EPS) {
               materials.add(new RecipeTree.Amount(k, v));
            }
         });
         materials.sort((a, b) -> Double.compare(b.count(), a.count()));
         List<RecipeTree.Amount> left = new ArrayList<>();
         this.surplus.forEach((k, v) -> {
            if (v > EPS) {
               left.add(new RecipeTree.Amount(k, v));
            }
         });
         return new RecipeTree.Cost(Collections.unmodifiableList(materials), Collections.unmodifiableList(left), false);
      }
   }
}
