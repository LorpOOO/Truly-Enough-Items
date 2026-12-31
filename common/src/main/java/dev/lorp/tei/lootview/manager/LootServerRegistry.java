package dev.lorp.tei.lootview.manager;

import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.manager.ClassKeyedMap;
import dev.lorp.tei.lootview.core.manager.CoreServerRegistry;
import dev.lorp.tei.lootview.core.manager.ManagedRegistry;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.ICommonUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IServerRegistry;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.configuration.LootViewConfig;
import dev.lorp.tei.lootview.plugin.common.NodeUtils;
import dev.lorp.tei.lootview.plugin.common.nodes.MissingNode;
import dev.lorp.tei.lootview.plugin.common.trades.TradeNode;
import dev.lorp.tei.lootview.plugin.common.trades.TradeUtils;
import dev.lorp.tei.lootview.plugin.server.EnchantedRanges;
import dev.lorp.tei.lootview.plugin.server.MissingTooltipUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.lang.reflect.Array;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Map.Entry;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.advancements.critereon.EntitySubPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.apache.commons.lang3.function.TriFunction;
import org.apache.logging.log4j.util.TriConsumer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import oshi.util.tuples.Pair;

public class LootServerRegistry extends CoreServerRegistry<LootViewConfig, LootCommonRegistry, IServerUtils> implements IServerRegistry, IServerUtils, ICommonUtils {
   private static final Logger LOGGER = LogUtils.getLogger();
   private final ManagedRegistry<Class<?>, IServerRegistry.EntryFactory<?>> entryFactories = this.registerClassKeyed(
      "entry factories", true, HashMap::new, BuiltInRegistries.LOOT_POOL_ENTRY_TYPE
   );
   private final ManagedRegistry<Class<?>, BiFunction<IServerUtils, NumberProvider, RangeValue>> numberConverters = this.registerClassKeyed(
      "number converters", true, HashMap::new, BuiltInRegistries.LOOT_NUMBER_PROVIDER_TYPE
   );
   private final ManagedRegistry<Class<?>, TriFunction<IServerUtils, ItemListing, TooltipNode, IDataNode>> tradeItemListings = this.registerClassKeyed(
      "trade item listings", true, HashMap::new, null
   );
   private final ManagedRegistry<Class<?>, BiFunction<IServerUtils, LootPoolEntryContainer, List<Item>>> entryItemCollectors = this.registerClassKeyed(
      "entry item collectors", false, HashMap::new, null
   );
   private final ManagedRegistry<Class<?>, TriFunction<IServerUtils, List<Item>, LootItemFunction, List<Item>>> functionItemCollectors = this.registerClassKeyed(
      "function item collectors", false, HashMap::new, null
   );
   private final ManagedRegistry<Class<?>, BiFunction<IServerUtils, ItemListing, Pair<List<Item>, List<Item>>>> tradeItemCollectors = this.registerClassKeyed(
      "trade item collectors", false, HashMap::new, null
   );
   private final ManagedRegistry<Class<?>, BiFunction<IServerUtils, LootItemFunction, TooltipBuilder>> functionTooltips = this.registerClassKeyed(
      "function tooltips", true, HashMap::new, BuiltInRegistries.LOOT_FUNCTION_TYPE
   );
   private final ManagedRegistry<Class<?>, BiFunction<IServerUtils, LootItemCondition, TooltipBuilder>> conditionTooltips = this.registerClassKeyed(
      "condition tooltips", true, HashMap::new, BuiltInRegistries.LOOT_CONDITION_TYPE
   );
   private final ManagedRegistry<Class<?>, BiFunction<IServerUtils, Ingredient, TooltipBuilder>> ingredientTooltips = this.registerClassKeyed(
      "ingredient tooltips", true, HashMap::new, null
   );
   private final ManagedRegistry<Class<?>, BiFunction<IServerUtils, Object, TooltipBuilder>> valueTooltips = this.registerClassKeyed(
      "value tooltips", true, ClassKeyedMap::new, null
   );
   private final ManagedRegistry<Class<?>, BiFunction<IServerUtils, ItemSubPredicate, TooltipBuilder>> itemSubPredicateTooltips = this.registerClassKeyed(
      "item sub predicate tooltips", true, HashMap::new, BuiltInRegistries.ITEM_SUB_PREDICATE_TYPE
   );
   private final ManagedRegistry<MapCodec<?>, BiFunction<IServerUtils, EntitySubPredicate, TooltipBuilder>> entitySubPredicateTooltips = this.register(
      "entity sub predicate tooltips", true, HashMap::new, LootServerRegistry::mapCodecNameGetter, BuiltInRegistries.ENTITY_SUB_PREDICATE_TYPE
   );
   private final ManagedRegistry<DataComponentType<?>, BiFunction<IServerUtils, Object, TooltipBuilder>> dataComponentTypeTooltips = this.register(
      "data component type tooltips", true, HashMap::new, LootServerRegistry::dataComponentTypeNameGetter, BuiltInRegistries.DATA_COMPONENT_TYPE
   );
   private final ManagedRegistry<Class<?>, TriConsumer<IServerUtils, LootItemCondition, EnchantedRanges>> chanceModifiers = this.registerClassKeyed(
      "chance modifiers", false, HashMap::new, null
   );
   private final ManagedRegistry<Class<?>, TriConsumer<IServerUtils, LootItemFunction, EnchantedRanges>> countModifiers = this.registerClassKeyed(
      "count modifiers", false, HashMap::new, null
   );
   private final ManagedRegistry<Class<?>, TriFunction<IServerUtils, LootItemFunction, ItemStack, ItemStack>> itemStackModifiers = this.registerClassKeyed(
      "item stack modifiers", false, HashMap::new, null
   );
   private final Map<ResourceLocation, LootTable> lootTableMap = new HashMap<>();
   private final Map<ResourceLocation, Integer> hitMap = new HashMap<>();
   private final java.util.Set<ResourceLocation> addedByModifiers = new java.util.HashSet<>();
   private final List<Function<IServerUtils, List<ILootModifier<?>>>> lootModifierGetters = new LinkedList<>();
   private final List<ILootModifier<?>> lootModifierMap = new LinkedList<>();
   private final LootContext lootContext;
   private final Map<LootItemCondition, Float> measuredChances = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

   public LootServerRegistry(LootCommonRegistry utils, Level level, Provider registries) {
      super(utils, level, registries);
      this.lootContext = new LootContext(new LootParams(level instanceof ServerLevel s ? s : null, Map.of(), Map.of(), 0.0F), RandomSource.create(), null);
   }

   @Override
   public void clearData() {
      super.clearData();
      this.lootTableMap.clear();
      this.hitMap.clear();
      this.addedByModifiers.clear();
      this.lootModifierGetters.clear();
      this.lootModifierMap.clear();
   }

   public void addLootTable(ResourceLocation resourceLocation, LootTable lootTable) {
      this.lootTableMap.put(resourceLocation, lootTable);
   }

   public boolean hasLootTable(ResourceLocation table) {
      return this.lootTableMap.containsKey(table);
   }

   public void clearLootTables() {
      this.measuredChances.clear();
      this.lootTableMap.clear();
      this.hitMap.clear();
      this.addedByModifiers.clear();
   }

   public List<ILootModifier<?>> getLootModifiers() {
      return this.lootModifierMap;
   }

   @Override
   public <T extends LootPoolEntryContainer> void registerItemCollector(Class<T> type, BiFunction<IServerUtils, T, List<Item>> itemSupplier) {
      this.entryItemCollectors.put(type, (u, e) -> itemSupplier.apply(u, type.cast(e)));
   }

   @Override
   public <T extends LootItemFunction> void registerItemCollector(Class<T> type, TriFunction<IServerUtils, List<Item>, T, List<Item>> itemSupplier) {
      this.functionItemCollectors.put(type, (u, l, f) -> (List)itemSupplier.apply(u, l, type.cast(f)));
   }

   @Override
   public <T extends LootPoolEntryContainer> void registerEntry(Class<T> type, IServerRegistry.EntryFactory<T> entry) {
      this.entryFactories.put(type, entry);
   }

   @Override
   public <T extends LootItemFunction> void registerFunctionTooltip(Class<T> type, BiFunction<IServerUtils, T, TooltipBuilder> getter) {
      this.functionTooltips.put(type, (u, f) -> getter.apply(u, type.cast(f)));
   }

   @Override
   public <T extends LootItemCondition> void registerConditionTooltip(Class<T> type, BiFunction<IServerUtils, T, TooltipBuilder> getter) {
      this.conditionTooltips.put(type, (u, c) -> getter.apply(u, type.cast(c)));
   }

   @Override
   public <T extends Ingredient> void registerIngredientTooltip(Class<T> type, BiFunction<IServerUtils, T, TooltipBuilder> getter) {
      this.ingredientTooltips.put(type, (u, i) -> getter.apply(u, type.cast(i)));
   }

   @Override
   public <T> void registerValueTooltip(Class<T> type, BiFunction<IServerUtils, T, TooltipBuilder> getter) {
      this.valueTooltips.put(type, (u, v) -> getter.apply(u, type.cast(v)));
   }

   @Override
   public <T extends ItemSubPredicate> void registerItemSubPredicateTooltip(Class<T> type, BiFunction<IServerUtils, T, TooltipBuilder> getter) {
      this.itemSubPredicateTooltips.put(type, (u, i) -> getter.apply(u, type.cast(i)));
   }

   @Override
   public <T extends EntitySubPredicate> void registerEntitySubPredicateTooltip(MapCodec<T> type, BiFunction<IServerUtils, T, TooltipBuilder> getter) {
      this.entitySubPredicateTooltips.put(type, (u, c) -> getter.apply(u, (T)c));
   }

   @Override
   public <T> void registerDataComponentTypeTooltip(DataComponentType<T> type, BiFunction<IServerUtils, T, TooltipBuilder> getter) {
      this.dataComponentTypeTooltips.put(type, (u, c) -> getter.apply(u, (T)c));
   }

   @Override
   public <T extends NumberProvider> void registerNumberProvider(Class<T> type, BiFunction<IServerUtils, T, RangeValue> converter) {
      this.numberConverters.put(type, (u, n) -> converter.apply(u, type.cast(n)));
   }

   @Override
   public <T extends LootItemFunction> void registerCountModifier(Class<T> type, TriConsumer<IServerUtils, T, EnchantedRanges> consumer) {
      this.countModifiers.put(type, (u, f, v) -> consumer.accept(u, type.cast(f), v));
   }

   @Override
   public <T extends LootItemCondition> void registerChanceModifier(Class<T> type, TriConsumer<IServerUtils, T, EnchantedRanges> consumer) {
      this.chanceModifiers.put(type, (u, c, v) -> consumer.accept(u, type.cast(c), v));
   }

   @Override
   public <T extends LootItemFunction> void registerItemStackModifier(Class<T> type, TriFunction<IServerUtils, T, ItemStack, ItemStack> consumer) {
      this.itemStackModifiers.put(type, (u, f, i) -> (ItemStack)consumer.apply(u, type.cast(f), i));
   }

   @Override
   public void registerLootModifiers(Function<IServerUtils, List<ILootModifier<?>>> getter) {
      this.lootModifierGetters.add(getter);
   }

   @Override
   public <T extends ItemListing> void registerItemListing(Class<T> type, TriFunction<IServerUtils, T, TooltipNode, IDataNode> tradeFactory) {
      this.tradeItemListings.put(type, (u, i, c) -> (IDataNode)tradeFactory.apply(u, type.cast(i), c));
   }

   @Override
   public <T extends ItemListing> void registerItemListingCollector(Class<T> type, BiFunction<IServerUtils, T, Pair<List<Item>, List<Item>>> itemSupplier) {
      this.tradeItemCollectors.put(type, (u, i) -> itemSupplier.apply(u, type.cast(i)));
   }

   @NotNull
   @Override
   public <T extends LootPoolEntryContainer> List<Item> collectItems(IServerUtils utils, T entry) {
      return this.entryItemCollectors.get(entry.getClass()).map(e -> e.apply(utils, entry)).orElseGet(List::of);
   }

   @NotNull
   @Override
   public <T extends LootItemFunction> List<Item> collectItems(IServerUtils utils, List<Item> items, T function) {
      return this.functionItemCollectors.get(function.getClass()).map(e -> (List<Item>)e.apply(utils, items, function)).orElseGet(List::of);
   }

   @NotNull
   @Override
   public <T extends LootPoolEntryContainer> IServerRegistry.EntryFactory<T> getEntryFactory(IServerUtils utils, T type) {
      return (IServerRegistry.EntryFactory<T>)this.entryFactories
         .get(type.getClass())
         .orElseGet(() -> dev.lorp.tei.lootview.plugin.server.UnknownEntries::node);
   }

   @NotNull
   @Override
   public <T extends LootItemFunction> TooltipBuilder getFunctionTooltip(IServerUtils utils, T function) {
      return this.functionTooltips
         .get(function.getClass())
         .map(f -> f.apply(utils, function))
         .orElseGet(() -> MissingTooltipUtils.getMissingFunctionTooltip(utils, function));
   }

   @NotNull
   @Override
   public <T extends LootItemCondition> TooltipBuilder getConditionTooltip(IServerUtils utils, T condition) {
      return this.conditionTooltips
         .get(condition.getClass())
         .map(c -> c.apply(utils, condition))
         .orElseGet(() -> MissingTooltipUtils.getMissingConditionTooltip(utils, condition));
   }

   @NotNull
   @Override
   public <T extends Ingredient> TooltipBuilder getIngredientTooltip(IServerUtils utils, T ingredient) {
      return this.ingredientTooltips
         .get(ingredient.getClass())
         .map(i -> i.apply(utils, ingredient))
         .orElseGet(() -> MissingTooltipUtils.getMissingIngredientTooltip(utils, ingredient));
   }

   @NotNull
   public <T> TooltipBuilder getValueTooltip(IServerUtils utils, @Nullable T value) {
      if (value == null) {
         return TooltipBuilder.empty();
      } else {
         Class<?> valueClass = value.getClass();
         return valueClass.isArray() ? TooltipBuilder.branch(b -> {
            for (int i = 0; i < Array.getLength(value); i++) {
               b.add(utils.getValueTooltip(utils, Array.get(value, i)));
            }
         }) : this.valueTooltips.get(valueClass).map(v -> v.apply(utils, value)).orElseGet(() -> MissingTooltipUtils.getMissingValueTooltip(utils, value));
      }
   }

   @NotNull
   @Override
   public <T extends ItemSubPredicate> TooltipBuilder getItemSubPredicateTooltip(IServerUtils utils, T predicate) {
      return this.itemSubPredicateTooltips
         .get(predicate.getClass())
         .map(i -> i.apply(utils, predicate))
         .orElseGet(() -> MissingTooltipUtils.getMissingItemSubPredicateTooltip(utils, predicate));
   }

   @NotNull
   @Override
   public <T extends EntitySubPredicate> TooltipBuilder getEntitySubPredicateTooltip(IServerUtils utils, T predicate) {
      return this.entitySubPredicateTooltips
         .get(predicate.codec())
         .map(i -> i.apply(utils, predicate))
         .orElseGet(() -> MissingTooltipUtils.getMissingEntitySubPredicateTooltip(utils, predicate));
   }

   @NotNull
   @Override
   public TooltipBuilder getDataComponentTypeTooltip(IServerUtils utils, DataComponentType<?> type, Object value) {
      return this.dataComponentTypeTooltips
         .get(type)
         .map(i -> i.apply(utils, value))
         .orElseGet(() -> MissingTooltipUtils.getMissingDataComponentTypeTooltip(utils, type, value));
   }

   @Override
   public <T extends LootItemFunction> void applyCountModifier(IServerUtils utils, T function, EnchantedRanges count) {
      this.countModifiers.get(function.getClass()).ifPresent(m -> m.accept(utils, function, count));
   }

   @Override
   public <T extends LootItemCondition> void applyChanceModifier(IServerUtils utils, T condition, EnchantedRanges chance) {
      this.chanceModifiers.get(condition.getClass()).ifPresentOrElse(m -> m.accept(utils, condition, chance), () -> {
         if (!dev.lorp.tei.lootview.plugin.server.ChanceProbe.custom(condition)) {
            return;
         }

         float measured = this.measuredChances.computeIfAbsent(condition, dev.lorp.tei.lootview.plugin.server.ChanceProbe::measure);
         if (measured != 1.0F) {
            chance.modifyAllEntries(range -> range.multiply(measured));
         }
      });
   }

   @NotNull
   @Override
   public <T extends LootItemFunction> ItemStack applyItemStackModifier(IServerUtils utils, T function, ItemStack itemStack) {
      return this.itemStackModifiers.get(function.getClass()).map(m -> (ItemStack)m.apply(utils, function, itemStack)).orElse(itemStack);
   }

   @NotNull
   @Override
   public <T extends ItemListing> IDataNode getItemListing(IServerUtils utils, T entry, TooltipNode condition) {
      return this.tradeItemListings.get(entry.getClass()).map(e -> (IDataNode)e.apply(utils, entry, condition)).orElseGet(() -> {
         try {
            MerchantOffer offer = entry.getOffer(null, null);
            if (offer != null) {
               return TradeUtils.getNode(utils, offer, condition);
            }
         } catch (Throwable var5) {
         }

         try {
            return new MissingNode(MissingTooltipUtils.getMissingItemListingTooltip(utils, entry).build());
         } catch (Throwable var4) {
            return new MissingNode(TooltipNode.empty());
         }
      });
   }

   @NotNull
   @Override
   public <T extends ItemListing> Pair<List<Item>, List<Item>> collectItems(IServerUtils utils, T entry) {
      return this.tradeItemCollectors.get(entry.getClass()).map(e -> e.apply(utils, entry)).orElseGet(() -> {
         try {
            MerchantOffer offer = entry.getOffer(null, null);
            if (offer != null) {
               return TradeUtils.collectItems(utils, offer);
            }
         } catch (Throwable var3) {
         }

         return new Pair(Collections.emptyList(), Collections.emptyList());
      });
   }

   @NotNull
   @Override
   public RangeValue convertNumber(IServerUtils utils, @Nullable NumberProvider numberProvider) {
      return numberProvider != null
         ? this.numberConverters.get(numberProvider.getClass()).map(c -> c.apply(utils, numberProvider)).orElseGet(() -> new RangeValue(false, true))
         : new RangeValue(false, true);
   }

   @Nullable
   @Override
   public LootContext getLootContext() {
      return this.lootContext;
   }

   @Nullable
   @Override
   public LootTable getLootTable(Either<ResourceLocation, LootTable> either) {
      either.ifLeft(resourceLocation -> this.hitMap.compute(resourceLocation, (k, v) -> v == null ? 1 : v + 1));
      either.ifRight(lootTable -> {
         Optional<Entry<ResourceLocation, LootTable>> entry = this.lootTableMap.entrySet().stream().filter(l -> l.getValue().equals(lootTable)).findFirst();
         entry.ifPresent(e -> this.hitMap.compute(e.getKey(), (k, v) -> v == null ? 1 : v + 1));
      });
      return (LootTable)either.map(this.lootTableMap::get, lootTable -> lootTable);
   }

   public IDataNode parseTable(List<ILootModifier<?>> modifiers, LootTable lootTable) {
      return NodeUtils.getLootTableNode(modifiers, this, lootTable, 1.0F, Collections.emptyList(), Collections.emptyList());
   }

   public IDataNode parseTable(List<ILootModifier<?>> modifiers) {
      return NodeUtils.getLootTableNode(modifiers);
   }

   public IDataNode parseTrade(Int2ObjectMap<ItemListing[]> itemListingMap) {
      return new TradeNode(this, itemListingMap);
   }

   public void addedByModifier(ResourceLocation table) {
      this.addedByModifiers.add(table);
   }

   public boolean isHelperTable(ResourceLocation table, boolean hasTab) {
      return this.isSubTable(table)
         || !table.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)
            && (this.addedByModifiers.contains(table) || !hasTab && this.hitMap.containsKey(table));
   }

   public boolean isSubTable(ResourceLocation resourceLocation) {
      Integer hitCount = this.hitMap.get(resourceLocation);
      return hitCount != null && this.lootTableMap.getOrDefault(resourceLocation, LootTable.EMPTY).getParamSet() == LootTable.DEFAULT_PARAM_SET;
   }

   @NotNull
   @Override
   public List<Entity> createEntities(EntityType<?> type, Level level) {
      return this.commonUtils.createEntities(type, level);
   }

   @Override
   public boolean hasEntityVariants(EntityType<?> type) {
      return this.commonUtils.hasEntityVariants(type);
   }

   @Override
   public void printRegistrationInfo() {
      super.printRegistrationInfo();
      this.prepareLootModifiers();
      LOGGER.info("Registered {} loot modifiers", this.lootModifierMap.size());
   }

   @Override
   public void printRuntimeInfo() {
      super.printRuntimeInfo();
      if (this.getConfiguration().logMoreStatistics) {
         this.getTooltipCache().logStatistics();
      }
   }

   private void prepareLootModifiers() {
      for (Function<IServerUtils, List<ILootModifier<?>>> lootModifierGetter : this.lootModifierGetters) {
         try {
            this.lootModifierMap.addAll(lootModifierGetter.apply(this));
         } catch (Throwable t) {
            LOGGER.error("Failed to collect loot modifiers from {} with error: {}", new Object[]{lootModifierGetter, t.getMessage(), t});
         }
      }
   }

   private static String mapCodecNameGetter(MapCodec<?> codec) {
      ResourceLocation key = BuiltInRegistries.ENTITY_SUB_PREDICATE_TYPE.getKey((MapCodec)codec);
      return key != null ? key.toString() : codec.getClass().getTypeName();
   }

   private static String dataComponentTypeNameGetter(DataComponentType<?> dataComponentType) {
      ResourceLocation key = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(dataComponentType);
      return key != null ? key.toString() : dataComponentType.getClass().getTypeName();
   }
}
