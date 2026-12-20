package dev.lorp.tei.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

public final class ModIngredientStacks {
   public static final Item CARRIER = Items.STRUCTURE_VOID;
   private static final String KEY = "tei_ingredient";
   private static final Map<String, ModIngredientStacks.Entry> BY_KEY = new ConcurrentHashMap<>();
   private static final Map<String, ItemStack> CARRIERS = new ConcurrentHashMap<>();
   private static final Set<String> LIST_KEYS = ConcurrentHashMap.newKeySet();
   private static final Map<ItemStack, Object> ISSUED = new com.google.common.collect.MapMaker().weakKeys().concurrencyLevel(4).makeMap();
   private static final Map<Class<?>, java.util.Optional<java.lang.reflect.Method>> AMOUNT_GETTERS = new ConcurrentHashMap<>();

   private ModIngredientStacks() {
   }

   public static void clear() {
      BY_KEY.clear();
      CARRIERS.clear();
      LIST_KEYS.clear();
      ISSUED.clear();
   }

   public static ItemStack carrier(String typeId, Object type, Object ingredient, ModIngredientStacks.Handler handler) {
      return carrier(typeId, type, ingredient, handler, false);
   }

   public static ItemStack carrier(String typeId, Object type, Object ingredient, ModIngredientStacks.Handler handler, boolean listEntry) {
      String key = typeId + "|" + handler.uid(ingredient);
      if (listEntry) {
         LIST_KEYS.add(key);
         BY_KEY.put(key, new ModIngredientStacks.Entry(typeId, type, ingredient, handler));
      } else if (!LIST_KEYS.contains(key)) {
         BY_KEY.put(key, new ModIngredientStacks.Entry(typeId, type, ingredient, handler));
      }

      ItemStack out = CARRIERS.computeIfAbsent(key, k -> {
         CompoundTag tag = new CompoundTag();
         tag.putString("tei_ingredient", k);
         ItemStack s = new ItemStack(CARRIER);
         s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
         return s;
      }).copy();
      ISSUED.put(out, ingredient);
      return out;
   }

   public static ItemStack byKey(String key) {
      ItemStack s = CARRIERS.get(key);
      return s == null ? ItemStack.EMPTY : s.copy();
   }

   public static long amount(ItemStack stack) {
      Object ing = ISSUED.get(stack);
      if (ing == null) {
         ModIngredientStacks.Entry e = entry(stack);
         ing = e == null ? null : e.ingredient();
      }

      if (ing == null) {
         return 1L;
      }

      java.util.Optional<java.lang.reflect.Method> m = AMOUNT_GETTERS.computeIfAbsent(ing.getClass(), ModIngredientStacks::amountGetter);
      if (m.isPresent()) {
         try {
            long v = ((Number)m.get().invoke(ing)).longValue();
            return v > 0L ? v : 1L;
         } catch (Throwable ignored) {
         }
      }

      return 1L;
   }

   private static java.util.Optional<java.lang.reflect.Method> amountGetter(Class<?> c) {
      for (String name : new String[]{"amount", "getAmount", "count", "getCount"}) {
         try {
            java.lang.reflect.Method m = c.getMethod(name);
            Class<?> r = m.getReturnType();
            if (r == int.class || r == long.class || r == short.class || Number.class.isAssignableFrom(r)) {
               m.setAccessible(true);
               return java.util.Optional.of(m);
            }
         } catch (Throwable ignored) {
         }
      }

      return java.util.Optional.empty();
   }

   @Nullable
   public static String keyOf(ItemStack stack) {
      if (stack != null && stack.is(CARRIER)) {
         CustomData cd = (CustomData)stack.get(DataComponents.CUSTOM_DATA);
         if (cd != null && cd.contains("tei_ingredient")) {
            String k = cd.getUnsafe().getString("tei_ingredient");
            return k;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static boolean isCarrier(ItemStack stack) {
      return keyOf(stack) != null;
   }

   @Nullable
   public static ModIngredientStacks.Entry entry(ItemStack stack) {
      String k = keyOf(stack);
      return k == null ? null : BY_KEY.get(k);
   }

   public static boolean render(GuiGraphics g, ItemStack stack, int x, int y) {
      if (!stack.isEmpty() && stack.is(CARRIER)) {
         ModIngredientStacks.Entry e = entry(stack);
         if (e == null) {
            return false;
         } else {
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate((float)x, (float)y, 150.0F);

            try {
               e.handler().render(g, e.ingredient());
            } catch (Throwable var10) {
            } finally {
               pose.popPose();
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public static Component hoverName(ItemStack stack) {
      ModIngredientStacks.Entry e = stack.is(CARRIER) ? entry(stack) : null;
      if (e != null) {
         try {
            return Component.literal(e.handler().name(e.ingredient()));
         } catch (Throwable var3) {
         }
      }

      return stack.getHoverName();
   }

   public static String id(ItemStack stack) {
      ModIngredientStacks.Entry e = stack.is(CARRIER) ? entry(stack) : null;
      if (e != null) {
         try {
            return e.handler().uid(e.ingredient()).toLowerCase(Locale.ROOT);
         } catch (Throwable var3) {
         }
      }

      return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
   }

   public static String namespace(ItemStack stack) {
      ModIngredientStacks.Entry e = stack.is(CARRIER) ? entry(stack) : null;
      if (e != null) {
         try {
            return e.handler().namespace(e.ingredient());
         } catch (Throwable var3) {
         }
      }

      return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
   }

   @Nullable
   public static List<Component> tooltip(ItemStack stack) {
      ModIngredientStacks.Entry e = stack.is(CARRIER) ? entry(stack) : null;
      if (e == null) {
         return null;
      } else {
         try {
            List<Component> lines = new ArrayList<>(e.handler().tooltip(e.ingredient()));
            if (lines.isEmpty()) {
               lines.add(Component.literal(e.handler().name(e.ingredient())));
            }

            return lines;
         } catch (Throwable var3) {
            return new ArrayList<>(List.of(hoverName(stack)));
         }
      }
   }

   public static record Entry(String typeId, Object type, Object ingredient, ModIngredientStacks.Handler handler) {
   }

   public interface Handler {
      void render(GuiGraphics var1, Object var2);

      List<Component> tooltip(Object var1);

      String name(Object var1);

      String namespace(Object var1);

      String uid(Object var1);
   }
}
