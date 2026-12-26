package dev.lorp.tei.plugin.external;

import dev.lorp.tei.client.HiddenStacks;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import mezz.jei.api.helpers.IStackHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.runtime.IIngredientVisibility;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "NonExtendableApiUsage", "NullableProblems", "removal"
})
final class CatalogStacks {
   private static final List<DataComponentType<?>> SUBTYPE_COMPONENTS = List.of(DataComponents.POTION_CONTENTS, DataComponents.STORED_ENCHANTMENTS);
   static final IStackHelper STACK_HELPER = new IStackHelper() {
      @Override
      public Object getUidForStack(ItemStack stack, UidContext context) {
         return CatalogStacks.uid(stack);
      }

      @Override
      public Object getUidForStack(ITypedIngredient<ItemStack> stack, UidContext context) {
         return CatalogStacks.uid(stack.getIngredient());
      }

      @Override
      public boolean isEquivalent(@Nullable ItemStack lhs, @Nullable ItemStack rhs, UidContext context) {
         if (lhs == rhs) {
            return true;
         } else if (lhs != null && rhs != null) {
            if (!lhs.isEmpty() && !rhs.isEmpty()) {
               if (lhs.getItem() != rhs.getItem()) {
                  return false;
               } else {
                  for (DataComponentType<?> t : CatalogStacks.SUBTYPE_COMPONENTS) {
                     if (!Objects.equals(lhs.get(t), rhs.get(t))) {
                        return false;
                     }
                  }

                  return true;
               }
            } else {
               return lhs.isEmpty() && rhs.isEmpty();
            }
         } else {
            return false;
         }
      }

      @Override
      public String getUniqueIdentifierForStack(ItemStack stack, UidContext context) {
         return CatalogStacks.uid(stack);
      }
   };

   private CatalogStacks() {
   }

   private static String subtype(ItemStack stack) {
      StringBuilder sb = new StringBuilder();

      for (DataComponentType<?> t : SUBTYPE_COMPONENTS) {
         Object v = stack.get(t);
         if (v != null) {
            sb.append(';').append(v);
         }
      }

      return sb.toString();
   }

   static String uid(ItemStack stack) {
      return BuiltInRegistries.ITEM.getKey(stack.getItem()) + subtype(stack);
   }

   static IIngredientVisibility visibility() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("hideIngredients", (p, a) -> {
         CatalogRuntime.setRemoved(CatalogRuntime.asStacks(a[0], (Collection<?>)a[1]), true);
         return null;
      });
      h.put("unhideIngredients", (p, a) -> {
         CatalogRuntime.setRemoved(CatalogRuntime.asStacks(a[0], (Collection<?>)a[1]), false);
         return null;
      });
      h.put("isIngredientVisible", (p, a) -> {
         Object type;
         Object value;
         if (a[0] instanceof ITypedIngredient<?> t) {
            type = t.getType();
            value = t.getIngredient();
         } else {
            type = a[0];
            value = a[1];
         }

         if (value == null) {
            return false;
         } else {
            for (ItemStack s : CatalogRuntime.asStacks(type, List.of(value))) {
               if (HiddenStacks.isDisabled(s)) {
                  return false;
               }
            }

            return true;
         }
      });
      h.put("registerListener", (p, a) -> null);
      return CatalogProxy.of(IIngredientVisibility.class, h);
   }
}
