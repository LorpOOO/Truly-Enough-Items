package dev.lorp.tei.lootview.plugin.server;

import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import dev.lorp.tei.lootview.core.language.CoreLang;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipContext;
import dev.lorp.tei.lootview.api.IServerUtils;
import java.util.Objects;
import net.minecraft.advancements.critereon.EntitySubPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.storage.loot.entries.CompositeEntryBase;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public class MissingTooltipUtils {
   private static final Logger LOGGER = LogUtils.getLogger();

   @NotNull
   public static TooltipBuilder getMissingEntryTooltip(IServerUtils utils, LootPoolEntryContainer entry) {
      TooltipBuilder tooltip = RegistriesTooltipUtils.getEntryTypeTooltip(utils, entry.getType());

      try {
         RegistryOps<JsonElement> registryOps = RegistryOps.create(JsonOps.INSTANCE, utils.lookupProvider());
         MapCodec<LootPoolEntryContainer> codec = (MapCodec)entry.getType().codec();
         JsonElement jsonElement = (JsonElement)codec.codec().encodeStart(registryOps, entry).getPartialOrThrow();
         tooltip.add(TooltipUtils.getJsonTooltip(utils, jsonElement));
      } catch (Throwable var6) {
         if (utils.getConfiguration().logMoreStatistics) {
            LOGGER.warn(
               "Failed to get entry info from serialized data for {} in {}",
               new Object[]{BuiltInRegistries.LOOT_POOL_ENTRY_TYPE.getKey(entry.getType()), TooltipContext.get(), var6}
            );
         }

         TooltipUtils.addObjectFields(utils, tooltip, entry, CompositeEntryBase.class);
      }

      return tooltip.key(CoreLang.Utils.AUTO_DETECTED);
   }

   @NotNull
   public static TooltipBuilder getMissingFunctionTooltip(IServerUtils utils, LootItemFunction function) {
      TooltipBuilder tooltip = RegistriesTooltipUtils.getFunctionTypeTooltip(utils, function.getType());

      try {
         RegistryOps<JsonElement> registryOps = RegistryOps.create(JsonOps.INSTANCE, utils.lookupProvider());
         MapCodec<LootItemFunction> codec = (MapCodec)function.getType().codec();
         JsonElement jsonElement = (JsonElement)codec.codec().encodeStart(registryOps, function).getPartialOrThrow();
         tooltip.add(TooltipUtils.getJsonTooltip(utils, jsonElement));
      } catch (Throwable var6) {
         if (utils.getConfiguration().logMoreStatistics) {
            LOGGER.warn(
               "Failed to get function info from serialized data for {} in {}",
               new Object[]{BuiltInRegistries.LOOT_FUNCTION_TYPE.getKey(function.getType()), TooltipContext.get(), var6}
            );
         }

         TooltipUtils.addObjectFields(utils, tooltip, function, LootItemFunction.class);
      }

      return tooltip.key(CoreLang.Utils.AUTO_DETECTED);
   }

   @NotNull
   public static TooltipBuilder getMissingConditionTooltip(IServerUtils utils, LootItemCondition condition) {
      TooltipBuilder tooltip = RegistriesTooltipUtils.getConditionTypeTooltip(utils, condition.getType());

      try {
         RegistryOps<JsonElement> registryOps = RegistryOps.create(JsonOps.INSTANCE, utils.lookupProvider());
         MapCodec<LootItemCondition> codec = (MapCodec)condition.getType().codec();
         JsonElement jsonElement = (JsonElement)codec.codec().encodeStart(registryOps, condition).getPartialOrThrow();
         tooltip.add(TooltipUtils.getJsonTooltip(utils, jsonElement));
      } catch (Throwable var6) {
         if (utils.getConfiguration().logMoreStatistics) {
            LOGGER.warn(
               "Failed to get condition info from serialized data for {} in {}",
               new Object[]{BuiltInRegistries.LOOT_CONDITION_TYPE.getKey(condition.getType()), TooltipContext.get(), var6}
            );
         }

         TooltipUtils.addObjectFields(utils, tooltip, condition, LootItemCondition.class);
      }

      return tooltip.key(CoreLang.Utils.AUTO_DETECTED);
   }

   @NotNull
   public static TooltipBuilder getMissingIngredientTooltip(IServerUtils utils, Ingredient ingredient) {
      TooltipBuilder tooltip = TooltipBuilder.value(ingredient.getClass().getName());

      try {
         RegistryOps<JsonElement> registryOps = RegistryOps.create(JsonOps.INSTANCE, utils.lookupProvider());
         JsonElement jsonElement = (JsonElement)Ingredient.CODEC.encodeStart(registryOps, ingredient).getPartialOrThrow();
         tooltip.add(TooltipUtils.getJsonTooltip(utils, jsonElement));
      } catch (Throwable var5) {
         if (utils.getConfiguration().logMoreStatistics) {
            LOGGER.warn(
               "Failed to get ingredient info from serialized data for {} in {}", new Object[]{ingredient.getClass().getName(), TooltipContext.get(), var5}
            );
         }

         TooltipUtils.addObjectFields(utils, tooltip, ingredient, Ingredient.class);
      }

      return tooltip.key(CoreLang.Utils.AUTO_DETECTED);
   }

   @NotNull
   public static TooltipBuilder getMissingItemSubPredicateTooltip(IServerUtils utils, ItemSubPredicate predicate) {
      TooltipBuilder tooltip = TooltipBuilder.value(predicate.getClass().getName());
      TooltipUtils.addObjectFields(utils, tooltip, predicate, ItemSubPredicate.class);
      return tooltip.key(CoreLang.Utils.AUTO_DETECTED);
   }

   @NotNull
   public static TooltipBuilder getMissingEntitySubPredicateTooltip(IServerUtils utils, EntitySubPredicate predicate) {
      TooltipBuilder tooltip = RegistriesTooltipUtils.getEntitySubPredicateTooltip(utils, predicate);

      try {
         RegistryOps<JsonElement> registryOps = RegistryOps.create(JsonOps.INSTANCE, utils.lookupProvider());
         MapCodec<EntitySubPredicate> codec = (MapCodec)predicate.codec();
         JsonElement jsonElement = (JsonElement)codec.codec().encodeStart(registryOps, predicate).getPartialOrThrow();
         tooltip.add(TooltipUtils.getJsonTooltip(utils, jsonElement));
      } catch (Throwable var6) {
         if (utils.getConfiguration().logMoreStatistics) {
            LOGGER.warn(
               "Failed to get entity sub predicate info from serialized data for {} in {}",
               new Object[]{BuiltInRegistries.ENTITY_SUB_PREDICATE_TYPE.getKey(predicate.codec()), TooltipContext.get(), var6}
            );
         }

         TooltipUtils.addObjectFields(utils, tooltip, predicate, EntitySubPredicate.class);
      }

      return tooltip.key(CoreLang.Utils.AUTO_DETECTED);
   }

   @NotNull
   public static TooltipBuilder getMissingDataComponentTypeTooltip(IServerUtils utils, DataComponentType<?> type, Object value) {
      TooltipBuilder tooltip = RegistriesTooltipUtils.getDataComponentTypeTooltip(utils, type);

      try {
         RegistryOps<JsonElement> registryOps = RegistryOps.create(JsonOps.INSTANCE, utils.lookupProvider());
         Codec<Object> codec = (Codec)type.codec();
         JsonElement jsonElement = (JsonElement)Objects.requireNonNull(codec).encodeStart(registryOps, value).getPartialOrThrow();
         tooltip.add(TooltipUtils.getJsonTooltip(utils, jsonElement));
      } catch (Throwable var7) {
         if (utils.getConfiguration().logMoreStatistics) {
            LOGGER.warn(
               "Failed to get data component type info from serialized data for {} in {}",
               new Object[]{BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type), TooltipContext.get(), var7}
            );
         }
      }

      return tooltip.key(CoreLang.Utils.AUTO_DETECTED);
   }

   @NotNull
   public static TooltipBuilder getMissingItemListingTooltip(IServerUtils utils, ItemListing itemListing) {
      TooltipBuilder tooltip = TooltipBuilder.value(itemListing.getClass().getName());
      TooltipUtils.addObjectFields(utils, tooltip, itemListing, ItemListing.class);
      return tooltip.key(CoreLang.Utils.AUTO_DETECTED);
   }

   @NotNull
   public static TooltipBuilder getMissingValueTooltip(IServerUtils ignoredUtils, Object object) {
      return TooltipBuilder.error("[" + object.getClass().getTypeName() + "]").key(CoreLang.Utils.NOT_IMPLEMENTED);
   }
}
