package dev.lorp.tei.lootview.plugin.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IServerUtils;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.item.enchantment.LevelBasedValue.Clamped;
import net.minecraft.world.item.enchantment.LevelBasedValue.Constant;
import net.minecraft.world.item.enchantment.LevelBasedValue.Fraction;
import net.minecraft.world.item.enchantment.LevelBasedValue.LevelsSquared;
import net.minecraft.world.item.enchantment.LevelBasedValue.Linear;
import net.minecraft.world.item.enchantment.LevelBasedValue.Lookup;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.functions.LimitCount;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.SetAttributesFunction;
import net.minecraft.world.level.storage.loot.functions.SetEnchantmentsFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.functions.SetNameFunction;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount.BinomialWithBonusCount;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount.Formula;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount.OreDrops;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount.UniformBonusCount;
import net.minecraft.world.level.storage.loot.functions.SetAttributesFunction.Modifier;
import net.minecraft.world.level.storage.loot.predicates.BonusLevelTableCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithEnchantedBonusCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProviders;
import org.jetbrains.annotations.NotNull;

public class TooltipUtils {
   public static ItemStack getItemStack(IServerUtils utils, ItemStack itemStack, List<LootItemFunction> functions) {
      for (LootItemFunction function : functions) {
         itemStack = utils.applyItemStackModifier(utils, function, itemStack);
      }

      return itemStack;
   }

   public static void applyRandomChance(IServerUtils utils, LootItemRandomChanceCondition condition, EnchantedRanges chance) {
      chance.modifyAllEntries(range -> range.multiply(utils.convertNumber(utils, condition.chance())));
   }

   public static void applyRandomChanceWithLooting(IServerUtils ignoredUtils, LootItemRandomChanceWithEnchantedBonusCondition condition, EnchantedRanges chance) {
      chance.computeAllLevels(
         condition.enchantment(),
         (level, value) -> level > 0
               ? value.multiply(calculateCount(condition.enchantedChance(), value, level))
               : value.multiply(condition.unenchantedChance())
      );
   }

   public static void applyTableBonus(IServerUtils ignoredUtils, BonusLevelTableCondition condition, EnchantedRanges chance) {
      if (!condition.values().isEmpty()) {
         chance.computeAllLevels(
            condition.enchantment(), (level, value) -> level < condition.values().size() ? value.multiply((Float)condition.values().get(level)) : value
         );
      }
   }

   public static void applySetCount(IServerUtils utils, SetItemCountFunction function, EnchantedRanges count) {
      if (function.predicates.isEmpty()) {
         RangeValue modifierValue = utils.convertNumber(utils, function.value);
         count.modifyAllEntries(value -> function.add ? value.add(modifierValue) : modifierValue);
      }
   }

   public static void applyBonus(IServerUtils ignoredUtils, ApplyBonusCount function, EnchantedRanges count) {
      if (function.predicates.isEmpty()) {
         count.computeAllLevels(function.enchantment, (level, value) -> calculateCount(function, value, level));
      }
   }

   public static void applyLimitCount(IServerUtils utils, LimitCount function, EnchantedRanges bonusCount) {
      if (function.predicates.isEmpty()) {
         RangeValue limitMin = utils.convertNumber(utils, function.limiter.min);
         RangeValue limitMax = utils.convertNumber(utils, function.limiter.max);
         bonusCount.modifyAllEntries(value -> value.clamp(limitMin, limitMax));
      }
   }

   public static void applyLootingEnchant(IServerUtils utils, EnchantedCountIncreaseFunction function, EnchantedRanges count) {
      if (function.predicates.isEmpty()) {
         RangeValue modifierBonus = utils.convertNumber(utils, function.value);
         RangeValue floorLimit = new RangeValue(false, true);
         RangeValue ceilLimit = function.limit > 0 ? new RangeValue((float)function.limit) : null;
         count.computeLevels(function.enchantment, (level, value) -> {
            RangeValue updatedValue = value.add(modifierBonus.multiply((float)level.intValue()));
            if (ceilLimit != null) {
               updatedValue = updatedValue.clamp(floorLimit, ceilLimit);
            }

            return updatedValue;
         });
      }
   }

   @NotNull
   public static ItemStack applyEnchantRandomlyItemStackModifier(IServerUtils utils, EnchantRandomlyFunction function, ItemStack itemStack) {
      if (itemStack.isEnchantable() && function.predicates.isEmpty()) {
         boolean isBook = itemStack.is(Items.BOOK);
         boolean compatible = !isBook && function.onlyCompatible;
         ItemStack finalItemStack = itemStack;
         Optional<HolderSet<Enchantment>> enchantments = function.options;
         if (enchantments.isEmpty()) {
            List<Holder<Enchantment>> list = function.options
               .<Stream<Holder<Enchantment>>>map(HolderSet::stream)
               .orElseGet(() -> utils.lookupProvider().lookupOrThrow(Registries.ENCHANTMENT).listElements().map(Function.identity()))
               .filter(ref -> compatible || ((Enchantment)ref.value()).canEnchant(finalItemStack))
               .toList();
            if (list.size() == 1) {
               enchantments = Optional.of(HolderSet.direct(new Holder[]{list.getFirst()}));
            }
         }

         if (enchantments.isPresent()
            && enchantments.get().size() == 1
            && ((Enchantment)enchantments.get().get(0).value()).getMinLevel() == ((Enchantment)enchantments.get().get(0).value()).getMaxLevel()) {
            itemStack.enchant(enchantments.get().get(0), ((Enchantment)enchantments.get().get(0).value()).getMaxLevel());
         } else if (isBook) {
            itemStack = Items.ENCHANTED_BOOK.getDefaultInstance();
         } else {
            itemStack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
         }
      }

      return itemStack;
   }

   @NotNull
   public static ItemStack applyEnchantWithLevelsItemStackModifier(IServerUtils ignoredUtils, EnchantWithLevelsFunction function, ItemStack itemStack) {
      if (itemStack.isEnchantable() && function.predicates.isEmpty()) {
         if (itemStack.is(Items.BOOK)) {
            itemStack = Items.ENCHANTED_BOOK.getDefaultInstance();
         } else {
            itemStack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
         }
      }

      return itemStack;
   }

   public static ItemStack applySetAttributesItemStackModifier(IServerUtils ignoredUtils, SetAttributesFunction function, ItemStack itemStack) {
      if (function.predicates.isEmpty()) {
         if (function.replace) {
            itemStack.set(DataComponents.ATTRIBUTE_MODIFIERS, updateModifiers(function.modifiers, ItemAttributeModifiers.EMPTY));
         } else {
            itemStack.update(
               DataComponents.ATTRIBUTE_MODIFIERS,
               ItemAttributeModifiers.EMPTY,
               modifiers -> modifiers.modifiers().isEmpty()
                     ? updateModifiers(function.modifiers, itemStack.getItem().getDefaultAttributeModifiers())
                     : updateModifiers(function.modifiers, modifiers)
            );
         }
      }

      return itemStack;
   }

   public static ItemStack applySetNameItemStackModifier(IServerUtils ignoredUtils, SetNameFunction function, ItemStack itemStack) {
      if (function.predicates.isEmpty() && function.name.isPresent()) {
         itemStack.set(function.target.component(), (Component)function.name.get());
      }

      return itemStack;
   }

   @NotNull
   public static ItemStack applySetEnchantmentsItemStackModifier(IServerUtils ignoredUtils, SetEnchantmentsFunction function, ItemStack itemStack) {
      if (itemStack.isEnchantable() && function.predicates.isEmpty()) {
         if (itemStack.is(Items.BOOK)) {
            itemStack = Items.ENCHANTED_BOOK.getDefaultInstance();
         } else {
            itemStack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
         }
      }

      return itemStack;
   }

   public static ItemStack applyItemStackModifier(IServerUtils ignoredUtils, LootItemFunction function, ItemStack itemStack) {
      if (function instanceof LootItemConditionalFunction conditional && !conditional.predicates.isEmpty()) {
         return itemStack;
      }

      return (ItemStack)function.apply(itemStack, null);
   }

   public static void addObjectFields(IServerUtils utils, TooltipBuilder tooltip, Object object, Class<?> baseClass) {
      if (!object.getClass().isEnum()) {
         List<Field> fields = getAllFields(object.getClass(), baseClass);
         List<Field> names = fields.stream().filter(f -> !java.lang.reflect.Modifier.isStatic(f.getModifiers())).toList();
         names.forEach(f -> {
            if (!f.isSynthetic()) {
               try {
                  f.setAccessible(true);
                  Object obj = f.get(object);
                  String key = f.getName();
                  TooltipBuilder builder = utils.getValueTooltip(utils, obj);
                  if (builder.hasKey()) {
                     tooltip.add(TooltipBuilder.array(b -> b.add(builder).rawKey(key)));
                  } else {
                     tooltip.add(builder.rawKey(key));
                  }
               } catch (IllegalAccessException var7) {
                  throw new RuntimeException(var7);
               }
            }
         });
      }
   }

   public static TooltipBuilder getJsonTooltip(IServerUtils utils, JsonElement element) {
      return element.isJsonObject()
         ? TooltipBuilder.array(b -> element.getAsJsonObject().asMap().forEach((key, e) -> b.add(getElementTooltip(utils, e).rawKey(key))))
         : getElementTooltip(utils, element);
   }

   private static TooltipBuilder getElementTooltip(IServerUtils utils, JsonElement element) {
      if (element.isJsonObject()) {
         return TooltipBuilder.array(b -> element.getAsJsonObject().asMap().forEach((key, e) -> b.add(getElementTooltip(utils, e)).rawKey(key)));
      } else if (element.isJsonArray()) {
         return TooltipBuilder.array(b -> element.getAsJsonArray().forEach(e -> b.add(getElementTooltip(utils, e))));
      } else {
         if (element.isJsonPrimitive()) {
            JsonPrimitive jsonPrimitive = element.getAsJsonPrimitive();
            if (jsonPrimitive.isBoolean()) {
               return utils.getValueTooltip(utils, Boolean.valueOf(jsonPrimitive.getAsBoolean()));
            }

            if (jsonPrimitive.isString()) {
               return utils.getValueTooltip(utils, jsonPrimitive.getAsString());
            }

            if (jsonPrimitive.isNumber()) {
               return utils.getValueTooltip(utils, jsonPrimitive.getAsNumber());
            }
         }

         return TooltipBuilder.empty();
      }
   }

   private static RangeValue calculateCount(ApplyBonusCount function, RangeValue value, int level) {
      switch (function.formula) {
         case OreDrops ignored -> {
            if (level > 0) {
               return value.multiplyMax((float)(level + 1));
            }
         }
         case BinomialWithBonusCount binomialWithBonusCount -> {
            return value.addMax((float)(binomialWithBonusCount.extraRounds() + level));
         }
         case UniformBonusCount(int var9) -> {
            if (level > 0) {
               return value.addMax((float)(var9 * level));
            }
         }
         default -> {
            return value;
         }
      }

      return value;
   }

   @NotNull
   private static List<Field> getAllFields(Class<?> clazz, Class<?> baseClass) {
      List<Field> fields = new ArrayList<>();

      for (Class<?> currentClass = clazz;
         currentClass != null && currentClass != baseClass && currentClass != Object.class;
         currentClass = currentClass.getSuperclass()
      ) {
         Field[] declaredFields = currentClass.getDeclaredFields();
         Collections.addAll(fields, declaredFields);
      }

      return fields;
   }

   public static RangeValue calculateCount(LevelBasedValue levelBasedValue, RangeValue v, int level) {
      switch (levelBasedValue) {
         case Constant(float var34) -> {
            return v.multiply(var34);
         }
         case Clamped(LevelBasedValue var35, float var36, float var37) -> {
            RangeValue processedInnerx = calculateCount(var35, v, level);
            return processedInnerx.clamp(var36, var37);
         }
         case Fraction(LevelBasedValue var39, LevelBasedValue var40) -> {
            RangeValue initialx = new RangeValue(1.0F);
            RangeValue n = calculateCount(var39, initialx, level);
            RangeValue d = calculateCount(var40, initialx, level);
            RangeValue fractionResult = new RangeValue(n.min() / d.max(), n.max() / d.min());
            return v.multiply(fractionResult);
         }
         case Linear(float var43, float var44) -> {
            RangeValue linearModifierx = new RangeValue(var43).add(var44 * (float)(level - 1));
            return v.multiply(linearModifierx);
         }
         case LevelsSquared(float var47) -> {
            return v.multiply(var47 + (float)Mth.square(level));
         }
         case Lookup(List<Float> var22, LevelBasedValue var48) -> {
            return level <= var22.size() ? v.multiply((Float)var22.get(level - 1)) : calculateCount(var48, v, level);
         }
         default -> {
            return new RangeValue(false, true);
         }
      }
   }

   private static ItemAttributeModifiers updateModifiers(List<Modifier> modifiers, ItemAttributeModifiers itemAttributeModifiers) {
      for (Modifier modifier : modifiers) {
         ResourceLocation id = modifier.id();
         if (modifier.slots().size() == 1 && modifier.amount().getType() == NumberProviders.CONSTANT) {
            EquipmentSlotGroup equipmentSlot = (EquipmentSlotGroup)Util.getRandom(modifier.slots(), RandomSource.create());
            ConstantValue value = (ConstantValue)modifier.amount();
            itemAttributeModifiers = itemAttributeModifiers.withModifierAdded(
               modifier.attribute(), new AttributeModifier(id, (double)value.getFloat(null), modifier.operation()), equipmentSlot
            );
         }
      }

      return itemAttributeModifiers;
   }
}
