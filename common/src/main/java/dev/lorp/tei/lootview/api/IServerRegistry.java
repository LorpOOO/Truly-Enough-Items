package dev.lorp.tei.lootview.api;

import com.mojang.serialization.MapCodec;
import dev.lorp.tei.lootview.core.api.ICoreServerRegistry;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.plugin.server.EnchantedRanges;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.advancements.critereon.EntitySubPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.apache.commons.lang3.function.TriFunction;
import org.apache.logging.log4j.util.TriConsumer;
import oshi.util.tuples.Pair;

public interface IServerRegistry extends ICoreServerRegistry<IServerUtils> {
   <T extends LootPoolEntryContainer> void registerItemCollector(Class<T> var1, BiFunction<IServerUtils, T, List<Item>> var2);

   <T extends LootItemFunction> void registerItemCollector(Class<T> var1, TriFunction<IServerUtils, List<Item>, T, List<Item>> var2);

   <T extends LootPoolEntryContainer> void registerEntry(Class<T> var1, IServerRegistry.EntryFactory<T> var2);

   <T extends LootItemFunction> void registerFunctionTooltip(Class<T> var1, BiFunction<IServerUtils, T, TooltipBuilder> var2);

   <T extends LootItemCondition> void registerConditionTooltip(Class<T> var1, BiFunction<IServerUtils, T, TooltipBuilder> var2);

   <T extends Ingredient> void registerIngredientTooltip(Class<T> var1, BiFunction<IServerUtils, T, TooltipBuilder> var2);

   <T extends ItemSubPredicate> void registerItemSubPredicateTooltip(Class<T> var1, BiFunction<IServerUtils, T, TooltipBuilder> var2);

   <T extends EntitySubPredicate> void registerEntitySubPredicateTooltip(MapCodec<T> var1, BiFunction<IServerUtils, T, TooltipBuilder> var2);

   <T> void registerDataComponentTypeTooltip(DataComponentType<T> var1, BiFunction<IServerUtils, T, TooltipBuilder> var2);

   <T extends NumberProvider> void registerNumberProvider(Class<T> var1, BiFunction<IServerUtils, T, RangeValue> var2);

   <T extends LootItemFunction> void registerCountModifier(Class<T> var1, TriConsumer<IServerUtils, T, EnchantedRanges> var2);

   <T extends LootItemCondition> void registerChanceModifier(Class<T> var1, TriConsumer<IServerUtils, T, EnchantedRanges> var2);

   <T extends LootItemFunction> void registerItemStackModifier(Class<T> var1, TriFunction<IServerUtils, T, ItemStack, ItemStack> var2);

   void registerLootModifiers(Function<IServerUtils, List<ILootModifier<?>>> var1);

   <T extends ItemListing> void registerItemListing(Class<T> var1, TriFunction<IServerUtils, T, TooltipNode, IDataNode> var2);

   <T extends ItemListing> void registerItemListingCollector(Class<T> var1, BiFunction<IServerUtils, T, Pair<List<Item>, List<Item>>> var2);

   @FunctionalInterface
   public interface EntryFactory<T extends LootPoolEntryContainer> {
      IDataNode create(IServerUtils var1, T var2, float var3, int var4, List<LootItemFunction> var5, List<LootItemCondition> var6);
   }
}
