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
   private static final String MOD_PREFIX = "mod@";
   private static final Map<String, TreeKey.Mod> MODS = new java.util.concurrent.ConcurrentHashMap<>();
   private static final String STACK_PREFIX = "stack@";
   private static final Map<java.util.List<Object>, TreeKey.Sub> SUBS = new java.util.concurrent.ConcurrentHashMap<>();
   private static final Map<TeiSlot, Long> FLUID_AMOUNTS = new MapMaker().weakKeys().concurrencyLevel(4).makeMap();

   private TreeKey() {
   }

   public static void clear() {
      MODS.clear();
      SUBS.clear();
   }

   @Nullable
   public static Object of(ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return null;
      } else if (stack.is(ModIngredientStacks.CARRIER)) {
         String k = ModIngredientStacks.keyOf(stack);
         if (k == null) {
            return stack.getItem();
         }

         Fluid f = FluidIngredients.fluidOf(stack);
         return f != null ? f : MODS.computeIfAbsent(k, TreeKey.Mod::new);
      } else {
         Object subtype = RecipeIndex.subtypeKey.apply(stack);
         if (subtype == null || subtype instanceof String str && str.isEmpty()) {
            return stack.getItem();
         }

         return SUBS.computeIfAbsent(java.util.List.of(stack.getItem(), subtype), l -> new TreeKey.Sub(stack.getItem(), stack.copyWithCount(1)));
      }
   }

   public static ItemStack stack(Object key) {
      if (key instanceof Fluid f) {
         return FluidIngredients.stack(f);
      } else {
         if (key instanceof TreeKey.Mod m) {
            return ModIngredientStacks.byKey(m.key());
         }

         if (key instanceof TreeKey.Sub sub) {
            return sub.stack.copy();
         }

         return key instanceof Item i ? new ItemStack(i) : ItemStack.EMPTY;
      }
   }

   public static boolean isMod(Object key) {
      return key instanceof TreeKey.Mod;
   }

   public static boolean isFluid(Object key) {
      return key instanceof Fluid;
   }

   public static int id(Object key) {
      if (key instanceof Fluid f) {
         return -1 - BuiltInRegistries.FLUID.getId(f);
      } else {
         if (key instanceof TreeKey.Mod m) {
            return 0x40000000 | m.key().hashCode() & 0x3FFFFFFF;
         }

         if (key instanceof TreeKey.Sub sub) {
            return 0x20000000 | (31 * BuiltInRegistries.ITEM.getId(sub.item) + System.identityHashCode(sub)) & 0x1FFFFFFF;
         }

         return key instanceof Item i ? BuiltInRegistries.ITEM.getId(i) : 0;
      }
   }

   public static boolean isOre(Object key) {
      if (key instanceof TreeKey.Sub sub) {
         key = sub.item;
      }

      return key instanceof Item i && i.builtInRegistryHolder().is(ORES);
   }

   public static String amountText(Object key, long amount) {
      return key instanceof Fluid ? FluidAmounts.string(amount) : String.valueOf(amount);
   }

   public static String save(Object key) {
      if (key instanceof Fluid f) {
         return FLUID_PREFIX + BuiltInRegistries.FLUID.getKey(f);
      } else {
         if (key instanceof TreeKey.Mod m) {
            return MOD_PREFIX + m.key();
         }

         if (key instanceof TreeKey.Sub sub) {
            String json = encode(sub.stack);
            return json != null ? STACK_PREFIX + json : BuiltInRegistries.ITEM.getKey(sub.item).toString();
         }

         return key instanceof Item i ? BuiltInRegistries.ITEM.getKey(i).toString() : "";
      }
   }

   @Nullable
   public static Object parse(String s) {
      if (s.startsWith(STACK_PREFIX)) {
         ItemStack st = decode(s.substring(STACK_PREFIX.length()));
         return st.isEmpty() ? null : of(st);
      } else if (s.startsWith(MOD_PREFIX)) {
         String k = s.substring(MOD_PREFIX.length());
         return ModIngredientStacks.byKey(k).isEmpty() ? null : MODS.computeIfAbsent(k, TreeKey.Mod::new);
      } else if (s.startsWith(FLUID_PREFIX)) {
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
      } else if (key instanceof TreeKey.Mod) {
         long amount = d.ingredientAmount(s, shown);
         return amount > 0L ? amount : ModIngredientStacks.amount(shown);
      } else {
         return Math.max(1, shown.getCount());
      }
   }

   @Nullable
   private static net.minecraft.core.HolderLookup.Provider registries() {
      net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
      return level == null ? null : level.registryAccess();
   }

   @Nullable
   private static String encode(ItemStack stack) {
      try {
         net.minecraft.core.HolderLookup.Provider reg = registries();
         if (reg == null) {
            return null;
         }

         return ItemStack.CODEC.encodeStart(reg.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), stack).result().map(Object::toString).orElse(null);
      } catch (Throwable t) {
         return null;
      }
   }

   private static ItemStack decode(String json) {
      try {
         net.minecraft.core.HolderLookup.Provider reg = registries();
         if (reg == null) {
            return ItemStack.EMPTY;
         }

         return ItemStack.CODEC.parse(reg.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), com.google.gson.JsonParser.parseString(json)).result().orElse(ItemStack.EMPTY);
      } catch (Throwable t) {
         return ItemStack.EMPTY;
      }
   }

   public static record Mod(String key) {
   }

   public static final class Sub {
      final Item item;
      final ItemStack stack;

      Sub(Item item, ItemStack stack) {
         this.item = item;
         this.stack = stack;
      }

      public Item item() {
         return this.item;
      }
   }
}
