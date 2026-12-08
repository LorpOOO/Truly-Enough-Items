package dev.lorp.tei.api;

import dev.lorp.tei.fluid.TeiFluidStack;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jetbrains.annotations.Nullable;

public interface TeiDisplay {
   Pattern PERCENT = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*%");

   @Nullable
   ResourceLocation id();

   TeiCategory category();

   List<TeiSlot> slots();

   /**
    * The game recipe behind this display when there is one (an EMI recipe's backing recipe, a JEI recipe that is a
    * RecipeHolder). Filling a crafting grid uses it instead of the shown slots, which can be generated or cycling.
    */
   @org.jetbrains.annotations.Nullable
   default net.minecraft.world.item.crafting.RecipeHolder<?> backingRecipe() {
      return null;
   }

   default List<TeiSlot> renderSlots() {
      return this.slots();
   }

   default boolean drawsSlotItself(TeiSlot slot) {
      return false;
   }

   default boolean mouseClicked(double relX, double relY, int button) {
      return false;
   }

   default void mouseDragged(double relX, double relY, int button, double dx, double dy) {
   }

   /** The button pressed over this display (after mouseClicked returned true) was released. */
   default void mouseReleased(double relX, double relY, int button) {
   }

   /** A key pressed while this display is on the shown page; true when the display used it. */
   default boolean keyPressed(int key, int scan, int mods) {
      return false;
   }

   default boolean mouseScrolled(double relX, double relY, double delta) {
      return false;
   }

   default int width() {
      return this.category().width();
   }

   default int height() {
      return this.category().height();
   }

   /** Visible area {x, y, w, h} relative to the display origin, when the art doesn't match width()/height(). */
   default int[] bounds() {
      return new int[]{0, 0, this.width(), this.height()};
   }

   /** Count text drawn on a slot's shown stack instead of its own count (e.g. a range "1-4"); null = default. */
   @Nullable
   default String amountLabel(TeiSlot slot, net.minecraft.world.item.ItemStack shown) {
      return null;
   }

   default int overflowRight() {
      return 3;
   }

   default void renderBackground(GuiGraphics graphics, int x, int y) {
   }

   default void renderOverlay(GuiGraphics graphics, Font font, int x, int y) {
   }

   default void render(GuiGraphics graphics, Font font, int x, int y, int mouseX, int mouseY, long tick) {
   }

   default List<Component> slotTooltip(TeiSlot slot) {
      return List.of();
   }

   default float chance(TeiSlot slot) {
      if (slot.role() != TeiSlot.Role.OUTPUT) {
         return 1.0F;
      } else {
         for (Component line : this.slotTooltip(slot)) {
            Matcher m = PERCENT.matcher(line.getString());

            while (m.find()) {
               try {
                  float p = Float.parseFloat(m.group(1).replace(',', '.'));
                  if (p > 0.0F && p < 100.0F) {
                     return p / 100.0F;
                  }
               } catch (NumberFormatException var6) {
               }
            }
         }

         return 1.0F;
      }
   }

   default Optional<TooltipComponent> tooltipImage(int relX, int relY) {
      return Optional.empty();
   }

   default List<Component> tooltip(int relX, int relY) {
      return List.of();
   }

   @Nullable
   default List<TeiFluidStack> fluidsAt(int relX, int relY) {
      return null;
   }

   /**
    * A fluid slot the display draws itself (so it has no hoverable stack in {@link #slots()}), as a slot whose stacks are
    * the fluid carriers. Lets the recipe screen open recipes/uses for it without changing how it is drawn.
    */
   @Nullable
   default TeiSlot fluidSlotAt(int relX, int relY) {
      return null;
   }

   default List<List<TeiFluidStack>> fluidInputs() {
      return List.of();
   }

   /**
    * Whether a slot gets the "not consumed" corner mark. By default every catalyst does; adapters narrow it to what
    * the source viewer itself marks (JEI render-only slots, EMI slots not flagged as catalysts).
    */
   default boolean catalystMark(TeiSlot slot) {
      return slot.role() == TeiSlot.Role.CATALYST;
   }

   /**
    * Whether input slots show the crafting-remainder mark. Crafting remainders only apply in crafting grids, so a
    * tool that stays in the grid is still consumed by a machine recipe; like EMI, only crafting categories show it.
    */
   default boolean showsRemainders() {
      return this.category().id().getPath().endsWith("crafting");
   }

   default boolean usableForRecipeTree() {
      return true;
   }
}
