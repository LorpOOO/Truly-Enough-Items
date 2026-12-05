package dev.lorp.tei.lootview.plugin.server;

import com.mojang.authlib.properties.Property;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.advancements.critereon.CollectionContentsPredicate;
import net.minecraft.advancements.critereon.CollectionCountsPredicate;
import net.minecraft.advancements.critereon.CollectionPredicate;
import net.minecraft.advancements.critereon.DamageSourcePredicate;
import net.minecraft.advancements.critereon.DistancePredicate;
import net.minecraft.advancements.critereon.EnchantmentPredicate;
import net.minecraft.advancements.critereon.EntityEquipmentPredicate;
import net.minecraft.advancements.critereon.EntityFlagsPredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.EntitySubPredicate;
import net.minecraft.advancements.critereon.EntityTypePredicate;
import net.minecraft.advancements.critereon.FluidPredicate;
import net.minecraft.advancements.critereon.GameTypePredicate;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.advancements.critereon.LightPredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.advancements.critereon.MobEffectsPredicate;
import net.minecraft.advancements.critereon.MovementPredicate;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.advancements.critereon.SlotsPredicate;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.advancements.critereon.TagPredicate;
import net.minecraft.advancements.critereon.CollectionCountsPredicate.Entry;
import net.minecraft.advancements.critereon.EntityPredicate.LocationWrapper;
import net.minecraft.advancements.critereon.ItemAttributeModifiersPredicate.EntryPredicate;
import net.minecraft.advancements.critereon.ItemFireworkExplosionPredicate.FireworkPredicate;
import net.minecraft.advancements.critereon.ItemWritableBookPredicate.PagePredicate;
import net.minecraft.advancements.critereon.LocationPredicate.PositionPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds.Doubles;
import net.minecraft.advancements.critereon.MinMaxBounds.Ints;
import net.minecraft.advancements.critereon.PlayerPredicate.AdvancementCriterionsPredicate;
import net.minecraft.advancements.critereon.PlayerPredicate.AdvancementDonePredicate;
import net.minecraft.advancements.critereon.PlayerPredicate.StatMatcher;
import net.minecraft.advancements.critereon.StatePropertiesPredicate.ExactMatcher;
import net.minecraft.advancements.critereon.StatePropertiesPredicate.PropertyMatcher;
import net.minecraft.advancements.critereon.StatePropertiesPredicate.RangedMatcher;
import net.minecraft.commands.arguments.NbtPathArgument.NbtPath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.Filterable;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.food.FoodProperties.PossibleEffect;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Tool.Rule;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.item.enchantment.LevelBasedValue.Clamped;
import net.minecraft.world.item.enchantment.LevelBasedValue.Constant;
import net.minecraft.world.item.enchantment.LevelBasedValue.Fraction;
import net.minecraft.world.item.enchantment.LevelBasedValue.LevelsSquared;
import net.minecraft.world.item.enchantment.LevelBasedValue.Linear;
import net.minecraft.world.item.enchantment.LevelBasedValue.Lookup;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatternLayers.Layer;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant;
import net.minecraft.world.level.storage.loot.ContainerComponentManipulator;
import net.minecraft.world.level.storage.loot.IntRange;
import net.minecraft.world.level.storage.loot.functions.ListOperation;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount.BinomialWithBonusCount;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount.Formula;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount.UniformBonusCount;
import net.minecraft.world.level.storage.loot.functions.CopyCustomDataFunction.CopyOperation;
import net.minecraft.world.level.storage.loot.functions.ListOperation.Insert;
import net.minecraft.world.level.storage.loot.functions.ListOperation.ReplaceSection;
import net.minecraft.world.level.storage.loot.functions.SetAttributesFunction.Modifier;
import net.minecraft.world.level.storage.loot.functions.SetStewEffectFunction.EffectEntry;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.jetbrains.annotations.NotNull;

public class ValueTooltipUtils {
   @NotNull
   public static TooltipBuilder getConditionTooltip(IServerUtils utils, LootItemCondition condition) {
      return utils.getConditionTooltip(utils, condition);
   }

   @NotNull
   public static TooltipBuilder getFunctionTooltip(IServerUtils utils, LootItemFunction function) {
      return utils.getFunctionTooltip(utils, function);
   }

   @NotNull
   public static TooltipBuilder getIngredientTooltip(IServerUtils utils, Ingredient ingredient) {
      return utils.getIngredientTooltip(utils, ingredient);
   }

   @NotNull
   public static TooltipBuilder getEntitySubPredicateTooltip(IServerUtils utils, EntitySubPredicate entitySubPredicate) {
      return TooltipBuilder.array(b -> b.add(utils.getEntitySubPredicateTooltip(utils, entitySubPredicate)));
   }

   @NotNull
   public static TooltipBuilder getItemSubPredicateTooltip(IServerUtils utils, ItemSubPredicate itemSubPredicate) {
      return TooltipBuilder.array(b -> b.add(utils.getItemSubPredicateTooltip(utils, itemSubPredicate)));
   }

   @NotNull
   public static TooltipBuilder getFormulaTooltip(IServerUtils utils, Formula formula) {
      TooltipBuilder tooltip = utils.getValueTooltip(utils, formula.getType().id());
      if (formula instanceof BinomialWithBonusCount(int var8, float var13)) {
         tooltip.add(utils.getValueTooltip(utils, Integer.valueOf(var8)).build(Lang.Value.EXTRA_ROUNDS));
         tooltip.add(utils.getValueTooltip(utils, Float.valueOf(var13)).build(Lang.Value.PROBABILITY));
      } else if (formula instanceof UniformBonusCount(int var14)) {
         tooltip.add(utils.getValueTooltip(utils, Integer.valueOf(var14)).build(Lang.Value.BONUS_MULTIPLIER));
      }

      return tooltip;
   }

   @NotNull
   public static TooltipBuilder getModifierTooltip(IServerUtils utils, Modifier modifier) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, modifier.attribute()).build(Lang.Value.ATTRIBUTE));
         b.add(utils.getValueTooltip(utils, modifier.operation()).build(Lang.Value.OPERATION));
         b.add(utils.getValueTooltip(utils, modifier.amount()).build(Lang.Value.AMOUNT));
         b.add(utils.getValueTooltip(utils, modifier.id()).build(Lang.Value.ID));
         b.add(utils.getValueTooltip(utils, modifier.slots()).build(Lang.Branch.EQUIPMENT_SLOTS));
      }).key(Lang.Branch.MODIFIER);
   }

   @NotNull
   public static TooltipBuilder getPairTooltip(IServerUtils utils, Pair<?, ?> pair) {
      TooltipBuilder tooltip = utils.getValueTooltip(utils, pair.getFirst());
      tooltip.add(utils.getValueTooltip(utils, pair.getSecond()).build(Lang.Value.COLOR));
      return tooltip;
   }

   @NotNull
   public static TooltipBuilder getStatePropertiesPredicateTooltip(IServerUtils utils, StatePropertiesPredicate propertiesPredicate) {
      return utils.getValueTooltip(utils, propertiesPredicate.properties());
   }

   @NotNull
   public static TooltipBuilder getDamageSourcePredicateTooltip(IServerUtils utils, DamageSourcePredicate damagePredicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, damagePredicate.tags()).build(Lang.Branch.TAGS));
         b.add(utils.getValueTooltip(utils, damagePredicate.directEntity()).build(Lang.Branch.DIRECT_ENTITY));
         b.add(utils.getValueTooltip(utils, damagePredicate.sourceEntity()).build(Lang.Branch.SOURCE_ENTITY));
         b.add(utils.getValueTooltip(utils, damagePredicate.isDirect()).build(Lang.Value.IS_DIRECT));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static <T> TooltipBuilder getTagPredicateTooltip(IServerUtils ignoredUtils, TagPredicate<T> tagPredicate) {
      return TooltipBuilder.keyValue(
         TooltipBuilder.translate(
            "tag." + tagPredicate.tag().registry().location().getPath() + "." + tagPredicate.tag().location().toLanguageKey(),
            TooltipBuilder.prettify(tagPredicate.tag().location().getPath())
         ),
         tagPredicate.expected()
      );
   }

   @NotNull
   public static TooltipBuilder getEntityPredicateTooltip(IServerUtils utils, EntityPredicate entityPredicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, entityPredicate.entityType()).build(Lang.Branch.ENTITY_TYPES));
         b.add(utils.getValueTooltip(utils, entityPredicate.distanceToPlayer()).build(Lang.Branch.DISTANCE_TO_PLAYER));
         b.add(utils.getValueTooltip(utils, entityPredicate.location()).build(Lang.Branch.LOCATION));
         b.add(utils.getValueTooltip(utils, entityPredicate.movement()).build(Lang.Branch.MOVEMENT));
         b.add(utils.getValueTooltip(utils, entityPredicate.periodicTick()).build(Lang.Value.PERIODIC_TICK));
         b.add(utils.getValueTooltip(utils, entityPredicate.effects()).build(Lang.Branch.MOB_EFFECTS));
         b.add(utils.getValueTooltip(utils, entityPredicate.nbt()).build(Lang.Value.NBT));
         b.add(utils.getValueTooltip(utils, entityPredicate.flags()).build(Lang.Branch.ENTITY_FLAGS));
         b.add(utils.getValueTooltip(utils, entityPredicate.equipment()).build(Lang.Branch.ENTITY_EQUIPMENT));
         b.add(utils.getValueTooltip(utils, entityPredicate.subPredicate()).build(Lang.Branch.ENTITY_SUB_PREDICATE));
         b.add(utils.getValueTooltip(utils, entityPredicate.vehicle()).build(Lang.Branch.VEHICLE));
         b.add(utils.getValueTooltip(utils, entityPredicate.passenger()).build(Lang.Branch.PASSENGER));
         b.add(utils.getValueTooltip(utils, entityPredicate.targetedEntity()).build(Lang.Branch.TARGETED_ENTITY));
         b.add(utils.getValueTooltip(utils, entityPredicate.team()).build(Lang.Value.TEAM));
         b.add(utils.getValueTooltip(utils, entityPredicate.slots()).build(Lang.Branch.SLOTS));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getEntityTypePredicateTooltip(IServerUtils utils, EntityTypePredicate entityTypePredicate) {
      return utils.getValueTooltip(utils, entityTypePredicate.types());
   }

   @NotNull
   public static TooltipBuilder getDistancePredicateTooltip(IServerUtils utils, DistancePredicate distancePredicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, distancePredicate.x()).build(Lang.Value.X));
         b.add(utils.getValueTooltip(utils, distancePredicate.y()).build(Lang.Value.Y));
         b.add(utils.getValueTooltip(utils, distancePredicate.z()).build(Lang.Value.Z));
         b.add(utils.getValueTooltip(utils, distancePredicate.horizontal()).build(Lang.Value.HORIZONTAL));
         b.add(utils.getValueTooltip(utils, distancePredicate.absolute()).build(Lang.Value.ABSOLUTE));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getLocationPredicateTooltip(IServerUtils utils, LocationPredicate locationPredicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, locationPredicate.position()).build(Lang.Branch.POSITION));
         b.add(utils.getValueTooltip(utils, locationPredicate.biomes()).build(Lang.Branch.BIOMES));
         b.add(utils.getValueTooltip(utils, locationPredicate.structures()).build(Lang.Branch.STRUCTURES));
         b.add(utils.getValueTooltip(utils, locationPredicate.dimension()).build(Lang.Value.DIMENSION));
         b.add(utils.getValueTooltip(utils, locationPredicate.smokey()).build(Lang.Value.SMOKEY));
         b.add(utils.getValueTooltip(utils, locationPredicate.light()).build(Lang.Value.LIGHT));
         b.add(utils.getValueTooltip(utils, locationPredicate.block()).build(Lang.Branch.BLOCK_PREDICATE));
         b.add(utils.getValueTooltip(utils, locationPredicate.fluid()).build(Lang.Branch.FLUID_PREDICATE));
         b.add(utils.getValueTooltip(utils, locationPredicate.canSeeSky()).build(Lang.Value.CAN_SEE_SKY));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getPositionPredicateTooltip(IServerUtils utils, PositionPredicate positionPredicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, positionPredicate.x()).build(Lang.Value.X));
         b.add(utils.getValueTooltip(utils, positionPredicate.y()).build(Lang.Value.Y));
         b.add(utils.getValueTooltip(utils, positionPredicate.z()).build(Lang.Value.Z));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getLightPredicateTooltip(IServerUtils utils, LightPredicate lightPredicate) {
      return utils.getValueTooltip(utils, lightPredicate.composite());
   }

   @NotNull
   public static TooltipBuilder getBlockPredicateTooltip(IServerUtils utils, BlockPredicate blockPredicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, blockPredicate.blocks()).build(Lang.Branch.BLOCKS));
         b.add(utils.getValueTooltip(utils, blockPredicate.properties()).build(Lang.Branch.PROPERTIES));
         b.add(utils.getValueTooltip(utils, blockPredicate.nbt()).build(Lang.Value.NBT));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getNbtPredicateTooltip(IServerUtils utils, NbtPredicate nbtPredicate) {
      return utils.getValueTooltip(utils, nbtPredicate.tag());
   }

   @NotNull
   public static TooltipBuilder getFluidPredicateTooltip(IServerUtils utils, FluidPredicate fluidPredicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, fluidPredicate.fluids()).build(Lang.Branch.FLUIDS));
         b.add(utils.getValueTooltip(utils, fluidPredicate.properties()).build(Lang.Branch.PROPERTIES));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getMobEffectPredicateTooltip(IServerUtils utils, MobEffectsPredicate mobEffectsPredicate) {
      return GenericTooltipUtils.getMapTooltip(utils, mobEffectsPredicate.effectMap(), GenericTooltipUtils::getMobEffectPredicateEntryTooltip);
   }

   @NotNull
   public static TooltipBuilder getEntityFlagsPredicateTooltip(IServerUtils utils, EntityFlagsPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.isOnGround()).build(Lang.Value.IS_ON_GROUND));
         b.add(utils.getValueTooltip(utils, predicate.isOnFire()).build(Lang.Value.IS_ON_FIRE));
         b.add(utils.getValueTooltip(utils, predicate.isBaby()).build(Lang.Value.IS_BABY));
         b.add(utils.getValueTooltip(utils, predicate.isCrouching()).build(Lang.Value.IS_CROUCHING));
         b.add(utils.getValueTooltip(utils, predicate.isSprinting()).build(Lang.Value.IS_SPRINTING));
         b.add(utils.getValueTooltip(utils, predicate.isSwimming()).build(Lang.Value.IS_SWIMMING));
         b.add(utils.getValueTooltip(utils, predicate.isFlying()).build(Lang.Value.IS_FLYING));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getEntityEquipmentPredicateTooltip(IServerUtils utils, EntityEquipmentPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.head()).build(Lang.Branch.HEAD));
         b.add(utils.getValueTooltip(utils, predicate.chest()).build(Lang.Branch.CHEST));
         b.add(utils.getValueTooltip(utils, predicate.legs()).build(Lang.Branch.LEGS));
         b.add(utils.getValueTooltip(utils, predicate.feet()).build(Lang.Branch.FEET));
         b.add(utils.getValueTooltip(utils, predicate.body()).build(Lang.Branch.BODY));
         b.add(utils.getValueTooltip(utils, predicate.mainhand()).build(Lang.Branch.MAINHAND));
         b.add(utils.getValueTooltip(utils, predicate.offhand()).build(Lang.Branch.OFFHAND));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getItemPredicateTooltip(IServerUtils utils, ItemPredicate itemPredicate) {
      return TooltipBuilder.array(
            b -> {
               b.add(utils.getValueTooltip(utils, itemPredicate.items()).build(Lang.Branch.ITEMS));
               b.add(utils.getValueTooltip(utils, itemPredicate.count()).build(Lang.Value.COUNT));
               b.add(utils.getValueTooltip(utils, itemPredicate.components()).build(Lang.Branch.COMPONENTS));
               b.add(
                  GenericTooltipUtils.getMapTooltip(utils, itemPredicate.subPredicates(), GenericTooltipUtils::getItemSubPredicateEntryTooltip)
                     .build(Lang.Branch.ITEM_PREDICATES)
               );
            }
         )
         .key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getEnchantmentPredicateTooltip(IServerUtils utils, EnchantmentPredicate enchantmentPredicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, enchantmentPredicate.enchantments()).build(Lang.Branch.ENCHANTMENTS));
         b.add(utils.getValueTooltip(utils, enchantmentPredicate.level()).build(Lang.Value.LEVEL));
      }).key(Lang.Branch.PREDICATE);
   }

   @NotNull
   public static TooltipBuilder getBlockPosTooltip(IServerUtils ignoredUtils, BlockPos pos) {
      return TooltipBuilder.value(pos.getX(), pos.getY(), pos.getZ());
   }

   @NotNull
   public static TooltipBuilder getCopyOperationTooltip(IServerUtils utils, CopyOperation copyOperation) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, copyOperation.sourcePath()).build(Lang.Value.SOURCE_PATH));
         b.add(utils.getValueTooltip(utils, copyOperation.targetPath()).build(Lang.Value.TARGET_PATH));
         b.add(utils.getValueTooltip(utils, copyOperation.op()).build(Lang.Value.MERGE_STRATEGY));
      }).key(Lang.Branch.OPERATION);
   }

   @NotNull
   public static TooltipBuilder getEffectEntryTooltip(IServerUtils utils, EffectEntry entry) {
      return utils.getValueTooltip(utils, entry.effect()).add(utils.getValueTooltip(utils, entry.duration()).build(Lang.Value.DURATION));
   }

   @NotNull
   public static TooltipBuilder getAdvancementDonePredicateTooltip(IServerUtils utils, AdvancementDonePredicate predicate) {
      return utils.getValueTooltip(utils, Boolean.valueOf(predicate.state())).key(Lang.Value.DONE);
   }

   @NotNull
   public static TooltipBuilder getAdvancementCriterionsPredicateTooltip(IServerUtils utils, AdvancementCriterionsPredicate predicate) {
      return GenericTooltipUtils.getMapTooltip(utils, predicate.criterions(), GenericTooltipUtils::getCriterionEntryTooltip).key(Lang.Branch.CRITERIONS);
   }

   @NotNull
   public static TooltipBuilder getItemStackTooltip(IServerUtils utils, ItemStack item) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, item.getItem()).build(Lang.Value.ITEM));
         b.add(utils.getValueTooltip(utils, Integer.valueOf(item.getCount())).build(Lang.Value.COUNT));
         b.add(utils.getValueTooltip(utils, item.getComponents()).build(Lang.Branch.COMPONENTS));
      }).key(Lang.Branch.ITEM);
   }

   @NotNull
   public static TooltipBuilder getNumberProviderTooltip(IServerUtils utils, NumberProvider value) {
      return TooltipBuilder.value(utils.convertNumber(utils, value));
   }

   @NotNull
   public static TooltipBuilder getIntRangeTooltip(IServerUtils utils, IntRange range) {
      return TooltipBuilder.value(RangeValue.rangeToString(utils.convertNumber(utils, range.min), utils.convertNumber(utils, range.max)));
   }

   @NotNull
   public static TooltipBuilder getMinMaxBoundsTooltip(IServerUtils ignoredUtils, Ints ints) {
      return ints != Ints.ANY ? TooltipBuilder.value(GenericTooltipUtils.toString(ints)) : TooltipBuilder.empty();
   }

   @NotNull
   public static TooltipBuilder getMinMaxBoundsTooltip(IServerUtils ignoredUtils, Doubles doubles) {
      return doubles != Doubles.ANY ? TooltipBuilder.value(GenericTooltipUtils.toString(doubles)) : TooltipBuilder.empty();
   }

   @NotNull
   public static TooltipBuilder getPropertyMatcherTooltip(IServerUtils ignoredUtils, PropertyMatcher propertyMatcher) {
      String name = propertyMatcher.name();
      if (propertyMatcher.valueMatcher() instanceof ExactMatcher(String var6)) {
         return TooltipBuilder.keyValue(name, var6);
      } else if (propertyMatcher.valueMatcher() instanceof RangedMatcher(Optional<String> min, Optional<String> max)) {
         if (min.isPresent()) {
            if (max.isPresent()) {
               return TooltipBuilder.value(name, min.get(), max.get()).key(Lang.Value.RANGED_BOTH);
            }

            return TooltipBuilder.value(name, min.get()).key(Lang.Value.RANGED_GTE);
         }

         if (max.isPresent()) {
            return TooltipBuilder.value(name, max.get()).key(Lang.Value.RANGED_LTE);
         }

         return TooltipBuilder.value(name).key(Lang.Value.RANGED_ANY);
      } else {
         return TooltipBuilder.empty();
      }
   }

   @NotNull
   public static TooltipBuilder getStatMatcherTooltip(IServerUtils utils, StatMatcher<?> stat) {
      String key = TooltipBuilder.translate(((TranslatableContents)stat.type().getDisplayName().getContents()).getKey());
      Holder<?> value = stat.value();
      return TooltipBuilder.array(
         b -> {
            if (value.value() instanceof Item item) {
               b.add(
                  utils.getValueTooltip(utils, item)
                     .add(TooltipBuilder.keyValue(key, GenericTooltipUtils.toString(stat.range())).build())
                     .build(Lang.Value.ITEM)
               );
            } else if (value.value() instanceof Block block) {
               b.add(
                  utils.getValueTooltip(utils, block)
                     .add(TooltipBuilder.keyValue(key, GenericTooltipUtils.toString(stat.range())).build())
                     .build(Lang.Value.BLOCK)
               );
            } else if (value.value() instanceof EntityType<?> entityType) {
               b.add(
                  utils.getValueTooltip(utils, entityType)
                     .add(TooltipBuilder.keyValue(key, GenericTooltipUtils.toString(stat.range())).build())
                     .build(Lang.Value.ENTITY_TYPE)
               );
            } else if (value.value() instanceof ResourceLocation resourceLocation) {
               b.add(
                  utils.getValueTooltip(utils, resourceLocation)
                     .add(
                        TooltipBuilder.keyValue(
                              TooltipBuilder.translate(GenericTooltipUtils.getStatTranslationKey(resourceLocation)), GenericTooltipUtils.toString(stat.range())
                           )
                           .build()
                     )
                     .build(Lang.Value.ID)
               );
            }
         }
      );
   }

   @NotNull
   public static TooltipBuilder getListOperationTooltip(IServerUtils utils, ListOperation operation) {
      TooltipBuilder tooltip = utils.getValueTooltip(utils, operation.mode());
      if (operation instanceof Insert(int var8)) {
         tooltip.add(utils.getValueTooltip(utils, Integer.valueOf(var8)).build(Lang.Value.OFFSET));
      } else if (operation instanceof ReplaceSection(int var13, Optional<Integer> var14)) {
         tooltip.add(utils.getValueTooltip(utils, Integer.valueOf(var13)).build(Lang.Value.OFFSET));
         tooltip.add(utils.getValueTooltip(utils, var14).build(Lang.Value.SIZE));
      }

      return tooltip;
   }

   @NotNull
   public static <T> TooltipBuilder getFilterableTooltip(IServerUtils utils, Filterable<T> data) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, data.raw()).build(Lang.Value.RAW));
         b.add(utils.getValueTooltip(utils, data.filtered()).build(Lang.Value.FILTERED));
      });
   }

   @NotNull
   public static TooltipBuilder getFireworkPredicateTooltip(IServerUtils utils, FireworkPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.shape()).build(Lang.Value.SHAPE));
         b.add(utils.getValueTooltip(utils, predicate.trail()).build(Lang.Value.TRAIL));
         b.add(utils.getValueTooltip(utils, predicate.twinkle()).build(Lang.Value.TWINKLE));
         b.key(Lang.Branch.FIREWORK);
      });
   }

   @NotNull
   public static TooltipBuilder getContainerComponentManipulatorTooltip(IServerUtils utils, ContainerComponentManipulator<?> component) {
      return utils.getValueTooltip(utils, component.type());
   }

   @NotNull
   public static TooltipBuilder getNbtPathTooltip(IServerUtils utils, NbtPath provider) {
      return utils.getValueTooltip(utils, provider.asString());
   }

   @NotNull
   public static TooltipBuilder getDataComponentPredicateTooltip(IServerUtils utils, DataComponentPredicate dataComponentPredicate) {
      return dataComponentPredicate != DataComponentPredicate.EMPTY
         ? utils.getValueTooltip(utils, dataComponentPredicate.expectedComponents)
         : TooltipBuilder.empty();
   }

   @NotNull
   public static TooltipBuilder getTypedDataComponentTooltip(IServerUtils utils, TypedDataComponent<?> typedDataComponent) {
      return utils.getValueTooltip(utils, typedDataComponent.type())
         .add(utils.getDataComponentTypeTooltip(utils, typedDataComponent.type(), typedDataComponent.value()));
   }

   @NotNull
   public static TooltipBuilder getPagePredicateTooltip(IServerUtils ignoredUtils, PagePredicate predicate) {
      return TooltipBuilder.value(predicate.contents()).key(Lang.Value.PAGE);
   }

   @NotNull
   public static TooltipBuilder getPagePredicateTooltip(
      IServerUtils utils, net.minecraft.advancements.critereon.ItemWrittenBookPredicate.PagePredicate predicate
   ) {
      return TooltipBuilder.component(utils.lookupProvider(), predicate.contents()).key(Lang.Value.PAGE);
   }

   @NotNull
   public static TooltipBuilder getEntryPredicateTooltip(IServerUtils utils, EntryPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.attribute()).build(Lang.Branch.ATTRIBUTES));
         b.add(utils.getValueTooltip(utils, predicate.id()).build(Lang.Value.ID));
         b.add(utils.getValueTooltip(utils, predicate.amount()).build(Lang.Value.AMOUNT));
         b.add(utils.getValueTooltip(utils, predicate.operation()).build(Lang.Value.OPERATION));
         b.add(utils.getValueTooltip(utils, predicate.slot()).build(Lang.Value.SLOT));
         b.key(Lang.Branch.MODIFIER);
      });
   }

   @NotNull
   public static TooltipBuilder getDataComponentPatchTooltip(IServerUtils utils, DataComponentPatch data) {
      return GenericTooltipUtils.getMapTooltip(utils, data.map, GenericTooltipUtils::getDataComponentPatchEntryTooltip);
   }

   @NotNull
   public static TooltipBuilder getFireworkExplosionTooltip(IServerUtils utils, FireworkExplosion data) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, data.shape()).build(Lang.Value.SHAPE));
         b.add(utils.getValueTooltip(utils, data.colors()).build(Lang.Value.COLORS));
         b.add(utils.getValueTooltip(utils, data.fadeColors()).build(Lang.Value.FADE_COLORS));
         b.add(utils.getValueTooltip(utils, Boolean.valueOf(data.hasTrail())).build(Lang.Value.HAS_TRAIL));
         b.add(utils.getValueTooltip(utils, Boolean.valueOf(data.hasTwinkle())).build(Lang.Value.HAS_TWINKLE));
         b.key(Lang.Branch.EXPLOSION);
      });
   }

   @NotNull
   public static TooltipBuilder getItemAttributeModifiersEntryTooltip(IServerUtils utils, net.minecraft.world.item.component.ItemAttributeModifiers.Entry entry) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, entry.attribute()).build(Lang.Value.ATTRIBUTE));
         b.add(utils.getValueTooltip(utils, entry.modifier()).build(Lang.Branch.MODIFIER));
         b.add(utils.getValueTooltip(utils, entry.slot()).build(Lang.Value.SLOT));
         b.key(Lang.Branch.MODIFIER);
      });
   }

   @NotNull
   public static TooltipBuilder getAttributeModifierTooltip(IServerUtils utils, AttributeModifier modifier) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, modifier.id()).build(Lang.Value.ID));
         b.add(utils.getValueTooltip(utils, Double.valueOf(modifier.amount())).build(Lang.Value.AMOUNT));
         b.add(utils.getValueTooltip(utils, modifier.operation()).build(Lang.Value.OPERATION));
      });
   }

   @NotNull
   public static TooltipBuilder getPossibleEffectTooltip(IServerUtils utils, PossibleEffect effect) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, effect.effect()).build(Lang.Branch.EFFECT));
         b.add(utils.getValueTooltip(utils, Float.valueOf(effect.probability())).build(Lang.Value.PROBABILITY));
      }).key(Lang.Branch.POSSIBLE_EFFECT);
   }

   @NotNull
   public static TooltipBuilder getMobEffectInstanceTooltip(IServerUtils utils, MobEffectInstance effect) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, effect.getEffect()).build(Lang.Value.EFFECT));
         b.add(utils.getValueTooltip(utils, Integer.valueOf(effect.getDuration())).build(Lang.Value.DURATION));
         b.add(utils.getValueTooltip(utils, Integer.valueOf(effect.getAmplifier())).build(Lang.Value.AMPLIFIER));
         b.add(utils.getValueTooltip(utils, Boolean.valueOf(effect.isAmbient())).build(Lang.Value.AMBIENT));
         b.add(utils.getValueTooltip(utils, Boolean.valueOf(effect.isVisible())).build(Lang.Value.IS_VISIBLE));
         b.add(utils.getValueTooltip(utils, Boolean.valueOf(effect.showIcon())).build(Lang.Value.SHOW_ICON));
         if (effect.hiddenEffect != null) {
            b.add(utils.getValueTooltip(utils, effect.hiddenEffect).build(Lang.Branch.HIDDEN_EFFECT));
         }
      }).key(Lang.Branch.EFFECT);
   }

   @NotNull
   public static TooltipBuilder getRuleTooltip(IServerUtils utils, Rule rule) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, rule.blocks()).build(Lang.Branch.BLOCKS));
         b.add(utils.getValueTooltip(utils, rule.correctForDrops()).build(Lang.Value.CORRECT_FOR_DROPS));
         b.add(utils.getValueTooltip(utils, rule.speed()).build(Lang.Value.SPEED));
      }).key(Lang.Branch.RULE);
   }

   @NotNull
   public static TooltipBuilder getMapDecorationEntryTooltip(IServerUtils utils, net.minecraft.world.item.component.MapDecorations.Entry entry) {
      return utils.getValueTooltip(utils, entry.type())
         .add(utils.getValueTooltip(utils, Double.valueOf(entry.x())).build(Lang.Value.X))
         .add(utils.getValueTooltip(utils, Double.valueOf(entry.z())).build(Lang.Value.Z))
         .add(utils.getValueTooltip(utils, Float.valueOf(entry.rotation())).build(Lang.Value.ROTATION));
   }

   @NotNull
   public static TooltipBuilder getDataComponentMapTooltip(IServerUtils utils, DataComponentMap map) {
      return !map.isEmpty()
         ? TooltipBuilder.array(
            b -> map.stream()
                  .filter(
                     typedDataComponent -> !Objects.equals(DataComponents.COMMON_ITEM_COMPONENTS.get(typedDataComponent.type()), typedDataComponent.value())
                  )
                  .sorted(Comparator.comparing(v -> Objects.requireNonNull(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(v.type())).toString()))
                  .forEach(action -> {
                     TooltipBuilder t = utils.getValueTooltip(utils, action.type());
                     t.add(utils.getDataComponentTypeTooltip(utils, action.type(), action.value()));
                     b.add(t);
                  })
         )
         : TooltipBuilder.empty();
   }

   @NotNull
   public static TooltipBuilder getSuspiciousStewEffectEntryTooltip(IServerUtils utils, net.minecraft.world.item.component.SuspiciousStewEffects.Entry entry) {
      return utils.getValueTooltip(utils, entry.effect()).add(utils.getValueTooltip(utils, Integer.valueOf(entry.duration())).build(Lang.Value.DURATION));
   }

   @NotNull
   public static TooltipBuilder getGlobalPosTooltip(IServerUtils utils, GlobalPos globalPos) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, globalPos.dimension()).build(Lang.Value.DIMENSION));
         b.add(utils.getValueTooltip(utils, globalPos.pos()).build(Lang.Multi.POSITON));
      });
   }

   @NotNull
   public static TooltipBuilder getBeehiveBlockEntityOccupantTooltip(IServerUtils utils, Occupant occupant) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, occupant.entityData().copyTag().getAsString()).build(Lang.Value.ENTITY_DATA));
         b.add(utils.getValueTooltip(utils, Integer.valueOf(occupant.ticksInHive())).build(Lang.Value.TICKS_IN_HIVE));
         b.add(utils.getValueTooltip(utils, Integer.valueOf(occupant.minTicksInHive())).build(Lang.Value.MIN_TICKS_IN_HIVE));
         b.key(Lang.Branch.OCCUPANT);
      });
   }

   @NotNull
   public static TooltipBuilder getAuthPropertyTooltip(IServerUtils utils, Property property) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, property.name()).build(Lang.Value.NAME));
         b.add(utils.getValueTooltip(utils, property.value()).build(Lang.Value.VALUE));
         if (property.signature() != null) {
            b.add(utils.getValueTooltip(utils, property.signature()).build(Lang.Value.SIGNATURE));
         }
      }).key(Lang.Branch.PROPERTY);
   }

   @NotNull
   public static <A, B extends Predicate<A>> TooltipBuilder getCollectionCountsPredicateEntryTooltip(IServerUtils utils, Entry<A, B> entry) {
      return utils.getValueTooltip(utils, entry.test()).add(utils.getValueTooltip(utils, entry.count()).build(Lang.Value.COUNT));
   }

   @NotNull
   public static TooltipBuilder getBannerPatternLayersTooltip(IServerUtils utils, BannerPatternLayers bannerPatternLayers) {
      return utils.getValueTooltip(utils, bannerPatternLayers.layers());
   }

   @NotNull
   public static TooltipBuilder getBannerPatternLayerTooltip(IServerUtils utils, Layer layer) {
      return utils.getValueTooltip(utils, layer.pattern()).add(utils.getValueTooltip(utils, layer.color()).build(Lang.Value.COLOR));
   }

   @NotNull
   public static TooltipBuilder getGameTypePredicateTooltip(IServerUtils utils, GameTypePredicate gameType) {
      return utils.getValueTooltip(utils, gameType.types());
   }

   @NotNull
   public static TooltipBuilder getLevelBasedValueTooltip(IServerUtils utils, LevelBasedValue levelBasedValue) {
      return TooltipBuilder.array(
         b -> {
            switch (levelBasedValue) {
               case Constant(float patt8$temp) -> b.add(utils.getValueTooltip(utils, Float.valueOf(patt8$temp)).build(Lang.Value.CONSTANT));
               case Clamped(LevelBasedValue value, float patt10$temp, float patt11$temp) -> b.add(
                     TooltipBuilder.array(
                        c -> c.add(utils.getValueTooltip(utils, value).build(Lang.Branch.VALUE))
                              .add(utils.getValueTooltip(utils, Float.valueOf(patt10$temp)).build(Lang.Value.MIN))
                              .add(utils.getValueTooltip(utils, Float.valueOf(patt11$temp)).build(Lang.Value.MAX))
                              .build(Lang.Branch.CLAMPED)
                     )
                  );
               case Fraction(LevelBasedValue patt12$temp, LevelBasedValue patt13$temp) -> b.add(
                     TooltipBuilder.array(
                        c -> c.add(utils.getValueTooltip(utils, patt12$temp).build(Lang.Branch.NUMERATOR))
                              .add(utils.getValueTooltip(utils, patt13$temp).build(Lang.Branch.DENOMINATOR))
                              .build(Lang.Branch.FRACTION)
                     )
                  );
               case Linear(float patt14$temp, float patt15$temp) -> b.add(
                     TooltipBuilder.array(
                        c -> c.add(utils.getValueTooltip(utils, Float.valueOf(patt14$temp)).build(Lang.Value.BASE))
                              .add(utils.getValueTooltip(utils, Float.valueOf(patt15$temp)).build(Lang.Value.PER_LEVEL))
                              .build(Lang.Branch.LINEAR)
                     )
                  );
               case LevelsSquared(float patt16$temp) -> b.add(
                     TooltipBuilder.array(
                        c -> c.add(utils.getValueTooltip(utils, Float.valueOf(patt16$temp)).build(Lang.Value.ADDED)).build(Lang.Branch.LEVEL_SQUARED)
                     )
                  );
               case Lookup(List<Float> patt17$temp, LevelBasedValue patt18$temp) -> b.add(
                     TooltipBuilder.array(
                        c -> c.add(utils.getValueTooltip(utils, patt17$temp.toString()).build(Lang.Value.VALUES))
                              .add(utils.getValueTooltip(utils, patt18$temp).build(Lang.Branch.FALLBACK))
                              .build(Lang.Branch.LOOKUP)
                     )
                  );
               default -> {
               }
            }
         }
      );
   }

   @NotNull
   public static TooltipBuilder getLocationWrapperTooltip(IServerUtils utils, LocationWrapper locationWrapper) {
      return !locationWrapper.located().isPresent() && !locationWrapper.affectsMovement().isPresent() && !locationWrapper.steppingOn().isPresent()
         ? TooltipBuilder.empty()
         : TooltipBuilder.array(b -> {
            b.add(utils.getValueTooltip(utils, locationWrapper.located()).build(Lang.Branch.LOCATED));
            b.add(utils.getValueTooltip(utils, locationWrapper.steppingOn()).build(Lang.Branch.STEPPING_ON_LOCATION));
            b.add(utils.getValueTooltip(utils, locationWrapper.affectsMovement()).build(Lang.Branch.AFFECTS_MOVEMENT));
         });
   }

   @NotNull
   public static TooltipBuilder getMovementPredicateTooltip(IServerUtils utils, MovementPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.x()).build(Lang.Value.X));
         b.add(utils.getValueTooltip(utils, predicate.y()).build(Lang.Value.Y));
         b.add(utils.getValueTooltip(utils, predicate.z()).build(Lang.Value.Z));
         b.add(utils.getValueTooltip(utils, predicate.speed()).build(Lang.Value.SPEED));
         b.add(utils.getValueTooltip(utils, predicate.horizontalSpeed()).build(Lang.Value.HORIZONTAL_SPEED));
         b.add(utils.getValueTooltip(utils, predicate.verticalSpeed()).build(Lang.Value.VERTICAL_SPEED));
         b.add(utils.getValueTooltip(utils, predicate.fallDistance()).build(Lang.Value.FALL_DISTANCE));
      });
   }

   @NotNull
   public static TooltipBuilder getSlotPredicateTooltip(IServerUtils utils, SlotsPredicate predicate) {
      return GenericTooltipUtils.getMapTooltip(utils, predicate.slots(), GenericTooltipUtils::getSlotRangePredicateEntryTooltip);
   }

   @NotNull
   public static TooltipBuilder getHolderSetTooltip(IServerUtils utils, HolderSet<?> holderSet) {
      Either<TagKey<?>, List<Holder<?>>> either = (Either) holderSet.unwrap();
      Optional<TagKey<?>> left = either.left();
      Optional<List<Holder<?>>> right = either.right();
      return left.isEmpty() && right.orElse(List.of()).isEmpty()
         ? TooltipBuilder.empty()
         : left.<TooltipBuilder>map(tagKey -> TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, tagKey).key(Lang.Value.TAG))))
            .orElseGet(() -> TooltipBuilder.branch(b -> {
                  List<Holder<?>> list = right.get();
                  if (!list.isEmpty()) {
                     list.forEach(holder -> b.add(utils.getValueTooltip(utils, holder)));
                  }
               }));
   }

   @NotNull
   public static <A, B extends Predicate<A>> TooltipBuilder getCollectionPredicateTooltip(IServerUtils utils, CollectionPredicate<A, B> predicate) {
      return TooltipBuilder.array(
         b -> b.add(utils.getValueTooltip(utils, predicate.contains()).build(Lang.Branch.CONTAINS))
               .add(utils.getValueTooltip(utils, predicate.counts()).build(Lang.Branch.COUNTS))
               .add(utils.getValueTooltip(utils, predicate.size()).build(Lang.Value.SIZE))
      );
   }

   @NotNull
   public static <A, B extends Predicate<A>> TooltipBuilder getCollectionContentsPredicateTooltip(
      IServerUtils utils, CollectionContentsPredicate<A, B> predicate
   ) {
      return utils.getValueTooltip(utils, predicate.unpack());
   }

   @NotNull
   public static <A, B extends Predicate<A>> TooltipBuilder getCollectionCountsPredicateTooltip(IServerUtils utils, CollectionCountsPredicate<A, B> predicate) {
      return utils.getValueTooltip(utils, predicate.unpack());
   }
}
