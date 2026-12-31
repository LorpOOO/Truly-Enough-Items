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

   @org.jetbrains.annotations.Nullable
   default net.minecraft.world.item.crafting.RecipeHolder<?> backingRecipe() {
      return null;
   }

   default TeiDisplay forLookup(net.minecraft.world.item.ItemStack stack, boolean uses) {
      return this;
   }

   default List<TeiDisplay> rowsFor(net.minecraft.world.item.ItemStack stack, boolean uses) {
      return List.of(this);
   }

   default boolean hasRows() {
      return false;
   }

   @Nullable
   default TeiDisplay row(String key) {
      return null;
   }

   @Nullable
   default TeiDisplay withoutHiddenItems() {
      return this;
   }

   default List<TeiSlot> renderSlots() {
      return this.slots();
   }

   default boolean drawsSlotItself(TeiSlot slot) {
      return false;
   }

   default boolean takesMouse(double relX, double relY) {
      return false;
   }

   default boolean mouseClicked(double relX, double relY, int button) {
      return false;
   }

   default void mouseDragged(double relX, double relY, int button, double dx, double dy) {
   }

   default void mouseReleased(double relX, double relY, int button) {
   }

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

   default int[] bounds() {
      return new int[]{0, 0, this.width(), this.height()};
   }

   @Nullable
   default String amountLabel(TeiSlot slot, net.minecraft.world.item.ItemStack shown) {
      return null;
   }

   default long ingredientAmount(TeiSlot slot, net.minecraft.world.item.ItemStack shown) {
      return 0L;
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

   @Nullable
   default TeiSlot fluidSlotAt(int relX, int relY) {
      return null;
   }

   /**
    * An item under the mouse that the display draws itself, outside {@link #renderSlots()} (a mod's own slot renderer, e.g.
    * Create's scaled mechanical crafting grid): the slot it belongs to and the stack shown there now. It makes R/U, clicks
    * and bookmarks work on that item like on a normal slot.
    */
   @Nullable
   default TeiDisplay.DrawnItem drawnItemAt(int relX, int relY) {
      return null;
   }

   record DrawnItem(TeiSlot slot, net.minecraft.world.item.ItemStack stack) {
   }

   default List<List<TeiFluidStack>> fluidInputs() {
      return List.of();
   }

   default boolean catalystMark(TeiSlot slot) {
      return slot.role() == TeiSlot.Role.CATALYST;
   }

   default boolean showsRemainders() {
      return this.category().id().getPath().endsWith("crafting");
   }

   default boolean usableForRecipeTree() {
      return true;
   }
}
