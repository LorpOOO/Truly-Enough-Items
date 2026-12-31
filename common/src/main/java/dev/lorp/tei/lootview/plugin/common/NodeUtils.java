package dev.lorp.tei.lootview.plugin.common;

import com.mojang.datafixers.util.Either;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IItemNode;
import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IOperation;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.api.ListNode;
import dev.lorp.tei.lootview.language.Lang;
import dev.lorp.tei.lootview.plugin.common.nodes.AlternativesNode;
import dev.lorp.tei.lootview.plugin.common.nodes.DynamicNode;
import dev.lorp.tei.lootview.plugin.common.nodes.EmptyNode;
import dev.lorp.tei.lootview.plugin.common.nodes.GroupNode;
import dev.lorp.tei.lootview.plugin.common.nodes.ItemNode;
import dev.lorp.tei.lootview.plugin.common.nodes.LootPoolNode;
import dev.lorp.tei.lootview.plugin.common.nodes.LootTableNode;
import dev.lorp.tei.lootview.plugin.common.nodes.MissingNode;
import dev.lorp.tei.lootview.plugin.common.nodes.ReferenceNode;
import dev.lorp.tei.lootview.plugin.common.nodes.SequenceNode;
import dev.lorp.tei.lootview.plugin.server.EnchantedRanges;
import dev.lorp.tei.lootview.plugin.server.EntryTooltipUtils;
import dev.lorp.tei.lootview.plugin.server.TooltipUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.ListIterator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.AlternativesEntry;
import net.minecraft.world.level.storage.loot.entries.CompositeEntryBase;
import net.minecraft.world.level.storage.loot.entries.DynamicLoot;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.EntryGroup;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.entries.SequentialEntry;
import net.minecraft.world.level.storage.loot.entries.TagEntry;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

public class NodeUtils {
   private static final ThreadLocal<java.util.Set<LootTable>> PARSING = ThreadLocal.withInitial(
      () -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>())
   );

   @NotNull
   public static IDataNode getItemNode(
      IServerUtils utils, LootItem entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      return getItemNode(
         utils,
         entry,
         f -> Either.left(TooltipUtils.getItemStack(utils, ((Item)entry.item.value()).getDefaultInstance(), f)),
         rawChance,
         sumWeight,
         functions,
         conditions
      );
   }

   @NotNull
   public static IDataNode getTagNode(
      IServerUtils utils, TagEntry entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      return getItemNode(utils, entry, f -> Either.right(entry.tag), rawChance, sumWeight, functions, conditions);
   }

   @NotNull
   public static IDataNode getItemNode(
      IServerUtils utils,
      LootPoolSingletonContainer entry,
      Function<List<LootItemFunction>, Either<ItemStack, TagKey<? extends ItemLike>>> itemGetter,
      float rawChance,
      int sumWeight,
      List<LootItemFunction> functions,
      List<LootItemCondition> conditions
   ) {
      List<LootItemCondition> allConditions = getAllConditions(entry, conditions);
      List<LootItemFunction> allFunctions = getAllFunctions(entry, functions);
      float chance = getChance(entry, rawChance, sumWeight);
      EnchantedRanges enchantedChance = getEnchantedChance(utils, allConditions, chance);
      EnchantedRanges enchantedCount = getEnchantedCount(utils, allFunctions);
      TooltipNode tooltip = EntryTooltipUtils.getTooltip(utils, entry.quality, enchantedChance, enchantedCount, allFunctions, allConditions).build();
      Either<ItemStack, TagKey<? extends ItemLike>> either = itemGetter.apply(allFunctions);
      return (IDataNode)(either.left().isPresent() && ((ItemStack)either.left().get()).isEmpty()
         ? new EmptyNode(chance, tooltip)
         : new ItemNode(chance, enchantedCount.getUnenchantedValue(), either, tooltip, allFunctions, allConditions));
   }

   static List<LootPoolEntryContainer> reachable(List<LootPoolEntryContainer> children) {
      List<LootPoolEntryContainer> out = new ArrayList<>();

      for (LootPoolEntryContainer child : children) {
         boolean always = child instanceof net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
         boolean never = false;

         for (LootItemCondition condition : child.conditions) {
            Boolean fixed = dev.lorp.tei.lootview.plugin.server.ChanceProbe.fixed(condition);
            always &= Boolean.TRUE.equals(fixed);
            never |= Boolean.FALSE.equals(fixed);
         }

         if (!never) {
            out.add(child);
            if (always) {
               break;
            }
         }
      }

      return out.isEmpty() ? children : out;
   }

   private static IDataNode soleEntry(@Nullable LootTable table, IDataNode parsed, java.util.function.Supplier<IDataNode> whole) {
      if (table != null && table.pools.size() == 1 && parsed instanceof LootTableNode tableNode && tableNode.nodes().size() == 1) {
         LootPool pool = table.pools.getFirst();
         if (isExactly(pool.rolls, 1.0F)
            && isExactly(pool.bonusRolls, 0.0F)
            && tableNode.nodes().getFirst() instanceof LootPoolNode poolNode
            && poolNode.nodes().size() == 1) {
            return poolNode.nodes().getFirst();
         }
      }

      return whole.get();
   }

   private static boolean isExactly(net.minecraft.world.level.storage.loot.providers.number.NumberProvider number, float value) {
      return number instanceof net.minecraft.world.level.storage.loot.providers.number.ConstantValue c && c.value() == value;
   }

   @NotNull
   public static IDataNode getAlternativesNode(
      IServerUtils utils, AlternativesEntry entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      List<LootItemCondition> allConditions = getAllConditions(entry, conditions);
      List<IDataNode> children = getChildren(utils, reachable(entry.children), rawChance, sumWeight, functions, allConditions);
      if (children.size() == 1) {
         return children.getFirst();
      }

      TooltipNode tooltip = EntryTooltipUtils.getAlternativesTooltip().build();
      return new AlternativesNode(children, tooltip);
   }

   @NotNull
   public static DynamicNode getDynamicNode(
      IServerUtils utils, DynamicLoot entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      List<LootItemFunction> allFunctions = getAllFunctions(entry, functions);
      List<LootItemCondition> allConditions = getAllConditions(entry, conditions);
      float chance = getChance(entry, rawChance, sumWeight);
      TooltipNode tooltip = EntryTooltipUtils.getDynamicTooltip(utils, entry.quality, chance, allFunctions, allConditions).build();
      return new DynamicNode(chance, tooltip);
   }

   @NotNull
   public static EmptyNode getEmptyNode(
      IServerUtils utils, EmptyLootItem entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      List<LootItemFunction> allFunctions = getAllFunctions(entry, functions);
      List<LootItemCondition> allConditions = getAllConditions(entry, conditions);
      float chance = getChance(entry, rawChance, sumWeight);
      EnchantedRanges enchantedChance = getEnchantedChance(utils, allConditions, chance);
      TooltipNode tooltip = EntryTooltipUtils.getEmptyTooltip(utils, entry.quality, enchantedChance, allFunctions, allConditions).build();
      return new EmptyNode(chance, tooltip);
   }

   @NotNull
   public static GroupNode getGroupNode(
      IServerUtils utils, EntryGroup entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      List<LootItemCondition> allConditions = getAllConditions(entry, conditions);
      List<IDataNode> children = getChildren(utils, entry.children, rawChance, sumWeight, functions, allConditions);
      TooltipNode tooltip = EntryTooltipUtils.getGroupTooltip().build();
      return new GroupNode(children, tooltip);
   }

   @NotNull
   public static SequenceNode getSequenceNode(
      IServerUtils utils, SequentialEntry entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      List<LootItemCondition> allConditions = getAllConditions(entry, conditions);
      List<IDataNode> children = getChildren(utils, entry.children, rawChance, sumWeight, functions, allConditions);
      TooltipNode tooltip = EntryTooltipUtils.getSequentialTooltip().build();
      return new SequenceNode(children, tooltip);
   }

   @NotNull
   public static IDataNode getReferenceNode(
      IServerUtils utils, NestedLootTable entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      List<LootItemFunction> allFunctions = getAllFunctions(entry, functions);
      List<LootItemCondition> allConditions = getAllConditions(entry, conditions);
      float chance = getChance(entry, rawChance, sumWeight);
      LootTable lootTable = utils.getLootTable(entry.contents.mapLeft(ResourceKey::location));
      TooltipNode tooltip = EntryTooltipUtils.getReferenceTooltip(entry, rawChance, sumWeight).build();
      List<IDataNode> children;
      java.util.Set<LootTable> parsing = PARSING.get();
      if (lootTable != null && parsing.add(lootTable)) {
         try {
            children = Collections.singletonList(getLootTableNode(Collections.emptyList(), utils, lootTable, chance, allFunctions, allConditions));
         } finally {
            parsing.remove(lootTable);
         }
      } else {
         children = Collections.singletonList(new MissingNode(utils.getValueTooltip(utils, entry.contents).build(Lang.Value.LOOT_TABLE)));
      }

      return soleEntry(lootTable, children.getFirst(), () -> new ReferenceNode(children, chance, tooltip));
   }

   @NotNull
   public static IDataNode getReferenceNode(IServerUtils utils, ResourceLocation table, List<LootItemCondition> conditions, TooltipNode tooltip) {
      return getReferenceNode(utils, table, 1.0F, Collections.emptyList(), conditions, tooltip);
   }

   @NotNull
   public static IDataNode getReferenceNode(
      IServerUtils utils, ResourceLocation table, float chance, List<LootItemFunction> functions, List<LootItemCondition> conditions, TooltipNode tooltip
   ) {
      LootTable lootTable = utils.getLootTable(Either.left(table));
      if (utils instanceof dev.lorp.tei.lootview.manager.LootServerRegistry registry) {
         registry.addedByModifier(table);
      }

      List<IDataNode> children;
      java.util.Set<LootTable> parsing = PARSING.get();
      if (lootTable != null && parsing.add(lootTable)) {
         try {
            children = Collections.singletonList(getLootTableNode(Collections.emptyList(), utils, lootTable, chance, functions, conditions));
         } finally {
            parsing.remove(lootTable);
         }
      } else {
         children = Collections.singletonList(new MissingNode(utils.getValueTooltip(utils, table).build(Lang.Value.LOOT_TABLE)));
      }

      return soleEntry(lootTable, children.getFirst(), () -> new ReferenceNode(children, chance, tooltip));
   }

   @NotNull
   public static LootPoolNode getLootPoolNode(
      IServerUtils utils, LootPool entry, float rawChance, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      List<LootItemFunction> allFunctions = Stream.concat(functions.stream(), entry.functions.stream()).toList();
      List<LootItemCondition> allConditions = Stream.concat(conditions.stream(), entry.conditions.stream()).toList();
      int sumWeight = getTotalWeight(entry.entries);
      TooltipNode tooltip = EntryTooltipUtils.getLootPoolTooltip(utils.convertNumber(utils, entry.rolls), utils.convertNumber(utils, entry.bonusRolls)).build();
      List<IDataNode> children = getChildren(utils, entry.entries, rawChance, sumWeight, allFunctions, allConditions);
      return new LootPoolNode(children, tooltip);
   }

   @NotNull
   public static LootTableNode getLootTableNode(List<ILootModifier<?>> modifiers) {
      TooltipNode tooltip = EntryTooltipUtils.getLootTableTooltip().build();
      List<IDataNode> children = new ArrayList<>();
      LootTableNode node = new LootTableNode(children, tooltip);

      for (ILootModifier<?> modifier : modifiers) {
         processLootModifier(modifier, node);
      }

      return node;
   }

   @NotNull
   public static LootTableNode getLootTableNode(
      List<ILootModifier<?>> modifiers,
      IServerUtils utils,
      LootTable entry,
      float rawChance,
      List<LootItemFunction> functions,
      List<LootItemCondition> conditions
   ) {
      List<LootItemFunction> allFunctions = Stream.concat(functions.stream(), entry.functions.stream()).toList();
      TooltipNode tooltip = EntryTooltipUtils.getLootTableTooltip().build();
      List<IDataNode> children = entry.pools.stream().<IDataNode>map(lootPool -> getLootPoolNode(utils, lootPool, rawChance, allFunctions, conditions)).toList();
      LootTableNode node = new LootTableNode(children, tooltip);

      for (ILootModifier<?> modifier : modifiers) {
         processLootModifier(modifier, node);
      }

      return node;
   }

   public static float getChance(LootPoolSingletonContainer entry, float rawChance, int sumWeight) {
      return rawChance * (float)entry.weight / (float)sumWeight;
   }

   @NotNull
   @Unmodifiable
   public static List<LootItemCondition> getAllConditions(LootPoolEntryContainer entry, List<LootItemCondition> conditions) {
      return Stream.concat(conditions.stream(), entry.conditions.stream()).toList();
   }

   @NotNull
   @Unmodifiable
   public static List<LootItemFunction> getAllFunctions(LootPoolSingletonContainer entry, List<LootItemFunction> functions) {
      return Stream.concat(functions.stream(), entry.functions.stream()).toList();
   }

   @NotNull
   @Unmodifiable
   public static List<IDataNode> getChildren(
      IServerUtils utils,
      List<LootPoolEntryContainer> children,
      float chance,
      int sumWeight,
      List<LootItemFunction> functions,
      List<LootItemCondition> conditions
   ) {
      return children.stream().map(c -> utils.getEntryFactory(utils, c).create(utils, c, chance, sumWeight, functions, conditions)).toList();
   }

   @NotNull
   public static EnchantedRanges getEnchantedChance(IServerUtils utils, List<LootItemCondition> conditions, float rawChance) {
      EnchantedRanges chance = new EnchantedRanges(1.0F);

      for (LootItemCondition condition : conditions) {
         utils.applyChanceModifier(utils, condition, chance);
      }

      chance.modifyAllEntries(value -> value.multiply(rawChance * 100.0F));
      return chance;
   }

   @NotNull
   public static EnchantedRanges getEnchantedCount(IServerUtils utils, List<LootItemFunction> functions) {
      EnchantedRanges count = new EnchantedRanges(new RangeValue(1.0F));

      for (LootItemFunction function : functions) {
         utils.applyCountModifier(utils, function, count);
      }

      count.modifyAllEntries(value -> value.clamp(0.0F, 9999.0F));
      return count;
   }

   public static int getTotalWeight(List<LootPoolEntryContainer> entries) {
      int sum = 0;

      for (LootPoolEntryContainer entry : entries) {
         if (entry instanceof LootPoolSingletonContainer singletonContainer) {
            sum += singletonContainer.weight;
         } else if (entry instanceof CompositeEntryBase) {
            CompositeEntryBase compositeEntryBase = (CompositeEntryBase)entry;
            if (entry instanceof AlternativesEntry) {
               sum++;
            } else {
               sum += getTotalWeight(compositeEntryBase.children);
            }
         }
      }

      return sum;
   }

   public static void processLootModifier(ILootModifier<?> modifier, LootTableNode node) {
      for (IOperation operation : modifier.getOperations()) {
         if (operation instanceof IOperation.AddOperation addOperation) {
            node.addChildren(addOperation.node());
         } else if (operation instanceof IOperation.RemoveOperation(Predicate<ItemStack> var12, Function<IDataNode, IDataNode> var18)) {
            removeItem(node, var18, var12);
         } else if (operation instanceof IOperation.ReplaceOperation(Predicate<ItemStack> var19, Function<IDataNode, List<IDataNode>> var20)) {
            replaceItem(node, var20, var19);
         }
      }
   }

   private static void removeItem(IDataNode node, Function<IDataNode, IDataNode> factory, Predicate<ItemStack> predicate) {
      if (node instanceof ListNode listNode) {
         ListIterator<IDataNode> iterator = listNode.nodes().listIterator();

         while (iterator.hasNext()) {
            IDataNode n = iterator.next();
            if (n instanceof IItemNode itemNode && predicateEither(itemNode, predicate)) {
               IDataNode replacement = factory.apply(n);
               if (replacement == null) {
                  iterator.remove();
               } else {
                  iterator.set(replacement);
               }
               continue;
            }

            if (n instanceof ListNode) {
               removeItem(n, factory, predicate);
            }
         }

         removeEmptyNodes(node);
      }
   }

   private static void replaceItem(IDataNode node, Function<IDataNode, List<IDataNode>> factory, Predicate<ItemStack> predicate) {
      if (node instanceof ListNode listNode) {
         List<IDataNode> nodes = new ArrayList<>();
         listNode.nodes().replaceAll(n -> {
            if (n instanceof IItemNode itemNode && predicateEither(itemNode, predicate)) {
               List<IDataNode> result = factory.apply(n);
               if (result.size() > 1) {
                  nodes.addAll(result.subList(1, result.size()));
               }

               return result.getFirst();
            }

            if (n instanceof ListNode) {
               replaceItem(n, factory, predicate);
            }

            return n;
         });
         nodes.forEach(listNode::addChildren);
      }
   }

   private static boolean hasItems(IDataNode node) {
      return node instanceof ListNode listNode ? listNode.nodes().stream().anyMatch(NodeUtils::hasItems) : node instanceof IItemNode;
   }

   private static void removeEmptyNodes(IDataNode node) {
      if (node instanceof ListNode listNode) {
         listNode.nodes().removeIf(n -> !hasItems(n));
      }
   }

   private static <T extends ItemLike> boolean predicateEither(IItemNode itemNode, Predicate<ItemStack> predicate) {
      return (Boolean)itemNode.getModifiedItem()
         .map(
            predicate::test,
            tagKey -> {
               Registry<T> registry = (Registry<T>)BuiltInRegistries.REGISTRY.get(tagKey.registry().location());
               return registry != null
                  ? registry.getTag((TagKey<T>)tagKey)
                     .map(holders -> holders.stream().map(Holder::value))
                     .orElse(Stream.of())
                     .map(i -> i.asItem().getDefaultInstance())
                     .allMatch(predicate)
                  : false;
            }
         );
   }
}
