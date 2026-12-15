package dev.lorp.tei.client.transfer;

import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.plugin.vanilla.VanillaPlugin;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

public final class GridTransfer implements TransferHandler {
   public static final Component NOT_ENOUGH = Component.translatableWithFallback("emi.not_enough_ingredients", "Not enough ingredients to craft");

   @Override
   public boolean alwaysShows(TeiDisplay display) {
      TeiCategory c = display.category();
      return c == VanillaPlugin.CRAFTING
         || c == VanillaPlugin.SMELTING
         || c == VanillaPlugin.BLASTING
         || c == VanillaPlugin.SMOKING
         || c == VanillaPlugin.SMITHING
         || c == VanillaPlugin.STONECUTTING;
   }

   static List<TeiSlot> inputs(TeiDisplay d) {
      List<TeiSlot> out = new ArrayList<>();

      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT) {
            out.add(s);
         }
      }

      return out;
   }

   static ItemStack firstOutput(TeiDisplay d) {
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.OUTPUT && !s.stacks().isEmpty()) {
            return s.stacks().getFirst();
         }
      }

      return ItemStack.EMPTY;
   }

   @Nullable
   static RecipeHolder<?> holder(TeiDisplay d) {
      ClientLevel level = Minecraft.getInstance().level;
      return d.id() != null && level != null ? (RecipeHolder)level.getRecipeManager().byKey(d.id()).orElse(null) : null;
   }

   @Nullable
   @Override
   public Transfer find(AbstractContainerScreen<?> screen, TeiDisplay d) {
      AbstractContainerMenu menu = screen.getMenu();
      TeiCategory c = d.category();
      if (c == VanillaPlugin.CRAFTING) {
         return crafting(screen, menu, d);
      } else if (c == VanillaPlugin.SMITHING) {
         return menu instanceof SmithingMenu ? fixed(screen, menu, d, 3, (Slot)menu.slots.get(SmithingMenu.RESULT_SLOT)) : null;
      } else if (c == VanillaPlugin.STONECUTTING) {
         // The cut itself is picked on the stonecutter's own list: only its input is filled.
         return menu instanceof StonecutterMenu ? fixed(screen, menu, d, 1, null) : null;
      } else {
         RecipeBookType book = c == VanillaPlugin.SMELTING
            ? RecipeBookType.FURNACE
            : (c == VanillaPlugin.BLASTING ? RecipeBookType.BLAST_FURNACE : (c == VanillaPlugin.SMOKING ? RecipeBookType.SMOKER : null));
         if (book != null && menu instanceof AbstractFurnaceMenu furnace && furnace.getRecipeBookType() == book) {
            List<TeiSlot> in = inputs(d);
            if (in.isEmpty()) {
               return null;
            }

            List<Slot> crafting = List.of((Slot)menu.slots.get(0));
            List<Slot> sources = new ArrayList<>(crafting);
            sources.addAll(SlotFill.playerSlots(menu));
            return new GridTransfer.Bound(screen, d, List.of(in.getFirst().stacks()), List.of(in.getFirst()), crafting, sources, null);
         }

         return null;
      }
   }

   /** A menu whose first {@code count} slots take the shown inputs in order, left to right (smithing table, stonecutter). */
   @Nullable
   private static Transfer fixed(AbstractContainerScreen<?> screen, AbstractContainerMenu menu, TeiDisplay d, int count, @Nullable Slot output) {
      List<TeiSlot> in = new ArrayList<>(inputs(d));
      in.sort(java.util.Comparator.comparingInt(TeiSlot::y).thenComparingInt(TeiSlot::x));
      if (in.isEmpty() || in.size() > count || menu.slots.size() <= count) {
         return null;
      }

      List<List<ItemStack>> ingredients = new ArrayList<>();
      List<TeiSlot> slotOf = new ArrayList<>();
      List<Slot> crafting = new ArrayList<>();
      for (int i = 0; i < count; i++) {
         TeiSlot s = i < in.size() ? in.get(i) : null;
         ingredients.add(s == null ? List.of() : s.stacks());
         slotOf.add(s);
         crafting.add((Slot)menu.slots.get(i));
      }

      List<Slot> sources = new ArrayList<>(crafting);
      sources.addAll(SlotFill.playerSlots(menu));
      return new GridTransfer.Bound(screen, d, ingredients, slotOf, crafting, sources, output);
   }

   /** The grid filled from the recipe itself: a shaped pattern at its own place, anything else in order. */
   @Nullable
   private static Transfer fromRecipe(
      AbstractContainerScreen<?> screen, AbstractContainerMenu menu, TeiDisplay d, net.minecraft.world.item.crafting.CraftingRecipe recipe,
      int w, int h, List<Slot> gridSlots, @Nullable Slot output
   ) {
      List<net.minecraft.world.item.crafting.Ingredient> ings;
      try {
         ings = recipe.getIngredients();
      } catch (Throwable t) {
         return null;
      }

      if (ings == null || ings.isEmpty() || ings.stream().allMatch(net.minecraft.world.item.crafting.Ingredient::isEmpty)) {
         return null;
      }

      int rw = 0;
      int rh = 0;
      if (recipe instanceof ShapedRecipe shaped) {
         rw = shaped.getWidth();
         rh = shaped.getHeight();
      } else {
         // Other shaped recipes (NeoForge's IShapedRecipe and look-alikes) expose the same two getters.
         try {
            rw = (Integer)recipe.getClass().getMethod("getWidth").invoke(recipe);
            rh = (Integer)recipe.getClass().getMethod("getHeight").invoke(recipe);
         } catch (Throwable notShaped) {
            rw = 0;
            rh = 0;
         }
      }

      List<List<ItemStack>> ingredients = new ArrayList<>();
      List<TeiSlot> slotOf = new ArrayList<>();
      for (int i = 0; i < w * h; i++) {
         ingredients.add(List.of());
         slotOf.add(null);
      }

      if (rw > 0 && rh > 0 && rw * rh == ings.size()) {
         if (rw > w || rh > h) {
            return null;
         }

         for (int row = 0; row < rh; row++) {
            for (int col = 0; col < rw; col++) {
               net.minecraft.world.item.crafting.Ingredient ing = ings.get(row * rw + col);
               if (!ing.isEmpty()) {
                  int index = row * w + col;
                  ingredients.set(index, List.of(ing.getItems()));
                  slotOf.set(index, slotAt(d, col, row));
               }
            }
         }
      } else {
         int next = 0;
         for (net.minecraft.world.item.crafting.Ingredient ing : ings) {
            if (!ing.isEmpty()) {
               if (next >= w * h) {
                  return null;
               }

               ingredients.set(next, List.of(ing.getItems()));
               next++;
            }
         }
      }

      List<Slot> crafting = new ArrayList<>(gridSlots.subList(0, w * h));
      List<Slot> sources = new ArrayList<>(crafting);
      sources.addAll(SlotFill.playerSlots(menu));
      return new GridTransfer.Bound(screen, d, ingredients, slotOf, crafting, sources, output);
   }

   /** The shown input slot at a grid cell, for the "missing" highlight; null when the display is not laid out as a grid. */
   @Nullable
   private static TeiSlot slotAt(TeiDisplay d, int col, int row) {
      for (TeiSlot s : inputs(d)) {
         if (s.x() / 18 == col && s.y() / 18 == row) {
            return s;
         }
      }

      return null;
   }

   /** Fills {@code ingredients}/{@code slotOf} (w*h cells) from the shown inputs; false when they do not fit. */
   private static boolean place(TeiDisplay d, int w, int h, boolean byPosition, List<List<ItemStack>> ingredients, List<TeiSlot> slotOf) {
      ingredients.clear();
      slotOf.clear();

      for (int i = 0; i < w * h; i++) {
         ingredients.add(List.of());
         slotOf.add(null);
      }

      int next = 0;

      for (TeiSlot s : inputs(d)) {
         if (!s.stacks().isEmpty()) {
            int index;
            if (byPosition) {
               int col = s.x() / 18;
               int row = s.y() / 18;
               if (col >= w || row >= h) {
                  return false;
               }

               index = row * w + col;
            } else {
               if (next >= w * h) {
                  return false;
               }

               index = next++;
            }

            ingredients.set(index, s.stacks());
            slotOf.set(index, s);
         }
      }

      return true;
   }

   @Nullable
   private static Transfer crafting(AbstractContainerScreen<?> screen, AbstractContainerMenu menu, TeiDisplay d) {
      CraftingContainer grid = null;
      List<Slot> gridSlots = new ArrayList<>();
      Slot output = null;

      for (Slot s : menu.slots) {
         if (s instanceof ResultSlot && output == null) {
            output = s;
         }

         if (s.container instanceof CraftingContainer cc && (grid == null || grid == cc)) {
            grid = cc;
            gridSlots.add(s);
         }
      }

      if (grid != null && grid.getWidth() > 0 && grid.getHeight() > 0) {
         int w = grid.getWidth();
         int h = grid.getHeight();
         gridSlots.sort(Comparator.comparingInt(Slot::getContainerSlot));
         if (gridSlots.size() < w * h) {
            return null;
         } else {
            RecipeHolder<?> holder = holder(d);
            RecipeHolder<?> backing = d.backingRecipe();
            if (backing != null && backing.value() instanceof net.minecraft.world.item.crafting.CraftingRecipe cr) {
               // EMI/JEI displays of mod recipes (Sophisticated Storage's and the like) can show generated or cycling
               // slots that hold nothing usable: fill the grid from the game recipe they stand for.
               Transfer fromRecipe = fromRecipe(screen, menu, d, cr, w, h, gridSlots, output);
               if (fromRecipe != null) {
                  return fromRecipe;
               }
            }

            if (holder == null) {
               holder = backing;
            }

            // Known shapeless: in order. Known shaped (or no recipe at all): by the shown slot positions. A mod's own
            // recipe class: positions when they fit the grid (that is how such displays lay a shaped recipe out),
            // otherwise in order, as a shapeless recipe would take them.
            boolean shapeless = holder != null && holder.value() instanceof net.minecraft.world.item.crafting.ShapelessRecipe;
            boolean shaped = holder == null || holder.value() instanceof ShapedRecipe;
            List<List<ItemStack>> ingredients = new ArrayList<>();
            List<TeiSlot> slotOf = new ArrayList<>();
            if (!shapeless && place(d, w, h, true, ingredients, slotOf)) {
               // laid out by position
            } else if (shaped || !place(d, w, h, false, ingredients, slotOf)) {
               return null;
            }

            List<Slot> crafting = new ArrayList<>(gridSlots.subList(0, w * h));
            List<Slot> sources = new ArrayList<>(crafting);
            sources.addAll(SlotFill.playerSlots(menu));
            return new GridTransfer.Bound(screen, d, ingredients, slotOf, crafting, sources, output);
         }
      } else {
         return null;
      }
   }

   private static final class Bound implements Transfer {
      final AbstractContainerScreen<?> screen;
      final TeiDisplay display;
      final List<List<ItemStack>> ingredients;
      final List<TeiSlot> slotOf;
      final List<Slot> crafting;
      final List<Slot> sources;
      @Nullable
      final Slot output;
      final List<Boolean> available;
      final boolean can;
      final List<ItemStack> inventory;

      Bound(
         AbstractContainerScreen<?> screen,
         TeiDisplay display,
         List<List<ItemStack>> ingredients,
         List<TeiSlot> slotOf,
         List<Slot> crafting,
         List<Slot> sources,
         @Nullable Slot output
      ) {
         this.screen = screen;
         this.display = display;
         this.ingredients = ingredients;
         this.slotOf = slotOf;
         this.crafting = crafting;
         this.sources = sources;
         this.output = output;
         this.inventory = SlotFill.contents(sources, screen.getMenu());
         this.available = SlotFill.availability(ingredients, this.inventory);
         this.can = SlotFill.canCraft(ingredients, this.inventory, 1L);
      }

      @Override
      public boolean canCraft() {
         return this.can;
      }

      @Override
      public List<Component> tooltip() {
         return this.can ? List.of() : List.of(GridTransfer.NOT_ENOUGH);
      }

      @Override
      public void renderFeedback(GuiGraphics g, int x, int y, int mx, int my) {
         for (int i = 0; i < this.slotOf.size(); i++) {
            TeiSlot s = this.slotOf.get(i);
            if (s != null && !this.available.get(i)) {
               g.fill(x + s.x(), y + s.y(), x + s.x() + s.size(), y + s.y() + s.size(), 1157562368);
            }
         }
      }

      @Override
      public long batches() {
         return SlotFill.maxBatches(this.ingredients, this.inventory);
      }

      @Override
      public boolean craft(int amount, Transfer.Destination destination) {
         AbstractContainerMenu menu = this.screen.getMenu();
         List<ItemStack> stacks = SlotFill.plan(this.ingredients, this.sources, this.crafting, this.output, GridTransfer.firstOutput(this.display), amount);
         if (stacks == null) {
            return false;
         } else if (SlotFill.serverSupported()) {
            return SlotFill.fill(menu, this.sources, this.crafting, this.output, stacks, destination);
         } else {
            Minecraft mc = Minecraft.getInstance();
            RecipeHolder<?> holder = GridTransfer.holder(this.display);
            if (holder != null
               && menu instanceof RecipeBookMenu
               && mc.player != null
               && mc.gameMode != null
               && mc.player.getRecipeBook().contains(holder)
               && menu.getCarried().isEmpty()) {
               if (amount == Integer.MAX_VALUE) {
                  mc.gameMode.handlePlaceRecipe(menu.containerId, holder, true);
               } else {
                  for (int i = 0; i < Math.min(64, Math.max(1, amount)); i++) {
                     mc.gameMode.handlePlaceRecipe(menu.containerId, holder, false);
                  }
               }

               SlotFill.clickOutput(menu, this.output, destination);
               return true;
            } else {
               return SlotFill.clientFill(menu, this.sources, this.crafting, this.output, stacks, destination);
            }
         }
      }
   }
}
