package dev.lorp.tei.core;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceLocation;

public final class RecipeVisibility {
   private static final AtomicInteger VERSION = new AtomicInteger();
   private static volatile Set<ResourceLocation> hiddenCategories = Set.of();

   private RecipeVisibility() {
   }

   public static int version() {
      return VERSION.get();
   }

   static void bump() {
      VERSION.incrementAndGet();
   }

   public static boolean isCategoryHidden(ResourceLocation id) {
      Set<ResourceLocation> h = hiddenCategories;
      return !h.isEmpty() && h.contains(id);
   }

   public static boolean anyCategoryHidden() {
      return !hiddenCategories.isEmpty();
   }

   public static synchronized void setCategoryHidden(ResourceLocation id, boolean hidden) {
      Set<ResourceLocation> next = new HashSet<>(hiddenCategories);
      if (hidden ? next.add(id) : next.remove(id)) {
         hiddenCategories = Set.copyOf(next);
         bump();
      }
   }

   public static synchronized void clearSession() {
      if (!hiddenCategories.isEmpty()) {
         hiddenCategories = Set.of();
         bump();
      }
   }
}
