package dev.emi.emi.registry;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

public class EmiRecipeSorter {
   public static IntList getInput(EmiRecipe recipe) {
      try {
         return indices(recipe.getInputs());
      } catch (Throwable var2) {
         return new IntArrayList();
      }
   }

   public static IntList getOutput(EmiRecipe recipe) {
      try {
         return indices(recipe.getOutputs());
      } catch (Throwable var2) {
         return new IntArrayList();
      }
   }

   private static IntList indices(List<? extends EmiIngredient> list) {
      IntList out = new IntArrayList();

      for (EmiIngredient ing : list) {
         Iterator var4 = ing.getEmiStacks().iterator();
         if (var4.hasNext()) {
            EmiStack s = (EmiStack)var4.next();
            Object key = s.getKey();
            if (key instanceof Item item) {
               out.add(BuiltInRegistries.ITEM.getId(item));
            } else if (key instanceof Fluid fluid) {
               out.add(1000000 + BuiltInRegistries.FLUID.getId(fluid));
            }
         }
      }

      return out;
   }
}
