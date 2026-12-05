package dev.lorp.tei.core;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.ModIngredientStacks;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class RecipeTree {
   private static final int MAX_DEPTH = 24;
   /** Keys are {@link TreeKey}s: an Item, or a Fluid for fluid carrier stacks. */
   public static volatile Function<Object, ResourceLocation> defaultRecipe = item -> null;
   private final RecipeIndex index;
   private final Map<Object, RecipeTree.Plan> plans;
   private final Map<Object, RecipeTree.Cost> costCache = new ConcurrentHashMap<>();
   private final Map<Object, Optional<RecipeTree.Plan>> replanned = new ConcurrentHashMap<>();
   // Filled once in the constructor, then only read (also from parallel streams), so a plain primitive set is enough.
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
            Object first = sx.stacks().isEmpty() ? null : TreeKey.of(sx.stacks().getFirst());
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

      Map<Object, RecipeTree.Plan> computed = new ConcurrentHashMap<>();
      craftable.parallelStream().forEach(item -> {
         RecipeTree.Plan p = choose(item, index, edges, false);
         if (p != null) {
            computed.put(item, p);
         }
      });
      this.plans = new Reference2ObjectOpenHashMap(computed);
   }

   private static long edge(Object from, Object to) {
      return (long)TreeKey.id(from) << 32 | (long)TreeKey.id(to) & 4294967295L;
   }

   private static RecipeTree.Plan choose(Object item, RecipeIndex index, LongOpenHashSet edges, boolean visibleOnly) {
      for (int i : outputIndices(index, item)) {
         TeiDisplay d = index.displays().get(i);
         if (d.usableForRecipeTree() && (!visibleOnly || index.isVisible(d))) {
            RecipeTree.Plan p = planOf(item, d);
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
                  return p;
               }
            }
         }
      }

      return null;
   }

   /** Displays that output {@code key}: by item, or by the fluid's carrier stack. */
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

   public static RecipeTree.Plan planOf(Object item, TeiDisplay d) {
      if (item == null || item == ModIngredientStacks.CARRIER) {
         return null;
      } else {
         long out = 0L;
         Reference2LongLinkedOpenHashMap<Object> inputs = new Reference2LongLinkedOpenHashMap();

         for (TeiSlot s : d.slots()) {
            if (!s.stacks().isEmpty()) {
               if (s.role() == TeiSlot.Role.OUTPUT) {
                  for (ItemStack st : s.stacks()) {
                     if (TreeKey.of(st) == item) {
                        out += TreeKey.amount(d, s, st, item);
                        break;
                     }
                  }
               } else if (s.role() == TeiSlot.Role.INPUT) {
                  for (ItemStack stx : s.stacks()) {
                     if (TreeKey.of(stx) == item) {
                        return null;
                     }
                  }

                  ItemStack rep = s.stacks().getFirst();
                  Object key = TreeKey.of(rep);
                  if (key != null) {
                     inputs.addTo(key, TreeKey.amount(d, s, rep, key));
                  }
               }
            }
         }

         if (out > 0L && !inputs.isEmpty()) {
            List<RecipeTree.Input> list = new ArrayList<>(inputs.size());
            inputs.reference2LongEntrySet().forEach(e -> list.add(new RecipeTree.Input(e.getKey(), e.getLongValue())));
            return new RecipeTree.Plan(d, out, List.copyOf(list));
         } else {
            return null;
         }
      }
   }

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

      RecipeTree.Plan p = this.plans.get(item);
      if (p != null && !this.index.isVisible(p.display())) {
         this.checkVisibility();
         return this.replanned.computeIfAbsent(item, i -> Optional.ofNullable(choose(i, this.index, this.edges, true))).orElse(null);
      } else {
         return p;
      }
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
   }

   public RecipeTree.Cost rawCost(Object item) {
      this.checkVisibility();
      return this.costCache.computeIfAbsent(item, this::compute);
   }

   public RecipeTree.Cost cost(Object item, long amount, RecipeTree.Plan rootPlan) {
      RecipeTree.Walk w = new RecipeTree.Walk();
      w.rootItem = item;
      w.rootPlan = rootPlan;
      if (rootPlan == null && this.plan(item) == null) {
         return RecipeTree.Cost.NONE;
      } else {
         w.need(item, amount, 0);
         return w.result();
      }
   }

   private RecipeTree.Cost compute(Object item) {
      if (this.plan(item) == null) {
         return RecipeTree.Cost.NONE;
      } else {
         RecipeTree.Walk w = new RecipeTree.Walk();
         w.need(item, 1L, 0);
         return w.result();
      }
   }

   public static record Cost(List<RecipeTree.Input> materials, List<RecipeTree.Input> leftovers, boolean truncated) {
      public static final RecipeTree.Cost NONE = new RecipeTree.Cost(List.of(), List.of(), false);
   }

   /** {@code item} is a {@link TreeKey}: an Item, or a Fluid (count in mB). */
   public static record Input(Object item, long count) {
   }

   public static record Plan(TeiDisplay display, long outputCount, List<RecipeTree.Input> inputs) {
   }

   private final class Walk {
      final Reference2LongLinkedOpenHashMap<Object> raw = new Reference2LongLinkedOpenHashMap();
      final Reference2LongOpenHashMap<Object> surplus = new Reference2LongOpenHashMap();
      final Set<Object> path = new ReferenceOpenHashSet();
      boolean truncated;
      Object rootItem;
      RecipeTree.Plan rootPlan;

      RecipeTree.Cost result() {
         List<RecipeTree.Input> list = new ArrayList<>(this.raw.size());
         this.raw.reference2LongEntrySet().forEach(e -> list.add(new RecipeTree.Input(e.getKey(), e.getLongValue())));
         list.sort((a, b) -> Long.compare(b.count(), a.count()));
         List<RecipeTree.Input> left = new ArrayList<>();
         this.surplus.reference2LongEntrySet().forEach(e -> {
            if (e.getLongValue() > 0L) {
               left.add(new RecipeTree.Input(e.getKey(), e.getLongValue()));
            }
         });
         return new RecipeTree.Cost(Collections.unmodifiableList(list), Collections.unmodifiableList(left), this.truncated);
      }

      void need(Object item, long amount, int depth) {
         long have = this.surplus.getLong(item);
         if (have > 0L) {
            long use = Math.min(have, amount);
            this.surplus.put(item, have - use);
            amount -= use;
            if (amount == 0L) {
               return;
            }
         }

         RecipeTree.Plan p = depth == 0 && item == this.rootItem && this.rootPlan != null ? this.rootPlan : RecipeTree.this.plan(item);
         if (p != null && !this.path.contains(item) && depth < 24) {
            long crafts = (amount + p.outputCount() - 1L) / p.outputCount();
            long extra = crafts * p.outputCount() - amount;
            if (extra > 0L) {
               this.surplus.addTo(item, extra);
            }

            this.path.add(item);

            for (RecipeTree.Input in : p.inputs()) {
               this.need(in.item(), in.count() * crafts, depth + 1);
            }

            this.path.remove(item);
         } else {
            if (p != null) {
               this.truncated = true;
            }

            this.raw.addTo(item, amount);
         }
      }
   }
}
