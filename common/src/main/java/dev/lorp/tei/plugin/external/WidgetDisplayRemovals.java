package dev.lorp.tei.plugin.external;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.FluidIngredients;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

final class WidgetDisplayRemovals {
   private WidgetDisplayRemovals() {
   }

   static Predicate<TeiDisplay> of(List<Predicate<EmiRecipe>> removals, Map<ResourceLocation, EmiRecipeCategory> categoryByTeiId) {
      List<Predicate<EmiRecipe>> list = List.copyOf(removals);
      Map<ResourceLocation, EmiRecipeCategory> made = new ConcurrentHashMap<>();
      java.util.concurrent.atomic.AtomicBoolean failed = new java.util.concurrent.atomic.AtomicBoolean();
      return d -> {
         if (d instanceof WidgetDisplay) {
            return false;
         } else {
            TeiCategory tc = d.category();
            if (tc == null) {
               return false;
            } else {
               EmiRecipeCategory cat = categoryByTeiId.get(tc.id());
               if (cat == null) {
                  cat = made.computeIfAbsent(tc.id(), id -> new EmiRecipeCategory(id, EmiStack.of(tc.icon())));
               }

               WidgetDisplayRemovals.View view = new WidgetDisplayRemovals.View(d, cat);

               for (Predicate<EmiRecipe> p : list) {
                  try {
                     if (p.test(view)) {
                        return true;
                     }
                  } catch (Throwable var10) {
                     if (!failed.getAndSet(true)) {
                        dev.lorp.tei.TrulyEnoughItems.LOGGER
                           .warn("[TEI] EMI recipe removal predicate {} threw on {}; ignored (logged once)", p.getClass().getName(), d.id(), var10);
                     }
                  }
               }

               return false;
            }
         }
      };
   }

   private static EmiStack stackOf(ItemStack s) {
      Fluid f = FluidIngredients.fluidOf(s);
      return f != null ? EmiStack.of(f) : EmiStack.of(s);
   }

   private static EmiIngredient ingredientOf(TeiSlot slot) {
      List<EmiStack> stacks = new ArrayList<>(slot.stacks().size());

      for (ItemStack s : slot.stacks()) {
         if (!s.isEmpty()) {
            stacks.add(stackOf(s));
         }
      }

      return stacks.size() == 1 ? stacks.getFirst() : EmiIngredient.of(stacks);
   }

   private static final class View implements EmiRecipe {
      private final TeiDisplay display;
      private final EmiRecipeCategory category;
      @Nullable
      private List<EmiIngredient> inputs;
      @Nullable
      private List<EmiIngredient> catalysts;
      @Nullable
      private List<EmiStack> outputs;

      View(TeiDisplay display, EmiRecipeCategory category) {
         this.display = display;
         this.category = category;
      }

      private void split() {
         if (this.inputs == null) {
            List<EmiIngredient> in = new ArrayList<>();
            List<EmiIngredient> cat = new ArrayList<>();
            List<EmiStack> out = new ArrayList<>();

            for (TeiSlot s : this.display.slots()) {
               if (!s.stacks().isEmpty()) {
                  switch (s.role()) {
                     case INPUT:
                        in.add(WidgetDisplayRemovals.ingredientOf(s));
                        break;
                     case CATALYST:
                        cat.add(WidgetDisplayRemovals.ingredientOf(s));
                        break;
                     case OUTPUT:
                        for (ItemStack st : s.stacks()) {
                           if (!st.isEmpty()) {
                              out.add(WidgetDisplayRemovals.stackOf(st));
                           }
                        }
                  }
               }
            }

            this.outputs = out;
            this.catalysts = cat;
            this.inputs = in;
         }
      }

      @Override
      public EmiRecipeCategory getCategory() {
         return this.category;
      }

      @Nullable
      @Override
      public ResourceLocation getId() {
         return this.display.id();
      }

      @Override
      public List<EmiIngredient> getInputs() {
         this.split();
         return this.inputs;
      }

      @Override
      public List<EmiIngredient> getCatalysts() {
         this.split();
         return this.catalysts;
      }

      @Override
      public List<EmiStack> getOutputs() {
         this.split();
         return this.outputs;
      }

      @Override
      public int getDisplayWidth() {
         return this.display.width();
      }

      @Override
      public int getDisplayHeight() {
         return this.display.height();
      }

      @Override
      public void addWidgets(WidgetHolder widgets) {
      }
   }
}
