package dev.lorp.tei.core;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.FluidAmounts;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.fluid.TeiFluidStack;
import com.google.common.collect.MapMaker;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

public final class TreeKey {
   private static final TagKey<Item> ORES = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "ores"));
   private static final String FLUID_PREFIX = "fluid@";
   private static final Map<TeiSlot, Long> FLUID_AMOUNTS = new MapMaker().weakKeys().concurrencyLevel(4).makeMap();

   private TreeKey() {
   }

   @Nullable
   public static Object of(ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return null;
      } else if (stack.is(ModIngredientStacks.CARRIER) && ModIngredientStacks.isCarrier(stack)) {
         return FluidIngredients.fluidOf(stack);
      } else {
         return stack.getItem();
      }
   }

   public static ItemStack stack(Object key) {
      if (key instanceof Fluid f) {
         return FluidIngredients.stack(f);
      } else {
         return key instanceof Item i ? new ItemStack(i) : ItemStack.EMPTY;
      }
   }

   public static boolean isFluid(Object key) {
      return key instanceof Fluid;
   }

   public static int id(Object key) {
      if (key instanceof Fluid f) {
         return -1 - BuiltInRegistries.FLUID.getId(f);
      } else {
         return key instanceof Item i ? BuiltInRegistries.ITEM.getId(i) : 0;
      }
   }

   public static boolean isOre(Object key) {
      return key instanceof Item i && i.builtInRegistryHolder().is(ORES);
   }

   public static String amountText(Object key, long amount) {
      return key instanceof Fluid ? FluidAmounts.string(amount) : String.valueOf(amount);
   }

   public static String save(Object key) {
      if (key instanceof Fluid f) {
         return FLUID_PREFIX + BuiltInRegistries.FLUID.getKey(f);
      } else {
         return key instanceof Item i ? BuiltInRegistries.ITEM.getKey(i).toString() : "";
      }
   }

   @Nullable
   public static Object parse(String s) {
      if (s.startsWith(FLUID_PREFIX)) {
         ResourceLocation id = ResourceLocation.tryParse(s.substring(FLUID_PREFIX.length()));
         return id != null && BuiltInRegistries.FLUID.containsKey(id) ? BuiltInRegistries.FLUID.get(id) : null;
      } else {
         ResourceLocation id = ResourceLocation.tryParse(s);
         return id != null && BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.get(id) : null;
      }
   }

   public static long amount(TeiDisplay d, TeiSlot s, ItemStack shown, Object key) {
      if (s.amount() > 0) {
         return s.amount();
      } else if (key instanceof Fluid) {
         Long cached = FLUID_AMOUNTS.get(s);
         if (cached != null) {
            return cached;
         }

         long mb = 1000L;

         try {
            List<TeiFluidStack> fluids = d.fluidsAt(s.x() + 1, s.y() + 1);
            if (fluids != null) {
               for (TeiFluidStack f : fluids) {
                  if (f.getFluid() == key && f.getAmountLong() > 0L) {
                     mb = f.getAmountLong();
                     break;
                  }
               }

               if (mb == 1000L && !fluids.isEmpty() && fluids.getFirst().getAmountLong() > 0L) {
                  mb = fluids.getFirst().getAmountLong();
               }
            }
         } catch (Throwable ignored) {
         }

         FLUID_AMOUNTS.put(s, mb);
         return mb;
      } else {
         return Math.max(1, shown.getCount());
      }
   }
}
