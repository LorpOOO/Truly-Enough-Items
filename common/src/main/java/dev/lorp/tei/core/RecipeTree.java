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
   public static volatile Function<Item, ResourceLocation> defaultRecipe = item -> null;
   private final RecipeIndex index;
   private final Map<Item, RecipeTree.Plan> plans;
   private final Map<Item, RecipeTree.Cost> costCache = new ConcurrentHashMap<>();
   private final Map<Item, Optional<RecipeTree.Plan>> replanned = new ConcurrentHashMap<>();
   // Filled once in the constructor, then only read (also from parallel streams), so a plain primitive set is enough.
   private final LongOpenHashSet edges;
   private static final TagKey<Item> ORES = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "ores"));
   private volatile int visibilityVersion = RecipeVisibility.version();

   RecipeTree(RecipeIndex index) {
      this.index = index;
      List<TeiDisplay> displays = index.displays();
      LongOpenHashSet edges = new LongOpenHashSet();
      this.edges = edges;
      List<Item> outs = new ArrayList<>();
      List<Item> ins = new ArrayList<>();

      for (TeiDisplay dx : displays) {
         if (!dx.usableForRecipeTree()) {
            continue;
         }

         outs.clear();
         ins.clear();

         for (TeiSlot sx : dx.slots()) {
            if (!sx.stacks().isEmpty()) {
               Item first = sx.stacks().getFirst().getItem();
               if (sx.role() == TeiSlot.Role.OUTPUT) {
                  outs.add(first);
               } else if (sx.role() == TeiSlot.Role.INPUT) {
                  ins.add(first);
               }
            }
         }

         for (Item in : ins) {
            for (Item o : outs) {
               edges.add(edge(in, o));
            }
         }
      }

      Set<Item> craftable = new ReferenceOpenHashSet();

      for (TeiDisplay d : displays) {
         for (TeiSlot s : d.slots()) {
            if (s.role() == TeiSlot.Role.OUTPUT) {
               for (ItemStack st : s.stacks()) {
                  craftable.add(st.getItem());
               }
            }
         }
      }

      Map<Item, RecipeTree.Plan> computed = new ConcurrentHashMap<>();
      craftable.parallelStream().forEach(item -> {
         RecipeTree.Plan p = choose(item, index, edges, false);
         if (p != null) {
            computed.put(item, p);
         }
      });
      this.plans = new Reference2ObjectOpenHashMap(computed);
   }

   private static long edge(Item from, Item to) {
      return (long)BuiltInRegistries.ITEM.getId(from) << 32 | (long)BuiltInRegistries.ITEM.getId(to) & 4294967295L;
   }

   private static RecipeTree.Plan choose(Item item, RecipeIndex index, LongOpenHashSet edges, boolean visibleOnly) {
      for (int i : index.outputIndices(item)) {
         TeiDisplay d = index.displays().get(i);
         if (d.usableForRecipeTree() && (!visibleOnly || index.isVisible(d))) {
            RecipeTree.Plan p = planOf(item, d);
            if (p != null) {
               boolean rejected = false;

               for (RecipeTree.Input in : p.inputs()) {
                  if (edges.contains(edge(item, in.item()))
                     || in.item().builtInRegistryHolder().is(ORES)) {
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

   public static RecipeTree.Plan planOf(Item item, TeiDisplay d) {
      if (item == ModIngredientStacks.CARRIER) {
         return null;
      } else {
         long out = 0L;
         Reference2LongLinkedOpenHashMap<Item> inputs = new Reference2LongLinkedOpenHashMap();

         for (TeiSlot s : d.slots()) {
            if (!s.stacks().isEmpty()) {
               if (s.role() == TeiSlot.Role.OUTPUT) {
                  for (ItemStack st : s.stacks()) {
                     if (st.getItem() == item) {
                        out += s.amount() > 0 ? (long)s.amount() : (long)st.getCount();
                        break;
                     }
                  }
               } else if (s.role() == TeiSlot.Role.INPUT) {
                  for (ItemStack stx : s.stacks()) {
                     if (stx.getItem() == item) {
                        return null;
                     }
                  }

                  ItemStack rep = s.stacks().getFirst();
                  if (!rep.is(ModIngredientStacks.CARRIER) || !ModIngredientStacks.isCarrier(rep)) {
                     inputs.addTo(rep.getItem(), s.amount() > 0 ? (long)s.amount() : (long)Math.max(1, rep.getCount()));
                  }
               }
            }
         }

         if (out > 0L && !inputs.isEmpty()) {
            List<RecipeTree.Input> list = new ArrayList<>(inputs.size());
            inputs.reference2LongEntrySet().forEach(e -> list.add(new RecipeTree.Input((Item)e.getKey(), e.getLongValue())));
            return new RecipeTree.Plan(d, out, List.copyOf(list));
         } else {
            return null;
         }
      }
   }

   public RecipeTree.Plan plan(Item item) {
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

   public RecipeTree.Cost rawCost(Item item) {
      this.checkVisibility();
      return this.costCache.computeIfAbsent(item, this::compute);
   }

   public RecipeTree.Cost cost(Item item, long amount, RecipeTree.Plan rootPlan) {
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

   private RecipeTree.Cost compute(Item item) {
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

   public static record Input(Item item, long count) {
   }

   public static record Plan(TeiDisplay display, long outputCount, List<RecipeTree.Input> inputs) {
   }

   private final class Walk {
      final Reference2LongLinkedOpenHashMap<Item> raw = new Reference2LongLinkedOpenHashMap();
      final Reference2LongOpenHashMap<Item> surplus = new Reference2LongOpenHashMap();
      final Set<Item> path = new ReferenceOpenHashSet();
      boolean truncated;
      Item rootItem;
      RecipeTree.Plan rootPlan;

      RecipeTree.Cost result() {
         List<RecipeTree.Input> list = new ArrayList<>(this.raw.size());
         this.raw.reference2LongEntrySet().forEach(e -> list.add(new RecipeTree.Input((Item)e.getKey(), e.getLongValue())));
         list.sort((a, b) -> Long.compare(b.count(), a.count()));
         List<RecipeTree.Input> left = new ArrayList<>();
         this.surplus.reference2LongEntrySet().forEach(e -> {
            if (e.getLongValue() > 0L) {
               left.add(new RecipeTree.Input((Item)e.getKey(), e.getLongValue()));
            }
         });
         return new RecipeTree.Cost(Collections.unmodifiableList(list), Collections.unmodifiableList(left), this.truncated);
      }

      void need(Item item, long amount, int depth) {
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
