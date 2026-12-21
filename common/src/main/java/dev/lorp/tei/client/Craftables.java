package dev.lorp.tei.client;

import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.plugin.vanilla.VanillaPlugin;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap.Entry;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class Craftables {
   private static List<ItemStack> cached = List.of();
   private static long lastSignature = Long.MIN_VALUE;
   private static RecipeIndex lastIndex;
   private static int lastGrid;
   private static List<? extends String> lastCategories;
   private static boolean held;
   private static final Reference2IntOpenHashMap<Item> COUNTS = new Reference2IntOpenHashMap();
   private static final long DEBOUNCE_NS = 150000000L;
   private static long lastComputedAt;
   private static double heldX;
   private static double heldY;

   private Craftables() {
   }

   public static void forgetIndex() {
      lastIndex = null;
   }

   public static void reset() {
      cached = List.of();
      lastSignature = Long.MIN_VALUE;
      lastIndex = null;
      held = false;
   }

   public static void hold(double mx, double my) {
      held = true;
      heldX = mx;
      heldY = my;
   }

   private static boolean isHeld() {
      if (!held) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         double mx = mc.mouseHandler.xpos() * (double)mc.getWindow().getGuiScaledWidth() / (double)mc.getWindow().getScreenWidth();
         double my = mc.mouseHandler.ypos() * (double)mc.getWindow().getGuiScaledHeight() / (double)mc.getWindow().getScreenHeight();
         if (Math.abs(mx - heldX) < 2.0 && Math.abs(my - heldY) < 2.0) {
            return true;
         } else {
            held = false;
            return false;
         }
      }
   }

   public static List<ItemStack> get(Screen screen) {
      if (!(screen instanceof AbstractContainerScreen<?> acs) || Minecraft.getInstance().player == null) {
         return List.of();
      }

      if (isHeld() && !cached.isEmpty()) {
         return cached;
      } else {
         int grid = acs.getMenu() instanceof CraftingMenu ? 3 : 2;
         Reference2IntOpenHashMap<Item> counts = COUNTS;
         counts.clear();
         long sig = (long)grid;

         for (Slot s : acs.getMenu().slots) {
            if (!(s instanceof ResultSlot) && s.hasItem()) {
               ItemStack st = s.getItem();
               counts.addTo(st.getItem(), st.getCount());
            }
         }

         ObjectIterator var10 = counts.reference2IntEntrySet().iterator();

         while (var10.hasNext()) {
            Entry<Item> e = (Entry<Item>)var10.next();
            sig = sig * 31L + (long)System.identityHashCode(e.getKey()) * 17L + (long)e.getIntValue();
         }

         RecipeIndex index = IndexManager.get();
         List<? extends String> categories = TeiConfig.CRAFTABLES_CATEGORIES.get();
         if (sig == lastSignature && index == lastIndex && grid == lastGrid && categories == lastCategories) {
            return cached;
         } else if (index == lastIndex && grid == lastGrid && categories == lastCategories && System.nanoTime() - lastComputedAt < DEBOUNCE_NS) {
            return cached;
         } else {
            lastComputedAt = System.nanoTime();
            lastSignature = sig;
            lastIndex = index;
            lastGrid = grid;
            lastCategories = categories;
            cached = compute(index, counts, grid, categories);
            return cached;
         }
      }
   }

   private static List<ItemStack> compute(RecipeIndex index, Reference2IntOpenHashMap<Item> counts, int grid, List<? extends String> categories) {
      List<ItemStack> out = new ArrayList<>();
      Set<Item> seen = new HashSet<>();
      if (counts.isEmpty()) {
         return out;
      } else {
         for (String id : categories) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            TeiCategory category = rl == null ? null : index.category(rl);
            if (category != null) {
               collect(index.inCategory(category), counts, rl.equals(VanillaPlugin.CRAFTING.id()) ? grid : 0, out, seen);
            }
         }

         return out;
      }
   }

   private static void collect(List<TeiDisplay> displays, Reference2IntOpenHashMap<Item> counts, int grid, List<ItemStack> out, Set<Item> seen) {
      for (TeiDisplay d : displays) {
         if ((grid == 0 || fits(d, grid)) && satisfiable(d, counts)) {
            for (TeiSlot s : d.slots()) {
               if (s.role() == TeiSlot.Role.OUTPUT && !s.stacks().isEmpty()) {
                  ItemStack o = s.stacks().getFirst();
                  if (seen.add(o.getItem())) {
                     out.add(o.copyWithCount(1));
                  }
               }
            }
         }
      }
   }

   private static boolean fits(TeiDisplay d, int grid) {
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.stacks().isEmpty() && (s.x() / 18 >= grid || s.y() / 18 >= grid)) {
            return false;
         }
      }

      return true;
   }

   private static boolean satisfiable(TeiDisplay d, Reference2IntOpenHashMap<Item> counts) {
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.stacks().isEmpty()) {
            boolean possible = false;

            for (ItemStack alt : s.stacks()) {
               if (counts.getInt(alt.getItem()) >= Math.max(1, alt.getCount())) {
                  possible = true;
                  break;
               }
            }

            if (!possible) {
               return false;
            }
         }
      }

      Reference2IntOpenHashMap<Item> left = new Reference2IntOpenHashMap(counts);
      boolean any = false;

      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.stacks().isEmpty()) {
            any = true;
            boolean found = false;

            for (ItemStack alt : s.stacks()) {
               int have = left.getInt(alt.getItem());
               int need = Math.max(1, alt.getCount());
               if (have >= need) {
                  left.put(alt.getItem(), have - need);
                  found = true;
                  break;
               }
            }

            if (!found) {
               return false;
            }
         }
      }

      return any;
   }
}
