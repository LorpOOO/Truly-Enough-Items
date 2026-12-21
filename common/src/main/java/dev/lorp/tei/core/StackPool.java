package dev.lorp.tei.core;

import java.util.AbstractList;
import java.util.List;
import java.util.RandomAccess;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.item.ItemStack;

public final class StackPool {
   private static final ConcurrentHashMap<Key, ItemStack> POOL = new ConcurrentHashMap<>();
   private static final ConcurrentHashMap<ListKey, Interned> LISTS = new ConcurrentHashMap<>();

   private StackPool() {
   }

   public static ItemStack intern(ItemStack s) {
      if (s == null || s.isEmpty()) {
         return ItemStack.EMPTY;
      }

      ItemStack prev = POOL.putIfAbsent(new Key(s), s);
      return prev != null ? prev : s;
   }

   public static ItemStack internCopy(ItemStack s) {
      if (s == null || s.isEmpty()) {
         return ItemStack.EMPTY;
      }

      ItemStack prev = POOL.get(new Key(s));
      return prev != null ? prev : intern(s.copy());
   }

   public static List<ItemStack> internAll(List<ItemStack> stacks) {
      if (stacks instanceof Interned) {
         return stacks;
      }

      int n = stacks.size();
      if (n == 0) {
         return Interned.EMPTY;
      }

      ItemStack[] out = new ItemStack[n];
      for (int i = 0; i < n; i++) {
         out[i] = intern(stacks.get(i));
      }

      Interned made = new Interned(out);
      Interned prev = LISTS.putIfAbsent(new ListKey(out), made);
      return prev != null ? prev : made;
   }

   private static final ConcurrentHashMap<net.minecraft.network.chat.Component, net.minecraft.network.chat.Component> NOTES = new ConcurrentHashMap<>();

   public static net.minecraft.network.chat.Component internNote(net.minecraft.network.chat.Component c) {
      try {
         net.minecraft.network.chat.Component prev = NOTES.putIfAbsent(c, c);
         return prev != null ? prev : c;
      } catch (Throwable t) {
         return c;
      }
   }

   public static int lists() {
      return LISTS.size();
   }

   public static volatile java.util.function.BiConsumer<List<ItemStack>, List<ItemStack>> carry = (from, to) -> {
   };

   public static void carryOver(List<ItemStack> from, List<ItemStack> to) {
      try {
         carry.accept(from, to);
      } catch (Throwable ignored) {
      }
   }

   public static int size() {
      return POOL.size();
   }

   public static void clear() {
      POOL.clear();
      LISTS.clear();
      NOTES.clear();
   }

   private static final class ListKey {
      private final ItemStack[] stacks;
      private final int hash;

      ListKey(ItemStack[] stacks) {
         this.stacks = stacks;
         int h = 1;
         for (ItemStack s : stacks) {
            h = 31 * h + System.identityHashCode(s);
         }

         this.hash = h;
      }

      @Override
      public int hashCode() {
         return this.hash;
      }

      @Override
      public boolean equals(Object o) {
         if (!(o instanceof ListKey k) || k.hash != this.hash || k.stacks.length != this.stacks.length) {
            return false;
         }

         for (int i = 0; i < this.stacks.length; i++) {
            if (this.stacks[i] != k.stacks[i]) {
               return false;
            }
         }

         return true;
      }
   }

   private static final class Key {
      private final ItemStack stack;
      private final int hash;

      Key(ItemStack stack) {
         this.stack = stack;
         this.hash = ItemStack.hashItemAndComponents(stack) * 31 + stack.getCount();
      }

      @Override
      public int hashCode() {
         return this.hash;
      }

      @Override
      public boolean equals(Object o) {
         return o instanceof Key k && this.hash == k.hash && ItemStack.matches(this.stack, k.stack);
      }
   }

   static final class Interned extends AbstractList<ItemStack> implements RandomAccess {
      static final Interned EMPTY = new Interned(new ItemStack[0]);
      private final ItemStack[] stacks;

      Interned(ItemStack[] stacks) {
         this.stacks = stacks;
      }

      @Override
      public ItemStack get(int index) {
         return this.stacks[index];
      }

      @Override
      public int size() {
         return this.stacks.length;
      }
   }
}
