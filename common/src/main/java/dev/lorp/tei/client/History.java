package dev.lorp.tei.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.ItemStack;

public final class History {
   private static final int LIMIT = 108;
   private static final List<ItemStack> LOOKUP = new ArrayList<>();
   private static final List<ItemStack> CRAFT = new ArrayList<>();
   private static int version;

   private History() {
   }

   public static int version() {
      return version;
   }

   public static void addLookup(ItemStack stack) {
      add(LOOKUP, stack);
   }

   public static void addCraft(ItemStack stack) {
      add(CRAFT, stack);
   }

   private static void add(List<ItemStack> list, ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         list.removeIf(s -> dev.lorp.tei.core.StackIdentity.same(s, stack));
         list.addFirst(stack.copyWithCount(1));

         while (list.size() > 108) {
            list.removeLast();
         }

         version++;
      }
   }

   public static List<ItemStack> lookups() {
      return Collections.unmodifiableList(LOOKUP);
   }

   public static List<ItemStack> crafts() {
      return Collections.unmodifiableList(CRAFT);
   }

   public static void remove(ItemStack stack) {
      if (LOOKUP.removeIf(s -> dev.lorp.tei.core.StackIdentity.same(s, stack)) | CRAFT.removeIf(s -> dev.lorp.tei.core.StackIdentity.same(s, stack))) {
         version++;
      }
   }

   public static void clear() {
      LOOKUP.clear();
      CRAFT.clear();
      version++;
   }
}
