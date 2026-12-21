package dev.lorp.tei.core;

import java.util.AbstractList;
import java.util.List;
import java.util.RandomAccess;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.item.ItemStack;

/**
 * One shared ItemStack per distinct stack (item, all components, count) for the stacks recipe slots show.
 *
 * <p>Recipe plugins hand TEI a fresh copy of every stack for every slot: a tag slot with 40 planks in 300 recipes is 12,000
 * stacks, each with its own component map. With ~65,000 displays that was over 3 million stacks (~800 MB with their
 * component maps) where a few hundred thousand distinct ones exist. Display stacks are never changed in place (everything
 * that edits a stack edits a copy), so identical ones can be one instance.
 *
 * <p>The pool lives for the connection, so a rebuild after join reuses the stacks of the previous build instead of holding
 * a second set while both indexes are alive. It is cleared on disconnect. Thread safe: plugins register off the main thread.
 */
public final class StackPool {
   private static final ConcurrentHashMap<Key, ItemStack> POOL = new ConcurrentHashMap<>();
   // One list per distinct sequence of shared stacks: the same tag or output list appears in hundreds of slots, and each
   // used to carry its own array (about 70 MB of ItemStack[] on the Fallen Eden pack).
   private static final ConcurrentHashMap<ListKey, Interned> LISTS = new ConcurrentHashMap<>();

   private StackPool() {
   }

   /** The shared instance equal to {@code s}; {@code s} itself becomes the shared one if it is new. The caller must not change it afterwards. */
   public static ItemStack intern(ItemStack s) {
      if (s == null || s.isEmpty()) {
         return ItemStack.EMPTY;
      }

      ItemStack prev = POOL.putIfAbsent(new Key(s), s);
      return prev != null ? prev : s;
   }

   /** Like {@link #intern} for a stack the caller keeps using: a new entry stores a copy. */
   public static ItemStack internCopy(ItemStack s) {
      if (s == null || s.isEmpty()) {
         return ItemStack.EMPTY;
      }

      ItemStack prev = POOL.get(new Key(s));
      return prev != null ? prev : intern(s.copy());
   }

   /** An unmodifiable list of the shared instances; a list this method already returned is passed through as is. */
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

   /** One instance per distinct slot note ("Not consumed", "25%", ...); notes are only ever copied before styling. */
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

   /** Lets the client move per-list knowledge (the tag a slot list stands for) from a plugin's list to the interned one. */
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

   /** A list of shared stacks, compared by element identity (the elements are already interned). */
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

   /** Unmodifiable list over shared stacks; also marks a list as already interned. */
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
