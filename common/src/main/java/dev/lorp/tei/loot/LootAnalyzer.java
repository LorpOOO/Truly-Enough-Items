package dev.lorp.tei.loot;

import dev.lorp.tei.TrulyEnoughItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.CompositeEntryBase;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.entries.TagEntry;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemKilledByPlayerCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithEnchantedBonusCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.world.level.storage.loot.providers.number.BinomialDistributionGenerator;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

public final class LootAnalyzer {
   private static final int MAX_NESTING = 4;

   private LootAnalyzer() {
   }

   public static List<LootInfo> analyze(MinecraftServer server) {
      long start = System.nanoTime();
      net.minecraft.server.ReloadableServerRegistries.Holder regs = server.reloadableRegistries();
      Map<ResourceLocation, ResourceLocation> blockOf = new HashMap<>();

      for (Block b : BuiltInRegistries.BLOCK) {
         ResourceKey<LootTable> key = b.getLootTable();
         if (key != null) {
            blockOf.putIfAbsent(key.location(), BuiltInRegistries.BLOCK.getKey(b));
         }
      }

      Map<ResourceLocation, ResourceLocation> entityOf = new HashMap<>();

      for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
         ResourceKey<LootTable> key = t.getDefaultLootTable();
         if (key != null) {
            entityOf.putIfAbsent(key.location(), BuiltInRegistries.ENTITY_TYPE.getKey(t));
         }
      }

      List<LootInfo> out = new ArrayList<>();

      for (ResourceLocation id : regs.getKeys(Registries.LOOT_TABLE)) {
         try {
            LootTable table = regs.getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
            if (table != LootTable.EMPTY) {
               List<LootInfo.Drop> drops = drops(regs, table, 0);
               if (!drops.isEmpty()) {
                  String path = id.getPath();
                  Optional<ResourceLocation> source = Optional.empty();
                  LootInfo.Kind kind;
                  if (blockOf.containsKey(id)) {
                     kind = LootInfo.Kind.BLOCK;
                     source = Optional.of(blockOf.get(id));
                  } else if (entityOf.containsKey(id)) {
                     kind = LootInfo.Kind.ENTITY;
                     source = Optional.of(entityOf.get(id));
                  } else if (path.startsWith("entities/")) {
                     kind = LootInfo.Kind.ENTITY;
                     String name = path.substring("entities/".length()).split("/")[0];
                     ResourceLocation guess = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), name);
                     if (BuiltInRegistries.ENTITY_TYPE.containsKey(guess)) {
                        source = Optional.of(guess);
                     }
                  } else if (path.startsWith("blocks/")) {
                     kind = LootInfo.Kind.BLOCK;
                  } else if (path.startsWith("chests/")) {
                     kind = LootInfo.Kind.CHEST;
                  } else {
                     kind = LootInfo.Kind.GAMEPLAY;
                  }

                  out.add(new LootInfo(id, kind, source, drops));
               }
            }
         } catch (Throwable var16) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Could not analyze loot table {}", id, var16);
         }
      }

      TrulyEnoughItems.LOGGER.info("[TEI] Analyzed {} loot tables in {} ms", out.size(), (System.nanoTime() - start) / 1000000L);
      return out;
   }

   private static List<LootInfo.Drop> drops(net.minecraft.server.ReloadableServerRegistries.Holder regs, LootTable table, int depth) {
      Map<String, LootAnalyzer.Acc> acc = new LinkedHashMap<>();
      int[] tableCount = countOf(table.functions);
      int tableFlags = functionFlags(table.functions);

      for (LootPool pool : table.pools) {
         double rolls = avg(pool.rolls);
         double poolChance = conditionChance(pool.conditions);
         int poolFlags = conditionFlags(pool.conditions) | functionFlags(pool.functions) | tableFlags;
         int[] poolCount = merge(tableCount, countOf(pool.functions));
         int total = 0;

         for (LootPoolEntryContainer e : pool.entries) {
            total += weight(e);
         }

         if (total > 0) {
            for (LootPoolEntryContainer e : pool.entries) {
               double perRoll = (double)weight(e) / (double)total * poolChance;
               expand(regs, e, perRoll, rolls, poolFlags, poolCount, depth, acc);
            }
         }
      }

      List<LootInfo.Drop> out = new ArrayList<>();

      for (LootAnalyzer.Acc a : acc.values()) {
         float chance = (float)Math.max(0.0, Math.min(1.0, 1.0 - a.miss));
         if (!(chance <= 0.0F)) {
            out.add(new LootInfo.Drop(a.stacks, chance, a.min, a.max, a.flags));
         }
      }

      return out;
   }

   private static int weight(LootPoolEntryContainer e) {
      return e instanceof LootPoolSingletonContainer s ? Math.max(0, s.weight) : 1;
   }

   private static void expand(
      net.minecraft.server.ReloadableServerRegistries.Holder regs,
      LootPoolEntryContainer e,
      double perRoll,
      double rolls,
      int flags,
      int[] count,
      int depth,
      Map<String, LootAnalyzer.Acc> acc
   ) {
      double p = perRoll * conditionChance(e.conditions);
      int f = flags | conditionFlags(e.conditions);
      if (e instanceof LootPoolSingletonContainer s) {
         f |= functionFlags(s.functions);
         count = merge(count, countOf(s.functions));
      }

      if (e instanceof LootItem li) {
         add(acc, List.of(new ItemStack(li.item)), p, rolls, count, f);
      } else if (e instanceof TagEntry te) {
         List<ItemStack> items = new ArrayList<>();

         for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(te.tag)) {
            items.add(new ItemStack(h));
         }

         if (items.isEmpty()) {
            return;
         }

         if (te.expand) {
            for (ItemStack s : items) {
               add(acc, List.of(s), p / (double)items.size(), rolls, count, f);
            }
         } else {
            add(acc, items, p, rolls, count, f);
         }
      } else {
         if (e instanceof NestedLootTable nt && depth < 4) {
            LootTable inner = (LootTable)nt.contents.map(key -> regs.getLootTable(key), t -> t);

            for (LootInfo.Drop d : drops(regs, inner, depth + 1)) {
               add(acc, d.stacks(), p * (double)d.chance(), rolls, new int[]{d.min(), d.max()}, f | d.flags());
            }

            return;
         }

         if (e instanceof CompositeEntryBase c) {
            for (LootPoolEntryContainer child : c.children) {
               expand(regs, child, p, rolls, f, count, depth, acc);
            }
         }
      }
   }

   private static void add(Map<String, LootAnalyzer.Acc> acc, List<ItemStack> stacks, double perRoll, double rolls, int[] count, int flags) {
      if (!(perRoll <= 0.0) && !stacks.isEmpty()) {
         double miss = Math.pow(1.0 - Math.min(1.0, perRoll), Math.max(1.0, rolls));
         String key = BuiltInRegistries.ITEM.getKey(stacks.getFirst().getItem()) + "#" + stacks.size();
         LootAnalyzer.Acc old = acc.get(key);
         if (old == null) {
            acc.put(key, new LootAnalyzer.Acc(stacks, miss, count[0], count[1], flags));
         } else {
            acc.put(key, new LootAnalyzer.Acc(stacks, old.miss * miss, Math.min(old.min, count[0]), Math.max(old.max, count[1]), old.flags | flags));
         }
      }
   }

   private static double avg(NumberProvider n) {
      if (n == null) {
         return 0.0;
      } else if (n instanceof ConstantValue c) {
         return (double)c.value();
      } else if (n instanceof UniformGenerator u) {
         return (avg(u.min()) + avg(u.max())) / 2.0;
      } else {
         return n instanceof BinomialDistributionGenerator b ? avg(b.n()) * avg(b.p()) : 1.0;
      }
   }

   private static double min(NumberProvider n) {
      if (n instanceof ConstantValue c) {
         return (double)c.value();
      } else if (n instanceof UniformGenerator u) {
         return min(u.min());
      } else {
         return n instanceof BinomialDistributionGenerator ? 0.0 : 1.0;
      }
   }

   private static double max(NumberProvider n) {
      if (n instanceof ConstantValue c) {
         return (double)c.value();
      } else if (n instanceof UniformGenerator u) {
         return max(u.max());
      } else {
         return n instanceof BinomialDistributionGenerator b ? max(b.n()) : 1.0;
      }
   }

   private static int[] countOf(List<LootItemFunction> functions) {
      int[] r = null;

      for (LootItemFunction f : functions) {
         if (f instanceof SetItemCountFunction) {
            SetItemCountFunction s = (SetItemCountFunction)f;
            int lo = (int)Math.floor(min(s.value));
            int hi = (int)Math.ceil(max(s.value));
            if (s.add && r != null) {
               r = new int[]{r[0] + lo, r[1] + hi};
            } else {
               r = new int[]{lo, hi};
            }
         }
      }

      return r;
   }

   private static int[] merge(int[] outer, int[] inner) {
      if (inner != null) {
         return inner;
      } else {
         return outer != null ? outer : new int[]{1, 1};
      }
   }

   private static int functionFlags(List<LootItemFunction> functions) {
      int f = 0;

      for (LootItemFunction fn : functions) {
         if (fn instanceof EnchantedCountIncreaseFunction) {
            f |= 2;
         }

         if (fn instanceof ApplyBonusCount) {
            f |= 4;
         }

         if (fn instanceof EnchantRandomlyFunction || fn instanceof EnchantWithLevelsFunction) {
            f |= 32;
         }

         if (fn instanceof LootItemConditionalFunction cf) {
            f |= conditionFlags(cf.predicates) & -17;
         }
      }

      return f;
   }

   private static double conditionChance(List<LootItemCondition> conditions) {
      double p = 1.0;

      for (LootItemCondition c : conditions) {
         if (c instanceof LootItemRandomChanceCondition r) {
            p *= avg(r.chance());
         } else if (c instanceof LootItemRandomChanceWithEnchantedBonusCondition r) {
            p *= (double)r.unenchantedChance();
         }
      }

      return p;
   }

   private static int conditionFlags(List<LootItemCondition> conditions) {
      int f = 0;

      for (LootItemCondition c : conditions) {
         if (c instanceof LootItemKilledByPlayerCondition) {
            f |= 1;
         } else if (c instanceof LootItemRandomChanceWithEnchantedBonusCondition) {
            f |= 2;
         } else if (c instanceof MatchTool) {
            f |= 8;
         } else if (!(c instanceof LootItemRandomChanceCondition)) {
            f |= 16;
         }
      }

      return f;
   }

   private static record Acc(List<ItemStack> stacks, double miss, int min, int max, int flags) {
   }
}
