package dev.lorp.tei.client;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.RecipeTreeScreen;
import dev.lorp.tei.client.transfer.SlotFill;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * "Synthetic favorites" of the recipe tree's crafting mode: every step still left to craft and every
 * material still to gather, shown at the top of the favorites sidebar with its remaining amount.
 */
public final class TreeProgress {
   /** Nothing in the inventory can start this step. */
   public static final int NONE = 0;
   /** The inventory covers at least one batch. */
   public static final int SOME = 1;
   /** The inventory covers every remaining batch. */
   public static final int ALL = 2;
   /** A raw material that still has to be gathered. */
   public static final int MATERIAL = -1;
   private static final long REFRESH_NANOS = 250_000_000L;
   private static List<Favorites.Entry> entries = List.of();
   private static final Map<Favorites.Entry, TreeProgress.Info> INFO = new IdentityHashMap<>();
   private static int version;
   private static int seenState = -1;
   private static Map<Object, Long> seenInventory = Map.of();
   private static long lastCheck;

   private TreeProgress() {
   }

   public static List<Favorites.Entry> entries() {
      refresh();
      return entries;
   }

   /** Changes whenever {@link #entries()} would return a different list. */
   public static int version() {
      refresh();
      return version;
   }

   @Nullable
   public static TreeProgress.Info info(Favorites.Entry e) {
      return INFO.get(e);
   }

   private static void refresh() {
      long now = System.nanoTime();
      int state = RecipeTreeScreen.stateVersion();
      if (state == seenState && now - lastCheck < REFRESH_NANOS) {
         return;
      }

      lastCheck = now;
      if (!RecipeTreeScreen.craftingMode()) {
         seenState = state;
         if (!entries.isEmpty()) {
            entries = List.of();
            INFO.clear();
            version++;
         }

         return;
      }

      Map<Object, Long> inv = RecipeTreeScreen.inventory();
      if (state == seenState && inv.equals(seenInventory)) {
         return;
      }

      seenState = state;
      seenInventory = inv;
      rebuild(inv);
   }

   private static void rebuild(Map<Object, Long> inv) {
      List<RecipeTreeScreen.Step> steps = RecipeTreeScreen.remainingSteps(inv);
      if (steps.isEmpty()) {
         // Everything is crafted: leave crafting mode, as EMI does.
         RecipeTreeScreen.setCraftingMode(false);
         seenState = RecipeTreeScreen.stateVersion();
         entries = List.of();
         INFO.clear();
         version++;
         return;
      }

      List<ItemStack> invStacks = new ArrayList<>();
      if (Minecraft.getInstance().player != null) {
         for (ItemStack s : Minecraft.getInstance().player.getInventory().items) {
            if (!s.isEmpty()) {
               invStacks.add(s);
            }
         }
      }

      List<Favorites.Entry> out = new ArrayList<>();
      INFO.clear();

      for (RecipeTreeScreen.Step s : steps) {
         int st = MATERIAL;
         if (s.display() != null) {
            long can = craftable(s.display(), invStacks);
            st = can >= s.batches() ? ALL : (can > 0L ? SOME : NONE);
         }

         Favorites.Entry e = new Favorites.Entry(s.stack(), s.display() != null ? s.display().id() : null);
         out.add(e);
         INFO.put(e, new TreeProgress.Info(s.remaining(), s.total(), s.batches(), st));
      }

      entries = List.copyOf(out);
      version++;
   }

   private static long craftable(TeiDisplay d, List<ItemStack> inv) {
      List<List<ItemStack>> ingredients = new ArrayList<>();

      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.stacks().isEmpty()) {
            ingredients.add(s.stacks());
         }
      }

      try {
         return SlotFill.maxBatches(ingredients, inv);
      } catch (RuntimeException e) {
         return 0L;
      }
   }

   public static String compact(long n) {
      if (n < 10_000L) {
         return String.valueOf(n);
      } else if (n < 1_000_000L) {
         return n / 1000L + "k";
      } else {
         return n / 1_000_000L + "M";
      }
   }

   public static int color(int state) {
      return switch (state) {
         case MATERIAL -> -43691;
         case SOME -> -43521;
         case ALL -> -11141121;
         default -> -22016;
      };
   }

   public static List<Component> tooltip(Favorites.Entry e) {
      TreeProgress.Info i = INFO.get(e);
      if (i == null) {
         return List.of();
      }

      List<Component> out = new ArrayList<>();
      out.add(Component.translatable("tei.tree.syn.remaining", i.remaining).withStyle(ChatFormatting.GRAY));
      out.add(Component.translatable("tei.tree.syn.obtained", i.total - i.remaining, i.total).withStyle(ChatFormatting.GRAY));
      if (i.state == MATERIAL) {
         out.add(Component.translatable("tei.tree.syn.gather").withStyle(ChatFormatting.RED));
      } else {
         out.add(Component.translatable("tei.tree.syn.batches", i.batches).withStyle(ChatFormatting.GRAY));
         String key = i.state == ALL ? "tei.tree.syn.all" : (i.state == SOME ? "tei.tree.syn.some" : "tei.tree.syn.none");
         out.add(Component.translatable(key));
      }

      return out;
   }

   public static record Info(long remaining, long total, long batches, int state) {
   }
}
