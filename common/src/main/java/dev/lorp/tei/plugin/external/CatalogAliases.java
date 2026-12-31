package dev.lorp.tei.plugin.external;

import dev.lorp.tei.client.TeiAliases;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IIngredientAliasRegistration;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

final class CatalogAliases {
   private CatalogAliases() {
   }

   static IIngredientAliasRegistration registration() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      CatalogProxy.Handler add = (p, a) -> {
         List<ItemStack> stacks = new ArrayList<>();
         List<String> texts = new ArrayList<>();

         Object type = a.length > 0 && a[0] instanceof IIngredientType<?> ? a[0] : null;

         for (Object o : a) {
            collect(type, o, stacks, texts);
         }

         if (!stacks.isEmpty() && !texts.isEmpty()) {
            List<ItemStack> copy = List.copyOf(stacks);
            TeiAliases.add("jei", () -> copy, texts);
         }

         return null;
      };
      h.put("addAlias", add);
      h.put("addAliases", add);
      return CatalogProxy.of(IIngredientAliasRegistration.class, h);
   }

   private static void collect(@Nullable Object type, @Nullable Object o, List<ItemStack> stacks, List<String> texts) {
      if (o instanceof String s) {
         texts.add(s);
      } else if (o instanceof ItemStack s) {
         if (!s.isEmpty()) {
            stacks.add(s.copyWithCount(1));
         }
      } else if (o instanceof Item i) {
         stacks.add(new ItemStack(i));
      } else if (o instanceof Fluid f) {
         if (f != Fluids.EMPTY) {
            stacks.add(dev.lorp.tei.client.FluidIngredients.stack(f));
         }
      } else if (o instanceof ITypedIngredient<?> t) {
         collect(t.getType(), t.getIngredient(), stacks, texts);
      } else if (o instanceof Collection) {
         for (Object x : (Collection)o) {
            collect(type, x, stacks, texts);
         }
      } else if (type != null && o != null && !(o instanceof IIngredientType<?>)) {
         stacks.addAll(CatalogRuntime.asStacks(type, List.of(o)));
      }
   }
}
