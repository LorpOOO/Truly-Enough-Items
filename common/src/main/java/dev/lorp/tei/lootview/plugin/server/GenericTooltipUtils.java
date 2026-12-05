package dev.lorp.tei.lootview.plugin.server;

import dev.lorp.tei.lootview.core.language.CoreLang;
import dev.lorp.tei.lootview.core.language.IMultiKey;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Map.Entry;
import java.util.function.BiFunction;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate.Type;
import net.minecraft.advancements.critereon.MinMaxBounds.Doubles;
import net.minecraft.advancements.critereon.MinMaxBounds.Ints;
import net.minecraft.advancements.critereon.MobEffectsPredicate.MobEffectInstancePredicate;
import net.minecraft.advancements.critereon.PlayerPredicate.AdvancementPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.HolderLookup.RegistryLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.inventory.SlotRange;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.loot.IntRange;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.ListOperation.StandAlone;
import net.minecraft.world.level.storage.loot.functions.ToggleTooltips.ComponentToggle;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.jetbrains.annotations.NotNull;

public class GenericTooltipUtils {
   @NotNull
   public static TooltipBuilder getConditionsSectionTooltip(IServerUtils utils, List<LootItemCondition> conditions) {
      if (!conditions.isEmpty()) {
         TooltipNode body = utils.getValueTooltip(utils, conditions).build();
         TooltipBuilder section = TooltipBuilder.array(b -> {
            b.add(TooltipBuilder.keyOnly("tei.lootview.util.advanced_loot_info.delimiter.conditions"));
            b.add(body);
         });
         return body.isHiddenWithoutDetails() ? section.isAdvancedTooltip() : section;
      } else {
         return TooltipBuilder.empty();
      }
   }

   @NotNull
   public static TooltipBuilder getFunctionsSectionTooltip(IServerUtils utils, List<LootItemFunction> functions) {
      if (!functions.isEmpty()) {
         TooltipNode body = utils.getValueTooltip(utils, functions).build();
         TooltipBuilder section = TooltipBuilder.array(b -> {
            b.add(TooltipBuilder.keyOnly("tei.lootview.util.advanced_loot_info.delimiter.functions"));
            b.add(body);
         });
         return body.isHiddenWithoutDetails() ? section.isAdvancedTooltip() : section;
      } else {
         return TooltipBuilder.empty();
      }
   }

   @NotNull
   public static <K, V> TooltipBuilder getMapTooltip(IServerUtils utils, Map<K, V> values, BiFunction<IServerUtils, Entry<K, V>, TooltipBuilder> mapper) {
      return !values.isEmpty()
         ? TooltipBuilder.branch(b -> values.entrySet().forEach(e -> b.add(mapper.apply(utils, (Entry<K, V>)e))))
         : TooltipBuilder.empty();
   }

   @NotNull
   public static <T> TooltipBuilder getStandaloneTooltip(IServerUtils utils, Optional<StandAlone<T>> standalone) {
      return standalone.<TooltipBuilder>map(s -> TooltipBuilder.array(b -> {
            b.add(utils.getValueTooltip(utils, s.value()).build(Lang.Branch.VALUES));
            b.add(utils.getValueTooltip(utils, s.operation()).build(Lang.Value.LIST_OPERATION));
         })).orElseGet(TooltipBuilder::empty);
   }

   @NotNull
   public static <T> TooltipBuilder getFilterableTooltip(IServerUtils utils, IMultiKey value, Collection<Filterable<T>> data) {
      return TooltipBuilder.array(b -> {
         for (Filterable<T> d : data) {
            b.add(TooltipBuilder.array(c -> {
               c.add(utils.getValueTooltip(utils, d.raw()).build(Lang.Value.RAW));
               c.add(utils.getValueTooltip(utils, d.filtered()).build(Lang.Value.FILTERED));
            }).key(value));
         }
      });
   }

   @NotNull
   public static TooltipBuilder getRecipeEntryTooltip(IServerUtils ignoredUtils, Entry<ResourceLocation, Boolean> entry) {
      return TooltipBuilder.keyValue(entry.getKey().toString(), entry.getValue());
   }

   @NotNull
   public static TooltipBuilder getCriterionEntryTooltip(IServerUtils ignoredUtils, Entry<String, Boolean> entry) {
      return TooltipBuilder.keyValue(entry.getKey(), entry.getValue());
   }

   @NotNull
   public static TooltipBuilder getStringEntryTooltip(IServerUtils ignoredUtils, Entry<String, String> entry) {
      return TooltipBuilder.keyValue(entry.getKey(), entry.getValue());
   }

   @NotNull
   public static TooltipBuilder getIntRangeEntryTooltip(IServerUtils utils, Entry<String, IntRange> entry) {
      return utils.getValueTooltip(utils, entry.getKey()).add(utils.getValueTooltip(utils, entry.getValue()).build(Lang.Value.LIMIT));
   }

   @NotNull
   public static TooltipBuilder getMobEffectPredicateEntryTooltip(IServerUtils utils, Entry<Holder<MobEffect>, MobEffectInstancePredicate> entry) {
      return utils.getValueTooltip(utils, entry.getKey())
         .add(utils.getValueTooltip(utils, entry.getValue().amplifier()).build(Lang.Value.AMPLIFIER))
         .add(utils.getValueTooltip(utils, entry.getValue().duration()).build(Lang.Value.DURATION))
         .add(utils.getValueTooltip(utils, entry.getValue().ambient()).build(Lang.Value.IS_AMBIENT))
         .add(utils.getValueTooltip(utils, entry.getValue().visible()).build(Lang.Value.IS_VISIBLE));
   }

   @NotNull
   public static TooltipBuilder getEnchantmentLevelsEntryTooltip(IServerUtils utils, Entry<Holder<Enchantment>, NumberProvider> entry) {
      return utils.getValueTooltip(utils, entry.getKey()).add(utils.getValueTooltip(utils, entry.getValue()).build(Lang.Value.LEVELS));
   }

   @NotNull
   public static TooltipBuilder getAdvancementEntryTooltip(IServerUtils utils, Entry<ResourceLocation, AdvancementPredicate> entry) {
      return utils.getValueTooltip(utils, entry.getKey()).add(utils.getValueTooltip(utils, entry.getValue()));
   }

   @NotNull
   public static TooltipBuilder getMapDecorationEntryTooltip(IServerUtils utils, Entry<String, net.minecraft.world.item.component.MapDecorations.Entry> entry) {
      return utils.getValueTooltip(utils, entry.getKey()).add(utils.getValueTooltip(utils, entry.getValue())).key(Lang.Value.DECORATION);
   }

   @NotNull
   public static TooltipBuilder getBlockPropertyEntryTooltip(IServerUtils utils, Entry<Holder<Block>, Property<?>> entry) {
      return utils.getValueTooltip(utils, entry.getKey()).add(utils.getValueTooltip(utils, entry.getValue()).build(Lang.Value.PROPERTY)).key(Lang.Value.BLOCK);
   }

   @NotNull
   public static TooltipBuilder getPropertiesEntryTooltip(IServerUtils utils, Entry<String, Collection<com.mojang.authlib.properties.Property>> entry) {
      return utils.getValueTooltip(utils, entry.getKey()).add(utils.getValueTooltip(utils, entry.getValue()).build(Lang.Branch.PROPERTIES));
   }

   @NotNull
   public static TooltipBuilder getEnchantmentLevelEntryTooltip(IServerUtils utils, Entry<Holder<Enchantment>, Integer> entry) {
      return utils.getValueTooltip(utils, entry.getKey()).add(utils.getValueTooltip(utils, entry.getValue()).build(Lang.Value.LEVEL));
   }

   @NotNull
   public static TooltipBuilder getToggleEntryTooltip(IServerUtils utils, Entry<ComponentToggle<?>, Boolean> entry) {
      return utils.getValueTooltip(utils, entry.getKey().type()).add(utils.getValueTooltip(utils, entry.getValue()).build(Lang.Value.VALUE));
   }

   @NotNull
   public static TooltipBuilder getDataComponentPatchEntryTooltip(IServerUtils utils, Entry<DataComponentType<?>, Optional<?>> entry) {
      TooltipBuilder builder = utils.getValueTooltip(utils, entry.getKey());
      entry.getValue().ifPresent(v -> builder.add(utils.getDataComponentTypeTooltip(utils, entry.getKey(), v)));
      if (entry.getValue().isEmpty()) {
         builder.add(TooltipBuilder.keyOnly(CoreLang.Utils.REMOVED));
      }

      return builder;
   }

   @NotNull
   public static TooltipBuilder getItemSubPredicateEntryTooltip(IServerUtils utils, Entry<Type<?>, ItemSubPredicate> entry) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, entry.getValue())));
   }

   @NotNull
   public static TooltipBuilder getSlotRangePredicateEntryTooltip(IServerUtils utils, Entry<SlotRange, ItemPredicate> entry) {
      return TooltipBuilder.keyValue(entry.getKey().toString(), entry.getKey().slots().toString())
         .add(utils.getValueTooltip(utils, entry.getValue()).build(Lang.Branch.PREDICATE));
   }

   @NotNull
   public static <V, T extends Registry<V>> TooltipBuilder getRegistryTooltip(IServerUtils utils, ResourceKey<T> registry, V value) {
      Provider provider = utils.lookupProvider();
      Optional<RegistryLookup<V>> lookup = provider.lookup(registry);
      if (lookup.isPresent()) {
         Optional<Reference<V>> first = lookup.get().listElements().filter(l -> l.value() == value).findFirst();
         if (first.isPresent()) {
            return utils.getValueTooltip(utils, Objects.requireNonNull(first.get().key()));
         }
      }

      return TooltipBuilder.empty();
   }

   @NotNull
   public static String toString(Doubles doubles) {
      Optional<Double> min = doubles.min();
      Optional<Double> max = doubles.max();
      if (min.isPresent()) {
         if (max.isPresent()) {
            return !Objects.equals(min.get(), max.get()) ? String.format("%.1f-%.1f", min.get(), max.get()) : String.format("=%.1f", min.get());
         } else {
            return String.format("≥%.1f", min.get());
         }
      } else {
         return max.<String>map(aDouble -> String.format("≤%.1f", aDouble)).orElse("???");
      }
   }

   @NotNull
   public static String toString(Ints ints) {
      Optional<Integer> min = ints.min();
      Optional<Integer> max = ints.max();
      if (min.isPresent()) {
         if (max.isPresent()) {
            return !Objects.equals(min.get(), max.get()) ? String.format("%d-%d", min.get(), max.get()) : String.format("=%d", min.get());
         } else {
            return String.format("≥%d", min.get());
         }
      } else {
         return max.<String>map(integer -> String.format("≤%d", integer)).orElse("???");
      }
   }

   @NotNull
   public static String getStatTranslationKey(ResourceLocation location) {
      return "stat." + location.toString().replace(':', '.');
   }
}
