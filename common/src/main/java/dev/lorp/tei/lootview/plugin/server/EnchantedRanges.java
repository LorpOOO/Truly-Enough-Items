package dev.lorp.tei.lootview.plugin.server;

import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.compatibility.common.TriConsumer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;
import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.NotNull;

public class EnchantedRanges {
   private final Map<Holder<Enchantment>, Map<Integer, RangeValue>> map;

   public EnchantedRanges(float unenchantedValue) {
      this(new RangeValue(unenchantedValue));
   }

   public EnchantedRanges(float unenchantedMin, float unenchantedMax) {
      this(new RangeValue(unenchantedMin, unenchantedMax));
   }

   public EnchantedRanges(RangeValue unenchantedValue) {
      this.map = getBaseMap(unenchantedValue);
   }

   @NotNull
   public RangeValue getUnenchantedValue() {
      return this.map.get(null).get(0);
   }

   public void setUnenchantedValue(RangeValue unenchantedValue) {
      Map<Integer, RangeValue> defaultMap = this.map.computeIfAbsent(null, k -> new LinkedHashMap<>());
      defaultMap.put(0, unenchantedValue);
   }

   public void modifyUnenchantedValue(UnaryOperator<RangeValue> modifier) {
      this.setUnenchantedValue(modifier.apply(this.getUnenchantedValue()));
   }

   public void modifyAllEntries(UnaryOperator<RangeValue> modifier) {
      for (Entry<Holder<Enchantment>, Map<Integer, RangeValue>> entry : this.map.entrySet()) {
         Map<Integer, RangeValue> levelMap = entry.getValue();

         for (Entry<Integer, RangeValue> levelEntry : levelMap.entrySet()) {
            levelEntry.setValue(modifier.apply(levelEntry.getValue()));
         }
      }
   }

   public void computeLevels(Holder<Enchantment> enchantment, BiFunction<Integer, RangeValue, RangeValue> modifier) {
      Map<Integer, RangeValue> levelMap = this.map.computeIfAbsent(enchantment, k -> new LinkedHashMap<>());
      if (!levelMap.isEmpty()) {
         for (Entry<Integer, RangeValue> entry : levelMap.entrySet()) {
            int level = entry.getKey();
            entry.setValue(modifier.apply(level, entry.getValue()));
         }
      } else {
         RangeValue fallbackBase = this.getUnenchantedValue();
         int maxLevel = ((Enchantment)enchantment.value()).getMaxLevel();

         for (int level = 1; level <= maxLevel; level++) {
            levelMap.put(level, modifier.apply(level, fallbackBase));
         }
      }
   }

   public void computeAllLevels(Holder<Enchantment> enchantment, BiFunction<Integer, RangeValue, RangeValue> modifier) {
      Map<Integer, RangeValue> levelMap = this.map.computeIfAbsent(enchantment, k -> new LinkedHashMap<>());
      if (!levelMap.isEmpty()) {
         for (Entry<Integer, RangeValue> entry : levelMap.entrySet()) {
            int level = entry.getKey();
            entry.setValue(modifier.apply(level, entry.getValue()));
         }
      } else {
         RangeValue fallbackBase = this.getUnenchantedValue();
         int maxLevel = ((Enchantment)enchantment.value()).getMaxLevel();

         for (int level = 1; level <= maxLevel; level++) {
            levelMap.put(level, modifier.apply(level, fallbackBase));
         }
      }

      this.modifyUnenchantedValue(value -> modifier.apply(0, value));
   }

   public void forEachEnchantment(TriConsumer<Enchantment, Integer, RangeValue> action) {
      this.map.forEach((enchantment, levelMap) -> {
         if (enchantment != null) {
            levelMap.forEach((level, value) -> action.accept((Enchantment)enchantment.value(), level, value));
         }
      });
   }

   @NotNull
   private static Map<Holder<Enchantment>, Map<Integer, RangeValue>> getBaseMap(RangeValue value) {
      Map<Holder<Enchantment>, Map<Integer, RangeValue>> map = new LinkedHashMap<>();
      Map<Integer, RangeValue> defaultMap = new LinkedHashMap<>();
      defaultMap.put(0, value);
      map.put(null, defaultMap);
      return map;
   }
}
