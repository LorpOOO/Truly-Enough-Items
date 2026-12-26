package dev.lorp.tei.plugin.external;

import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.fluid.TeiFluidStack;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Map.Entry;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "ConstantValue", "IfStatementWithIdenticalBranches", "NonExtendableApiUsage", "NullableProblems",
   "OptionalAssignedToNull", "OptionalUsedAsFieldOrParameterType", "removal", "SimplifyOptionalCallChains",
   "unchecked"
})
public final class CatalogScreens {
   static final IClickableIngredientFactory FACTORY = new IClickableIngredientFactory() {
      @Override
      public <T> IClickableIngredientFactory.IBuilder<T> createBuilder(ITypedIngredient<T> value) {
         return this.builder(value);
      }

      @Override
      public <T> IClickableIngredientFactory.IBuilder<T> createBuilder(IIngredientType<T> ingredientType, T ingredient) {
         return this.builder(CatalogTransfer.typed(ingredientType, ingredient));
      }

      private <T> IClickableIngredientFactory.IBuilder<T> builder(final ITypedIngredient<T> typed) {
         return new IClickableIngredientFactory.IBuilder<>() {
            @Override
            public Optional<IClickableIngredient<T>> buildWithArea(int x, int y, int width, int height) {
               return this.buildWithArea(new Rect2i(x, y, width, height));
            }

            @Override
            public Optional<IClickableIngredient<T>> buildWithArea(Rect2i area) {
               return Optional.of(CatalogScreens.clickable(typed, area));
            }
         };
      }
   };

   private CatalogScreens() {
   }

   private static List<IGuiClickableArea> areasAt(AbstractContainerScreen<?> screen, double mx, double my) {
      List<IGuiClickableArea> out = new ArrayList<>();
      double gx = mx - (double)screen.leftPos;
      double gy = my - (double)screen.topPos;

      for (Entry<Class<?>, IGuiContainerHandler<?>> e : CatalogHandlers.containers) {
         if (e.getKey().isInstance(screen)) {
            try {
               Collection<IGuiClickableArea> areas = ((IGuiContainerHandler<AbstractContainerScreen<?>>)e.getValue()).getGuiClickableAreas(screen, gx, gy);
               if (areas != null) {
                  for (IGuiClickableArea a : areas) {
                     Rect2i r = a.getArea();
                     if (r != null && r.contains((int)gx, (int)gy)) {
                        out.add(a);
                     }
                  }
               }
            } catch (Throwable ignored) {
            }
         }
      }

      return out;
   }

   public static boolean clickArea(Screen screen, double mx, double my) {
      if (screen instanceof AbstractContainerScreen<?> acs && !CatalogHandlers.containers.isEmpty()) {
         IJeiRuntime rt = CatalogRuntime.get();
         if (rt == null) {
            return false;
         }

         IFocusFactory focus = rt.getJeiHelpers().getFocusFactory();

         for (IGuiClickableArea a : areasAt(acs, mx, my)) {
            try {
               if (!CatalogRuntime.opensNothing(() -> a.onClick(focus, rt.getRecipesGui()))) {
                  return true;
               }
            } catch (Throwable ignored) {
            }
         }

         return false;
      }

      return false;
   }

   public static List<Component> clickAreaTooltip(Screen screen, double mx, double my) {
      if (screen instanceof AbstractContainerScreen<?> acs && !CatalogHandlers.containers.isEmpty() && CatalogRuntime.get() != null) {
         for (IGuiClickableArea a : areasAt(acs, mx, my)) {
            try {
               if (a.isTooltipEnabled()) {
                  List<Component> lines = new ArrayList<>();
                  a.getTooltip(CatalogPlugin.CatalogDisplay.tooltipCollector(lines));
                  if (lines.isEmpty()) {
                     lines.add(Component.translatable("tei.tooltip.show_recipes"));
                  }

                  return lines;
               }
            } catch (Throwable ignored) {
            }
         }

         return List.of();
      }

      return List.of();
   }

   static <T> IClickableIngredient<T> clickable(final ITypedIngredient<T> typed, final Rect2i area) {
      return new IClickableIngredient<>() {
         @Override
         public ITypedIngredient<T> getTypedIngredient() {
            return typed;
         }

         @Override
         public Rect2i getArea() {
            return area;
         }
      };
   }

   @Nullable
   public static ItemStack ingredientAt(Screen screen, double mx, double my) {
      if (CatalogRuntime.get() == null) {
         return null;
      } else {
         if (screen instanceof AbstractContainerScreen<?> acs) {
            for (Entry<Class<?>, IGuiContainerHandler<?>> e : CatalogHandlers.containers) {
               if (e.getKey().isInstance(screen)) {
                  try {
                     ItemStack s = stackOf(
                        ((IGuiContainerHandler<AbstractContainerScreen<?>>)e.getValue()).getClickableIngredientUnderMouse(FACTORY, acs, mx, my)
                     );
                     if (s != null) {
                        return s;
                     }
                  } catch (Throwable ignored) {
                  }
               }
            }
         }

         for (IGlobalGuiHandler g : CatalogHandlers.global) {
            try {
               ItemStack s = stackOf(g.getClickableIngredientUnderMouse(FACTORY, mx, my));
               if (s != null) {
                  return s;
               }
            } catch (Throwable ignored) {
            }
         }

         return null;
      }
   }

   @Nullable
   private static ItemStack stackOf(@Nullable Optional<? extends IClickableIngredient<?>> found) {
      if (found != null && !found.isEmpty()) {
         IClickableIngredient<?> c = found.get();
         Object type = null;
         Object value = null;
         ITypedIngredient<?> typed = null;

         try {
            typed = c.getTypedIngredient();
         } catch (Throwable ignored) {
         }

         if (typed != null) {
            type = typed.getType();
            value = typed.getIngredient();
         } else {
            try {
               value = c.getIngredient();
               type = c.getIngredientType();
            } catch (Throwable ignored) {
            }

            if (value instanceof ITypedIngredient<?> t) {
               type = t.getType();
               value = t.getIngredient();
            }
         }

         if (value == null) {
            return null;
         } else if (value instanceof ItemStack s) {
            return s.isEmpty() ? null : s.copyWithCount(1);
         } else {
            TeiFluidStack var6 = CatalogFluids.asFluid(value);
            if (var6 != null) {
               return var6.isEmpty() ? null : FluidIngredients.stack(var6.getFluid());
            } else {
               return type == null ? null : CatalogPlugin.carrierOf(type, value);
            }
         }
      } else {
         return null;
      }
   }
}
