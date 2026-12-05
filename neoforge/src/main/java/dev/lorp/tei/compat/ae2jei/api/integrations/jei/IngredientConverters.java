package dev.lorp.tei.compat.ae2jei.api.integrations.jei;

import appeng.api.stacks.GenericStack;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.ingredients.IIngredientType;
import org.jetbrains.annotations.Nullable;

public final class IngredientConverters {
   private IngredientConverters() {
   }

   public static boolean register(IngredientConverter<?> converter) {
      return dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverters.register(new IngredientConverters.Bridge<>(converter));
   }

   public static List<IngredientConverter<?>> getConverters() {
      List<IngredientConverter<?>> out = new ArrayList<>();

      for (dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverter<?> c : dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverters.getConverters()) {
         out.add(unwrap(c));
      }

      return List.copyOf(out);
   }

   @Nullable
   public static <T> IngredientConverter<T> getConverter(IIngredientType<T> type) {
      dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverter<T> c = dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverters.getConverter(
         type
      );
      return c == null ? null : unwrap(c);
   }

   private static <T> IngredientConverter<T> unwrap(dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverter<T> c) {
      return (IngredientConverter<T>)(c instanceof IngredientConverters.Bridge b ? b.converter() : new IngredientConverters.Reverse<>(c));
   }

   private static record Bridge<T>(IngredientConverter<T> converter) implements dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverter<T> {
      @Override
      public IIngredientType<T> getIngredientType() {
         return this.converter.getIngredientType();
      }

      @Nullable
      @Override
      public T getIngredientFromStack(GenericStack stack) {
         return this.converter.getIngredientFromStack(stack);
      }

      @Nullable
      @Override
      public GenericStack getStackFromIngredient(T ingredient) {
         return this.converter.getStackFromIngredient(ingredient);
      }
   }

   private static record Reverse<T>(dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverter<T> converter) implements IngredientConverter<T> {
      @Override
      public IIngredientType<T> getIngredientType() {
         return this.converter.getIngredientType();
      }

      @Nullable
      @Override
      public T getIngredientFromStack(GenericStack stack) {
         return this.converter.getIngredientFromStack(stack);
      }

      @Nullable
      @Override
      public GenericStack getStackFromIngredient(T ingredient) {
         return this.converter.getStackFromIngredient(ingredient);
      }
   }
}
