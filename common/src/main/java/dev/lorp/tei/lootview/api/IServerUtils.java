package dev.lorp.tei.lootview.api;

import com.mojang.datafixers.util.Either;
import dev.lorp.tei.lootview.core.api.ICoreServerUtils;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.plugin.server.EnchantedRanges;
import java.util.List;
import net.minecraft.advancements.critereon.EntitySubPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import oshi.util.tuples.Pair;

public interface IServerUtils extends ICoreServerUtils<IServerUtils>, ICommonUtils {
   @NotNull
   <T extends LootPoolEntryContainer> List<Item> collectItems(IServerUtils var1, T var2);

   @NotNull
   <T extends LootItemFunction> List<Item> collectItems(IServerUtils var1, List<Item> var2, T var3);

   @NotNull
   <T extends LootPoolEntryContainer> IServerRegistry.EntryFactory<T> getEntryFactory(IServerUtils var1, T var2);

   @NotNull
   <T extends LootItemFunction> TooltipBuilder getFunctionTooltip(IServerUtils var1, T var2);

   @NotNull
   <T extends LootItemCondition> TooltipBuilder getConditionTooltip(IServerUtils var1, T var2);

   @NotNull
   <T extends Ingredient> TooltipBuilder getIngredientTooltip(IServerUtils var1, T var2);

   @NotNull
   <T extends ItemSubPredicate> TooltipBuilder getItemSubPredicateTooltip(IServerUtils var1, T var2);

   @NotNull
   <T extends EntitySubPredicate> TooltipBuilder getEntitySubPredicateTooltip(IServerUtils var1, T var2);

   @NotNull
   TooltipBuilder getDataComponentTypeTooltip(IServerUtils var1, DataComponentType<?> var2, Object var3);

   <T extends LootItemFunction> void applyCountModifier(IServerUtils var1, T var2, EnchantedRanges var3);

   <T extends LootItemCondition> void applyChanceModifier(IServerUtils var1, T var2, EnchantedRanges var3);

   @NotNull
   <T extends LootItemFunction> ItemStack applyItemStackModifier(IServerUtils var1, T var2, ItemStack var3);

   @NotNull
   <T extends ItemListing> IDataNode getItemListing(IServerUtils var1, T var2, TooltipNode var3);

   @NotNull
   <T extends ItemListing> Pair<List<Item>, List<Item>> collectItems(IServerUtils var1, T var2);

   @NotNull
   RangeValue convertNumber(IServerUtils var1, @Nullable NumberProvider var2);

   @Nullable
   LootContext getLootContext();

   @Nullable
   LootTable getLootTable(Either<ResourceLocation, LootTable> var1);
}
