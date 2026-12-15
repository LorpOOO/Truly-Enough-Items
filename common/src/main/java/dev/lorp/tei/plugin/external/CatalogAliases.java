package dev.lorp.tei.plugin.external;

import dev.lorp.tei.client.TeiAliases;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IIngredientAliasRegistration;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class CatalogAliases {
   private CatalogAliases() {
   }

   static IIngredientAliasRegistration registration() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      CatalogProxy.Handler add = (p, a) -> {
         List<ItemStack> stacks = new ArrayList<>();
         List<String> texts = new ArrayList<>();

         for (Object o : a) {
            collect(o, stacks, texts);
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

   private static void collect(Object o, List<ItemStack> stacks, List<String> texts) {
      if (o instanceof String s) {
         texts.add(s);
      } else if (o instanceof ItemStack s) {
         if (!s.isEmpty()) {
            stacks.add(s.copyWithCount(1));
         }
      } else if (o instanceof Item i) {
         stacks.add(new ItemStack(i));
      } else if (o instanceof ITypedIngredient<?> t) {
         collect(t.getIngredient(), stacks, texts);
      } else if (o instanceof Collection) {
         for (Object x : (Collection)o) {
            collect(x, stacks, texts);
         }
      }
   }
}
