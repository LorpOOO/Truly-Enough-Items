package dev.emi.emi.registry;

import com.google.common.collect.Maps;
import dev.emi.emi.EmiPort;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiRegistryAdapter;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.ListEmiIngredient;
import dev.emi.emi.api.stack.TagEmiIngredient;
import dev.emi.emi.runtime.EmiTagKey;
import dev.emi.emi.util.InheritanceMap;
import dev.lorp.tei.client.TeiTags;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

public class EmiTags {
   public static final InheritanceMap<EmiRegistryAdapter<?>> ADAPTERS_BY_CLASS = new InheritanceMap<>(Maps.newConcurrentMap());
   public static final Map<Registry<?>, EmiRegistryAdapter<?>> ADAPTERS_BY_REGISTRY = Maps.newConcurrentMap();
   public static final ResourceLocation HIDDEN_FROM_RECIPE_VIEWERS = EmiPort.id("c", "hidden_from_recipe_viewers");
   public static final Map<TagKey<?>, ResourceLocation> MODELED_TAGS = Maps.newConcurrentMap();

   public static void addAdapter(EmiRegistryAdapter<?> adapter) {
      ADAPTERS_BY_CLASS.map().put(adapter.getBaseClass(), adapter);
      ADAPTERS_BY_REGISTRY.put(adapter.getRegistry(), adapter);
   }

   public static <T> List<EmiStack> getValues(EmiTagKey<T> key) {
      try {
         if (key.isOf(EmiPort.getItemRegistry())) {
            List<Item> list = TeiTags.values((TagKey)key.raw());
            if (!list.isEmpty()) {
               return list.stream().map(EmiStack::of).toList();
            }
         } else if (key.isOf(EmiPort.getFluidRegistry())) {
            List<Fluid> list = TeiTags.fluidValues((TagKey)key.raw());
            if (!list.isEmpty()) {
               return list.stream().map(EmiStack::of).toList();
            }
         }
      } catch (Throwable var2) {
      }

      return getRawValues(key);
   }

   public static <T> List<EmiStack> getRawValues(EmiTagKey<T> key) {
      if (key.isOf(EmiPort.getBlockRegistry())) {
         return key.stream().map(ex -> EmiStack.of((Block)ex)).toList();
      } else {
         EmiRegistryAdapter adapter = null;

         for (Entry<Registry<?>, EmiRegistryAdapter<?>> e : ADAPTERS_BY_REGISTRY.entrySet()) {
            if (key.isOf(e.getKey())) {
               adapter = e.getValue();
               break;
            }
         }

         if (adapter != null) {
            EmiRegistryAdapter a = adapter;
            return key.stream().map(t -> a.of((T)t, EmiPort.emptyExtraData(), 1L)).toList();
         } else {
            return List.of();
         }
      }
   }

   public static <T> EmiIngredient getIngredient(Class<T> clazz, List<EmiStack> stacks, long amount) {
      Map<T, EmiStack> map = Maps.newLinkedHashMap();
      boolean fluid = clazz != null && Fluid.class.isAssignableFrom(clazz);

      for (EmiStack stack : stacks) {
         if (!stack.isEmpty()) {
            if (fluid) {
               Object list = stack.getKey();
               if (list instanceof Fluid) {
                  Fluid f = (Fluid)list;
                  if (TeiTags.isFlowingVariant(f) && stacks.size() > 1) {
                     continue;
                  }
               }
            }

            EmiStack existing = map.getOrDefault(stack.getKey(), null);
            if (existing != null && !stack.equals(existing)) {
               return new ListEmiIngredient(stacks, amount);
            }

            map.put((T)stack.getKey(), stack);
         }
      }

      if (map.size() == 0) {
         return EmiStack.EMPTY;
      } else if (map.size() == 1) {
         return map.values().iterator().next().copy().setAmount(amount);
      } else {
         if (fluid || clazz != null && Item.class.isAssignableFrom(clazz)) {
            try {
               Set<T> keys = new HashSet<>(map.keySet());
               TagKey exact = fluid ? TeiTags.exactFluids((Set)keys) : TeiTags.exactItems((Set)keys);
               if (exact != null) {
                  return new TagEmiIngredient(exact, amount);
               }

               List<TagKey> cover = fluid ? TeiTags.coverFluids((Set)keys) : TeiTags.coverItems((Set)keys);
               if (!cover.isEmpty()) {
                  List<EmiIngredient> list = new ArrayList<>();
                  Set<Object> inTags = new HashSet<>();

                  for (TagKey k : cover) {
                     inTags.addAll(fluid ? TeiTags.fluidValues(k) : TeiTags.values(k));
                  }

                  for (EmiStack s : map.values()) {
                     if (!inTags.contains(s.getKey())) {
                        list.add(s.copy().setAmount(1L));
                     }
                  }

                  for (TagKey k : cover) {
                     list.add(new TagEmiIngredient(k, 1L));
                  }

                  return new ListEmiIngredient(list, amount);
               }
            } catch (Throwable var13) {
            }
         }

         return new ListEmiIngredient(stacks.stream().filter(sx -> !sx.isEmpty()).toList(), amount);
      }
   }

   static {
      addAdapter(EmiRegistryAdapter.simple(Item.class, EmiPort.getItemRegistry(), EmiStack::of));
      addAdapter(EmiRegistryAdapter.simple(Fluid.class, EmiPort.getFluidRegistry(), EmiStack::of));
   }
}
