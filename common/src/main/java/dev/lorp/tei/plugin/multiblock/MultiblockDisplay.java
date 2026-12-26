package dev.lorp.tei.plugin.multiblock;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.client.gui.TeiDraw;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class MultiblockDisplay implements TeiDisplay {
   private static final int GRAY = 0xA9A9A9;
   private static final int BUTTON = 12;
   private static final int SIDE = 36;
   private static final int HEADER = 22;
   private static final int VARIANT_Y = 20;
   private static final int CELL = 18;
   private static final int COLUMNS = 2;
   private static final int TOOLTIP_WIDTH = 200;
   private static final int CLICK_SLOP = 3;
   private static final int OFFSCREEN = -1000;
   private static boolean showOutlines = true;
   private final TeiCategory category;
   private final ResourceLocation id;
   private final List<MultiblockShape> variants;
   private final List<Component> labels;
   private final List<TeiSlot> allSlots = new ArrayList<>();
   private final List<TeiSlot> slots = new ArrayList<>();
   private final List<Integer> counts = new ArrayList<>();
   private final MultiblockScene[] scenes;
   private List<MultiblockShape.Part> parts = List.of();
   private MultiblockShape shape;
   private boolean outlined;
   @Nullable
   private TeiDisplay.DrawnItem drawn;
   private int variant;
   private int row;
   private int slotRows;
   @Nullable
   private BlockPos hovered;
   private double dragged;

   MultiblockDisplay(List<MultiblockShape> variants, TeiCategory category) {
      MultiblockShape first = variants.getFirst();
      this.category = category;
      this.id = TrulyEnoughItems.id("multiblock/" + first.id().getNamespace() + "/" + first.id().getPath());
      this.variants = List.copyOf(variants);
      this.labels = labels(this.variants);
      this.scenes = new MultiblockScene[this.variants.size()];
      if (!first.controller().isEmpty()) {
         this.allSlots.add(TeiSlot.output(0, 0, List.of(first.controller())));
         this.allSlots.add(TeiSlot.catalyst(OFFSCREEN, OFFSCREEN, List.of(first.controller())));
      }

      Set<List<Object>> seen = new LinkedHashSet<>();
      for (MultiblockShape v : this.variants) {
         for (MultiblockShape.Part p : v.parts()) {
            if (seen.add(p.stacks().stream().<Object>map(st -> List.of(st.getItem(), st.getComponentsPatch())).toList())) {
               this.allSlots.add(TeiSlot.input(OFFSCREEN, OFFSCREEN, p.stacks()));
            }
         }
      }

      this.select(0);
   }

   private static List<Component> labels(List<MultiblockShape> all) {
      List<int[]> sizes = all.stream().map(MultiblockShape::size).toList();
      List<Set<Block>> blocks = all.stream().map(MultiblockDisplay::blocks).toList();
      int[] first = sizes.getFirst();
      boolean sameBase = sizes.stream().allMatch(s -> s[0] == first[0] && s[2] == first[2]);
      boolean sameSize = sameBase && sizes.stream().allMatch(s -> s[1] == first[1]);
      List<Component> out = new ArrayList<>();

      for (int i = 0; i < all.size(); i++) {
         MultiblockShape v = all.get(i);
         int[] size = sizes.get(i);
         Set<Block> own = new LinkedHashSet<>(blocks.get(i));
         for (int j = 0; j < all.size(); j++) {
            if (j != i) {
               own.removeAll(blocks.get(j));
            }
         }

         if (v.label() != null) {
            out.add(v.label());
         } else if (!sameBase) {
            out.add(Component.translatable("tei.multiblock.size", size[0], size[1], size[2]));
         } else if (!sameSize) {
            out.add(Component.translatable("tei.multiblock.height", size[1]));
         } else if (own.size() == 1) {
            out.add(own.iterator().next().getName());
         } else {
            out.add(Component.literal(v.alternative() != null && !v.alternative().isEmpty() ? v.alternative() : "#" + (i + 1)));
         }
      }

      return out;
   }

   private static Set<Block> blocks(MultiblockShape v) {
      Set<Block> out = new LinkedHashSet<>();
      v.cells().values().forEach(c -> c.states().forEach(st -> out.add(st.getBlock())));
      return out;
   }

   private void select(int index) {
      this.variant = Math.floorMod(index, this.variants.size());
      this.shape = this.variants.get(this.variant);
      this.outlined = this.shape.cells().values().stream().anyMatch(c -> c.color() != MultiblockShape.Cell.NO_COLOR);
      this.parts = this.shape.parts();
      this.hovered = null;
      this.row = 0;
      this.layoutParts();
   }

   private MultiblockScene scene() {
      MultiblockScene s = this.scenes[this.variant];
      if (s == null) {
         s = new MultiblockScene(this.shape);
         this.scenes[this.variant] = s;
      }

      return s;
   }

   private int side() {
      return this.width() - SIDE;
   }

   private int sceneWidth() {
      return this.side() - 2;
   }

   private int top() {
      return this.variants.size() > 1 ? VARIANT_Y + BUTTON + 2 : HEADER;
   }

   private int visibleRows() {
      return Math.max(1, (this.height() - HEADER) / CELL);
   }

   private int partRows() {
      return (this.parts.size() + COLUMNS - 1) / COLUMNS;
   }

   private void layoutParts() {
      this.slotRows = this.visibleRows();
      this.row = Mth.clamp(this.row, 0, Math.max(0, this.partRows() - this.slotRows));
      this.slots.clear();
      this.counts.clear();
      if (!this.shape.controller().isEmpty()) {
         this.slots.add(TeiSlot.output(0, 0, List.of(this.shape.controller())));
      }

      for (int i = 0; i < this.slotRows * COLUMNS && this.row * COLUMNS + i < this.parts.size(); i++) {
         MultiblockShape.Part p = this.parts.get(this.row * COLUMNS + i);
         this.slots.add(
            new TeiSlot(this.side() + i % COLUMNS * CELL, HEADER + i / COLUMNS * CELL, p.stacks(), TeiSlot.Role.INPUT, false, 0, null, true)
         );
         this.counts.add(p.count());
      }
   }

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
      return this.allSlots;
   }

   @Override
   public List<TeiSlot> renderSlots() {
      if (this.slotRows != this.visibleRows()) {
         this.layoutParts();
      }

      return this.slots;
   }

   @Override
   public boolean usableForRecipeTree() {
      return false;
   }

   @Override
   public void renderOverlay(GuiGraphics g, Font font, int x, int y) {
      for (int i = 0; i < this.counts.size(); i++) {
         if (this.counts.get(i) > 1) {
            String t = String.valueOf(this.counts.get(i));
            g.pose().pushPose();
            g.pose().translate(x + this.side() + i % COLUMNS * CELL + 17.0F, y + HEADER + i / COLUMNS * CELL + 13.0F, 300.0F);
            g.pose().scale(0.5F, 0.5F, 1.0F);
            g.drawString(font, t, -font.width(t), 0, -1, true);
            g.pose().popPose();
         }
      }

      if (this.partRows() > this.slotRows) {
         int track = this.slotRows * CELL;
         int from = track * this.row / this.partRows();
         int to = track * (this.row + this.slotRows) / this.partRows();
         int bx = x + this.side() - 2;
         g.fill(bx, y + HEADER, bx + 2, y + HEADER + track, 0x55555555);
         g.fill(bx, y + HEADER + from, bx + 2, y + HEADER + to, -1);
      }
   }

   private static boolean in(double x, double y, int left, int top, int width, int height) {
      return x >= left && x < left + width && y >= top && y < top + height;
   }

   private boolean inScene(double x, double y) {
      return in(x, y, 0, this.top(), this.sceneWidth(), this.height() - this.top());
   }

   private int onVariantArrow(double x, double y) {
      if (this.variants.size() < 2) {
         return 0;
      }

      return in(x, y, VARIANT_Y, VARIANT_Y, BUTTON, BUTTON) ? -1 : in(x, y, this.sceneWidth() - BUTTON, VARIANT_Y, BUTTON, BUTTON) ? 1 : 0;
   }

   private boolean onLayerButton(double x, double y) {
      return in(x, y, this.side(), 2, SIDE, 14);
   }

   private boolean hasOutlines() {
      return this.outlined;
   }

   private boolean onOutlineButton(double x, double y) {
      return in(x, y, 3, this.top() + 3, BUTTON, BUTTON) && this.hasOutlines();
   }

   private int infoX() {
      return this.sceneWidth() - BUTTON - 3;
   }

   private boolean onInfo(double x, double y) {
      return !this.shape.description().isEmpty() && in(x, y, this.infoX(), this.top() + 3, BUTTON, BUTTON);
   }

   private boolean onSceneButton(double x, double y) {
      return this.onOutlineButton(x, y) || this.onInfo(x, y);
   }

   @Override
   public void render(GuiGraphics g, Font font, int x, int y, int mx, int my, long tick) {
      int rx = mx - x;
      int ry = my - y;
      int width = this.sceneWidth();
      TeiDraw.fit(g, font, this.shape.title(), x + HEADER, y + 5, width - HEADER - 2);
      if (this.variants.size() > 1) {
         int left = x + VARIANT_Y;
         int right = x + width - BUTTON;
         TeiDraw.button(g, left, y + VARIANT_Y, BUTTON, BUTTON, TeiDraw.ARROW_U, TeiDraw.ARROW_V, this.onVariantArrow(rx, ry) < 0, true);
         TeiDraw.button(g, right, y + VARIANT_Y, BUTTON, BUTTON, TeiDraw.ARROW_U + BUTTON, TeiDraw.ARROW_V, this.onVariantArrow(rx, ry) > 0, true);
         TeiDraw.fitCentered(g, font, this.labels.get(this.variant), (left + right + BUTTON) / 2, y + VARIANT_Y + 2, right - left - BUTTON - 4);
      }

      TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, x + this.side(), y + 2, SIDE, 14, 0, 16, 3, 6);
      Component layer = this.scene().layer() == MultiblockScene.ALL_LAYERS
         ? Component.translatable("tei.multiblock.layer_all")
         : Component.literal(this.scene().layer() + "/" + this.scene().layers());
      TeiDraw.centered(g, font, layer, x + this.side() + SIDE / 2, y + 5, this.onLayerButton(rx, ry) ? 0xFF22FFFF : -1);
      int top = y + this.top();
      int bottom = y + this.height();
      g.fill(x, top, x + width, bottom, 0xFF373737);
      g.fill(x + 1, top + 1, x + width, bottom, -1);
      g.fill(x + 1, top + 1, x + width - 1, bottom - 1, 0xFF8B8B8B);
      this.hovered = this.scene()
         .render(g, x + 1, top + 1, width - 2, bottom - top - 2, mx, my, !this.onSceneButton(rx, ry), showOutlines && this.hasOutlines());
      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 300.0F);
      if (this.hasOutlines()) {
         TeiDraw.button13(g, TeiDraw.BUTTONS, x + 3, top + 3, 72, (showOutlines ? 36 : 0) + (this.onOutlineButton(rx, ry) ? BUTTON : 0), 256, 256);
      }

      if (!this.shape.description().isEmpty()) {
         TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, x + this.infoX(), top + 3, BUTTON, BUTTON, 0, 16, 3, 6);
         TeiDraw.centered(g, font, Component.literal("i"), x + this.infoX() + BUTTON / 2, top + 5, this.onInfo(rx, ry) ? 0xFF22FFFF : -1);
      }

      g.pose().popPose();
   }

   @Nullable
   private MultiblockShape.Cell hoveredCell() {
      return this.hovered == null ? null : this.shape.cells().get(this.hovered);
   }

   private ItemStack hoveredItem() {
      MultiblockShape.Cell c = this.hoveredCell();
      BlockState shown = c == null ? null : this.scene().stateAt(this.hovered);
      if (shown == null || c.items().isEmpty()) {
         return ItemStack.EMPTY;
      }

      return c.items().stream().filter(st -> st.is(shown.getBlock().asItem())).findFirst().orElse(c.items().getFirst());
   }

   @Nullable
   @Override
   public TeiDisplay.DrawnItem drawnItemAt(int x, int y) {
      ItemStack st = this.inScene(x, y) && !this.onSceneButton(x, y) ? this.hoveredItem() : ItemStack.EMPTY;
      if (st.isEmpty()) {
         return null;
      }

      if (this.drawn == null || this.drawn.stack() != st) {
         this.drawn = new TeiDisplay.DrawnItem(TeiSlot.input(OFFSCREEN, OFFSCREEN, List.of(st)), st);
      }

      return this.drawn;
   }

   @Override
   public List<Component> tooltip(int x, int y) {
      if (this.onVariantArrow(x, y) != 0) {
         return List.of(
            this.labels.get(this.variant), Component.translatable("tei.multiblock.variant", this.variant + 1, this.variants.size()).withStyle(ChatFormatting.GRAY)
         );
      } else if (this.onLayerButton(x, y)) {
         return List.of(Component.translatable("tei.multiblock.layer"), Component.translatable("tei.multiblock.layer_hint").withStyle(ChatFormatting.GRAY));
      } else if (this.onOutlineButton(x, y)) {
         return List.of(
            Component.translatable("tei.multiblock.show_hatches"),
            Component.translatable(showOutlines ? "tei.multiblock.show_hatches.on" : "tei.multiblock.show_hatches.off")
               .withStyle(showOutlines ? ChatFormatting.GREEN : ChatFormatting.GRAY)
         );
      } else if (this.onInfo(x, y)) {
         List<Component> lines = new ArrayList<>();
         for (Component c : this.shape.description()) {
            Minecraft.getInstance().font.getSplitter().splitLines(c, TOOLTIP_WIDTH, c.getStyle()).forEach(l -> lines.add(Component.literal(l.getString())));
         }

         return lines;
      } else if (!this.inScene(x, y)) {
         return List.of();
      }

      List<Component> lines = new ArrayList<>();
      MultiblockShape.Cell c = this.hoveredCell();
      BlockState shown = c == null ? null : this.scene().stateAt(this.hovered);
      if (shown != null) {
         lines.add(shown.getBlock().getName());
         if (c.states().size() > 1) {
            lines.add(Component.translatable("tei.recipes.alternatives", c.states().size()).withStyle(ChatFormatting.DARK_GRAY));
         }

         for (Component note : c.notes()) {
            if (lines.stream().noneMatch(l -> l.getString().equals(note.getString()))) {
               lines.add(note);
            }
         }

         if (!c.accepts().isEmpty()) {
            lines.add(Component.translatable("tei.multiblock.accepts").withColor(GRAY));
            c.accepts().forEach(a -> lines.add(Component.literal("- ").withColor(GRAY).append(a)));
         }

         if (!c.items().isEmpty()) {
            lines.add(Component.translatable("tei.multiblock.block_hint").withStyle(ChatFormatting.DARK_GRAY));
         }
      }

      lines.add(Component.translatable("tei.multiblock.view_hint").withStyle(ChatFormatting.DARK_GRAY));
      lines.add(Component.translatable("tei.multiblock.view_hint.more").withStyle(ChatFormatting.DARK_GRAY));
      return lines;
   }

   private static void click() {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   @Override
   public boolean takesMouse(double x, double y) {
      return this.inScene(x, y);
   }

   @Override
   public boolean mouseClicked(double x, double y, int button) {
      this.dragged = Double.MAX_VALUE;
      if (button == 0 && this.onOutlineButton(x, y)) {
         showOutlines = !showOutlines;
         click();
         return true;
      }

      int arrow = this.onVariantArrow(x, y);
      if (arrow != 0) {
         this.select(this.variant + arrow);
         click();
         return true;
      }

      if (this.onLayerButton(x, y)) {
         if (button == 2) {
            this.scene().showAllLayers();
         } else {
            this.scene().changeLayer(button == 0 ? 1 : -1);
         }

         click();
         return true;
      }

      if (!this.inScene(x, y)) {
         return false;
      }

      if (button == 2) {
         this.scene().resetView();
      } else if (!this.onSceneButton(x, y)) {
         this.dragged = 0.0;
      }

      return true;
   }

   @Override
   public void mouseDragged(double x, double y, int button, double dx, double dy) {
      if (this.dragged == Double.MAX_VALUE) {
         return;
      }

      this.dragged += Math.abs(dx) + Math.abs(dy);
      if (button == 1) {
         this.scene().pan(dx, dy);
      } else {
         this.scene().rotate(dx, dy);
      }
   }

   @Override
   public void mouseReleased(double x, double y, int button) {
      boolean clicked = this.dragged < CLICK_SLOP && button < 2;
      this.dragged = Double.MAX_VALUE;
      ItemStack st = clicked && this.inScene(x, y) ? this.hoveredItem() : ItemStack.EMPTY;
      if (!st.isEmpty()) {
         ItemListOverlay.openRecipes(st, button == 1);
      }
   }

   @Override
   public boolean mouseScrolled(double x, double y, double delta) {
      if (this.inScene(x, y)) {
         this.scene().zoom(delta);
         return true;
      } else if (this.partRows() > this.slotRows && in(x, y, this.side() - 2, HEADER, SIDE + 2, this.slotRows * CELL)) {
         this.row -= (int)Math.signum(delta);
         this.layoutParts();
         return true;
      } else {
         return false;
      }
   }
}
