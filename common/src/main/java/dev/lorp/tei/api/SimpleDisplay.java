package dev.lorp.tei.api;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jetbrains.annotations.Nullable;

public class SimpleDisplay implements TeiDisplay {
   @Nullable
   private final ResourceLocation id;
   private final TeiCategory category;
   private final List<TeiSlot> slots;
   private final List<SimpleDisplay.Decorator> decorators;
   private final List<SimpleDisplay.TooltipArea> tooltips;
   private final int width;
   private final int height;
   @Nullable
   private final SimpleDisplay.Background background;
   @Nullable
   private final SimpleDisplay.Overlay overlay;
   @Nullable
   private volatile List<TeiSlot> placed;
   private volatile int placedVersion = -1;
   private final boolean menuOwned;
   private final boolean treeUsable;
   @Nullable
   private final List<String> rowKeys;

   protected SimpleDisplay(SimpleDisplay.Builder b) {
      this.width = b.width;
      this.background = b.background;
      this.overlay = b.overlay;
      this.height = b.height;
      this.id = b.id;
      this.category = b.category;
      this.slots = List.copyOf(b.slots);
      this.decorators = List.copyOf(b.decorators);
      this.tooltips = List.copyOf(b.tooltips);
      this.menuOwned = b.menuOwned;
      this.treeUsable = b.treeUsable;
      this.rowKeys = splits(this.slots, b.rowKeys) ? b.rowKeys : null;
   }

   private static boolean splits(List<TeiSlot> slots, List<String> keys) {
      boolean any = keys.size() == 1;
      for (TeiSlot s : slots) {
         if (s.stacks().size() > 1) {
            if (s.stacks().size() != keys.size()) {
               return false;
            }

            any = true;
         }
      }

      return any;
   }

   public static SimpleDisplay.Builder builder(TeiCategory category, @Nullable ResourceLocation id) {
      return new SimpleDisplay.Builder(category, id);
   }

   @Override
   public boolean hasRows() {
      return this.rowKeys != null && this.id != null;
   }

   @Nullable
   @Override
   public TeiDisplay row(String key) {
      int i = this.hasRows() ? this.rowKeys.indexOf(key) : -1;
      return i < 0 ? null : this.row(i);
   }

   private TeiDisplay row(int i) {
      SimpleDisplay.Builder b = new SimpleDisplay.Builder(this.category, this.id.withSuffix("/" + this.rowKeys.get(i)));
      for (TeiSlot s : this.slots) {
         b.slots.add(
            s.stacks().size() > 1
               ? new TeiSlot(s.x(), s.y(), List.of(s.stacks().get(i)), s.role(), s.large(), s.amount(), s.note(), s.drawBack())
               : s
         );
      }

      b.decorators.addAll(this.decorators);
      b.tooltips.addAll(this.tooltips);
      b.width = this.width;
      b.height = this.height;
      b.background = this.background;
      b.overlay = this.overlay;
      b.menuOwned = this.menuOwned;
      b.treeUsable = this.usableForRecipeTree();
      return b.build();
   }

   @Override
   public List<TeiDisplay> rowsFor(ItemStack stack, boolean uses) {
      if (!this.hasRows()) {
         return List.of(this);
      }

      boolean found = false;
      List<ItemStack> choices = null;
      for (TeiSlot s : this.slots) {
         if (uses == (s.role() != TeiSlot.Role.OUTPUT) && s.stacks().stream().anyMatch(st -> st.is(stack.getItem()))) {
            found = true;
            if (uses && !EnchantmentHelper.getEnchantmentsForCrafting(s.stacks().getFirst()).isEmpty()) {
               choices = s.stacks();
            }
         }
      }

      var enchantments = EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet();
      if (!found || choices != null && enchantments.isEmpty()) {
         return List.of(this);
      }

      List<TeiDisplay> out = new ArrayList<>();
      for (int i = 0; i < this.rowKeys.size(); i++) {
         if (choices == null || EnchantmentHelper.getEnchantmentsForCrafting(choices.get(i)).keySet().stream().anyMatch(enchantments::contains)) {
            out.add(this.row(i));
         }
      }

      return out;
   }

   @Nullable
   @Override
   public ResourceLocation id() {
      return this.id;
   }

   @Override
   public TeiCategory category() {
      return this.category;
   }

   @Override
   public List<TeiSlot> slots() {
      TeiMenus.Menu m = this.menuOwned ? null : TeiMenus.get(this.category.id());
      if (m == null) {
         return this.slots;
      }

      int v = TeiMenus.version();
      List<TeiSlot> placed = this.placed;
      if (placed == null || this.placedVersion != v) {
         placed = TeiMenus.place(m, this.slots);
         this.placed = placed;
         this.placedVersion = v;
      }

      return placed;
   }

   @Override
   public int width() {
      return this.width > 0 ? this.width : this.category.width();
   }

   @Override
   public int height() {
      return this.height > 0 ? this.height : this.category.height();
   }

   @Override
   public void renderOverlay(GuiGraphics graphics, Font font, int x, int y) {
      if (this.overlay != null) {
         this.overlay.render(graphics, font, x, y);
      }
   }

   @Override
   public void renderBackground(GuiGraphics graphics, int x, int y) {
      if (this.background != null) {
         this.background.render(graphics, x, y);
      }
   }

   @Override
   public void render(GuiGraphics graphics, Font font, int x, int y, int mouseX, int mouseY, long tick) {
      TeiMenus.Menu m = this.menuOwned ? null : TeiMenus.get(this.category.id());
      if (m == null || !m.replaceDecorations()) {
         for (SimpleDisplay.Decorator d : this.decorators) {
            d.render(graphics, font, x, y, mouseX, mouseY, tick);
         }
      }
   }

   public boolean menuOwned() {
      return this.menuOwned;
   }

   @Override
   public boolean usableForRecipeTree() {
      return this.treeUsable;
   }

   @Override
   public List<Component> tooltip(int relX, int relY) {
      for (SimpleDisplay.TooltipArea a : this.tooltips) {
         if (relX >= a.x && relX < a.x + a.w && relY >= a.y && relY < a.y + a.h) {
            return a.shiftLines != null && net.minecraft.client.gui.screens.Screen.hasShiftDown() ? a.shiftLines : a.lines;
         }
      }

      return List.of();
   }

   @FunctionalInterface
   public interface Background {
      void render(GuiGraphics var1, int var2, int var3);
   }

   public static final class Builder {
      private final TeiCategory category;
      @Nullable
      private final ResourceLocation id;
      private final List<TeiSlot> slots = new ArrayList<>();
      private final List<SimpleDisplay.Decorator> decorators = new ArrayList<>();
      private final List<SimpleDisplay.TooltipArea> tooltips = new ArrayList<>();
      private int width = -1;
      private int height = -1;
      private boolean menuOwned;
      private boolean treeUsable = true;
      private List<String> rowKeys = List.of();
      @Nullable
      private SimpleDisplay.Background background;
      @Nullable
      private SimpleDisplay.Overlay overlay;

      private Builder(TeiCategory category, @Nullable ResourceLocation id) {
         this.category = category;
         this.id = id;
      }

      public SimpleDisplay.Builder slot(TeiSlot slot) {
         this.slots.add(slot);
         return this;
      }

      public SimpleDisplay.Builder decorate(SimpleDisplay.Decorator decorator) {
         this.decorators.add(decorator);
         return this;
      }

      public SimpleDisplay.Builder tooltip(int x, int y, int w, int h, List<Component> lines, List<Component> shiftLines) {
         this.tooltips.add(new SimpleDisplay.TooltipArea(x, y, w, h, List.copyOf(lines), List.copyOf(shiftLines)));
         return this;
      }

      public SimpleDisplay.Builder tooltip(int x, int y, int w, int h, List<Component> lines) {
         this.tooltips.add(new SimpleDisplay.TooltipArea(x, y, w, h, List.copyOf(lines), null));
         return this;
      }

      public SimpleDisplay.Builder overlay(SimpleDisplay.Overlay overlay) {
         this.overlay = overlay;
         return this;
      }

      public SimpleDisplay.Builder background(SimpleDisplay.Background background) {
         this.background = background;
         return this;
      }

      public SimpleDisplay.Builder size(int width, int height) {
         this.width = width;
         this.height = height;
         return this;
      }

      public SimpleDisplay.Builder recipeTree(boolean usable) {
         this.treeUsable = usable;
         return this;
      }

      public SimpleDisplay.Builder rows(List<String> keys) {
         this.rowKeys = List.copyOf(keys);
         return this;
      }

      public SimpleDisplay.Builder menuOwned() {
         this.menuOwned = true;
         return this;
      }

      public SimpleDisplay build() {
         return new SimpleDisplay(this);
      }
   }

   @FunctionalInterface
   public interface Decorator {
      void render(GuiGraphics var1, Font var2, int var3, int var4, int var5, int var6, long var7);
   }

   @FunctionalInterface
   public interface Overlay {
      void render(GuiGraphics var1, Font var2, int var3, int var4);
   }

   public static record TooltipArea(int x, int y, int w, int h, List<Component> lines, @org.jetbrains.annotations.Nullable List<Component> shiftLines) {
   }
}
