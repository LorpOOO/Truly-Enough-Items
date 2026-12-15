package dev.lorp.tei.plugin.external;

import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.registry.EmiRecipeFiller;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.transfer.Transfer;
import dev.lorp.tei.client.transfer.TransferHandler;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

public final class WidgetTransfer implements TransferHandler {
   private static Field textField;

   @Override
   public boolean alwaysShows(TeiDisplay display) {
      if (!(display instanceof WidgetDisplay ed)) {
         return false;
      } else {
         EmiRecipe r = ed.emiRecipe();

         for (List<EmiRecipeHandler<?>> list : EmiRecipeFiller.handlers.values()) {
            for (EmiRecipeHandler h : list) {
               try {
                  if (h.supportsRecipe(r) && h.alwaysDisplaySupport(r)) {
                     return true;
                  }
               } catch (Throwable var9) {
               }
            }
         }

         return false;
      }
   }

   @Nullable
   @Override
   public Transfer find(AbstractContainerScreen<?> screen, TeiDisplay display) {
      if (display instanceof WidgetDisplay ed) {
         EmiRecipe recipe = ed.emiRecipe();
         EmiRecipeHandler handler = EmiRecipeFiller.getFirstValidHandler(recipe, screen);
         if (handler != null) {
            return new WidgetTransfer.Bound(screen, display, recipe, handler);
         }
      }

      return asGrid(screen, display);
   }

   /**
    * A crafting recipe no EMI handler took as it is, offered again as a plain 3x3 crafting recipe. Mod grids that only
    * an EMI handler can fill (Sophisticated Storage's crafting upgrade) accept crafting recipes EMI would put in a tree,
    * and turned down Sophisticated's own barrel and chest recipes, which it marks as not for trees. Screens with a real
    * crafting grid are left to GridTransfer.
    */
   @Nullable
   private static Transfer asGrid(AbstractContainerScreen<?> screen, TeiDisplay display) {
      if (display.category() != dev.lorp.tei.plugin.vanilla.VanillaPlugin.CRAFTING || !display.usableForRecipeTree()) {
         return null;
      }

      for (net.minecraft.world.inventory.Slot s : screen.getMenu().slots) {
         if (s.container instanceof net.minecraft.world.inventory.CraftingContainer) {
            return null;
         }
      }

      EmiRecipe grid = gridRecipe(display);
      if (grid == null) {
         return null;
      }

      EmiRecipeHandler handler = EmiRecipeFiller.getFirstValidHandler(grid, screen);
      return handler == null ? null : new WidgetTransfer.Bound(screen, display, grid, handler);
   }

   /** The shown recipe as EMI's crafting recipe: inputs at their grid cells (empty cells kept), the first output. */
   @Nullable
   private static EmiRecipe gridRecipe(TeiDisplay display) {
      List<dev.emi.emi.api.stack.EmiIngredient> cells = new ArrayList<>();
      for (int i = 0; i < 9; i++) {
         cells.add(dev.emi.emi.api.stack.EmiStack.EMPTY);
      }

      net.minecraft.world.item.ItemStack output = net.minecraft.world.item.ItemStack.EMPTY;
      boolean any = false;
      for (dev.lorp.tei.api.TeiSlot s : display.slots()) {
         List<net.minecraft.world.item.ItemStack> stacks = s.stacks().stream().filter(st -> !st.isEmpty()).toList();
         if (stacks.isEmpty()) {
            continue;
         }

         if (s.role() == dev.lorp.tei.api.TeiSlot.Role.OUTPUT) {
            if (output.isEmpty()) {
               output = stacks.getFirst();
            }
         } else if (s.role() == dev.lorp.tei.api.TeiSlot.Role.INPUT) {
            int col = s.x() / 18;
            int row = s.y() / 18;
            if (s.x() % 18 != 0 || s.y() % 18 != 0 || col > 2 || row > 2) {
               return null;
            }

            cells.set(row * 3 + col, dev.emi.emi.api.stack.EmiIngredient.of(stacks.stream().map(dev.emi.emi.api.stack.EmiStack::of).toList()));
            any = true;
         }
      }

      if (!any || output.isEmpty()) {
         return null;
      }

      // The game recipe's id where there is one: handlers that craft on the server look the recipe up by it.
      net.minecraft.resources.ResourceLocation id = null;
      try {
         net.minecraft.world.item.crafting.RecipeHolder<?> backing = display.backingRecipe();
         id = backing != null ? backing.id() : display.id();
      } catch (Throwable ignored) {
         id = display.id();
      }

      return new dev.emi.emi.api.recipe.EmiCraftingRecipe(cells, dev.emi.emi.api.stack.EmiStack.of(output), id, false);
   }

   static List<Component> convert(List<ClientTooltipComponent> list) {
      List<Component> out = new ArrayList<>();
      if (list == null) {
         return out;
      } else {
         for (ClientTooltipComponent c : list) {
            if (c instanceof ClientTextTooltip) {
               ClientTextTooltip t = (ClientTextTooltip)c;

               try {
                  if (textField == null) {
                     for (Field f : ClientTextTooltip.class.getDeclaredFields()) {
                        if (f.getType() == FormattedCharSequence.class) {
                           f.setAccessible(true);
                           textField = f;
                        }
                     }
                  }

                  out.add(toComponent((FormattedCharSequence)textField.get(t)));
               } catch (Throwable var9) {
               }
            }
         }

         return out;
      }
   }

   static Component toComponent(FormattedCharSequence seq) {
      MutableComponent out = Component.empty();
      StringBuilder sb = new StringBuilder();
      Style[] style = new Style[]{null};
      seq.accept((i, s, cp) -> {
         if (style[0] != null && !s.equals(style[0])) {
            out.append(Component.literal(sb.toString()).withStyle(style[0]));
            sb.setLength(0);
         }

         style[0] = s;
         sb.appendCodePoint(cp);
         return true;
      });
      if (!sb.isEmpty()) {
         out.append(Component.literal(sb.toString()).withStyle(style[0]));
      }

      return out;
   }

   private static final class Bound implements Transfer {
      final AbstractContainerScreen screen;
      final TeiDisplay display;
      final EmiRecipe recipe;
      final EmiRecipeHandler handler;
      EmiCraftContext context;
      boolean can;
      List<Component> tooltip = List.of();

      Bound(AbstractContainerScreen<?> screen, TeiDisplay display, EmiRecipe recipe, EmiRecipeHandler handler) {
         this.screen = screen;
         this.display = display;
         this.recipe = recipe;
         this.handler = handler;

         try {
            EmiPlayerInventory inv = handler.getInventory(screen);
            this.context = new EmiCraftContext(screen, inv, EmiCraftContext.Type.FILL_BUTTON);
            boolean applicable = handler.supportsRecipe(recipe);
            this.can = applicable && handler.canCraft(recipe, this.context);
            if (applicable) {
               this.tooltip = WidgetTransfer.convert(handler.getTooltip(recipe, this.context));
            } else {
               this.tooltip = List.of(Component.translatableWithFallback("emi.inapplicable", "Current workstation does not support recipe"));
            }
         } catch (Throwable var7) {
            this.can = false;
            this.tooltip = List.of(Component.translatableWithFallback("emi.error.recipe.initialize", "Error Initializing"));
         }
      }

      @Override
      public boolean canCraft() {
         return this.can;
      }

      @Override
      public List<Component> tooltip() {
         return this.tooltip;
      }

      @Override
      public void renderFeedback(GuiGraphics g, int x, int y, int mx, int my) {
         if (this.context != null) {
            g.pose().pushPose();
            g.pose().translate((float)x, (float)y, 0.0F);

            try {
               // A recipe offered as a plain grid has no EMI widgets of its own to mark.
               this.handler.render(this.recipe, this.context, this.display instanceof WidgetDisplay ed ? ed.emiWidgets() : List.of(), g);
            } finally {
               g.pose().popPose();
            }
         }
      }

      @Override
      public boolean craft(int amount, Transfer.Destination destination) {
         EmiCraftContext.Destination d = switch (destination) {
            case NONE -> EmiCraftContext.Destination.NONE;
            case CURSOR -> EmiCraftContext.Destination.CURSOR;
            case INVENTORY -> EmiCraftContext.Destination.INVENTORY;
         };
         this.clearInputs();
         return EmiRecipeFiller.performFill(this.recipe, this.screen, EmiCraftContext.Type.FILL_BUTTON, d, amount);
      }

      /**
       * Empties the recipe's input slots into the inventory first, as EMI's own grid fill does: handlers that move items
       * themselves (Modern Industrialization's machines) only add to what is already there, so a machine kept the
       * previous recipe's items next to the new ones.
       */
      private void clearInputs() {
         WidgetTransfer.prepareFill(this.screen, this.recipe, this.handler);
      }

      /**
       * Modern Industrialization keeps the previous recipe's slot locks (it only adds locks for the new one): unlock
       * them all first, as its own lock button does; its handler locks the new recipe's slots right after.
       */
      static void unlockModernIndustrialization(EmiRecipeHandler<?> handler, net.minecraft.world.inventory.AbstractContainerMenu menu) {
         if (!handler.getClass().getName().startsWith("aztech.modern_industrialization.")) {
            return;
         }

         try {
            Class<?> packet = Class.forName("aztech.modern_industrialization.network.machines.LockAllPacket");
            Object p = packet.getConstructor(int.class, boolean.class).newInstance(menu.containerId, false);
            packet.getMethod("sendToServer").invoke(p);
         } catch (Throwable t) {
            dev.lorp.tei.TrulyEnoughItems.LOGGER.debug("[TEI] Could not unlock Modern Industrialization slots: {}", t.toString());
         }
      }

      @Override
      public long batches() {
         if (this.context != null && this.handler instanceof StandardRecipeHandler) {
            EmiPlayerInventory inv = this.context.getInventory();
            if (!inv.canCraft(this.recipe)) {
               return 0L;
            } else {
               long lo = 1L;

               long hi;
               for (hi = 2L; hi < 1048576L && inv.canCraft(this.recipe, hi); hi *= 2L) {
                  lo = hi;
               }

               while (hi - lo > 1L) {
                  long mid = (lo + hi) / 2L;
                  if (inv.canCraft(this.recipe, mid)) {
                     lo = mid;
                  } else {
                     hi = mid;
                  }
               }

               return lo;
            }
         } else {
            return -1L;
         }
      }
   }

   /**
    * Before a "+" fill: empty the recipe's input slots into the inventory, as EMI's own grid fill does. Handlers that
    * move items themselves (Modern Industrialization's machines) only add to what is already there, so a machine kept
    * the previous recipe's items (and slot locks) next to the new ones. Uses the screen's EMI standard handler for the
    * input slots; without one nothing is touched. Also used for JEI transfers into the same screens.
    */
   public static void prepareFill(AbstractContainerScreen<?> screen, @Nullable EmiRecipe recipe, @Nullable EmiRecipeHandler<?> handler) {
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      net.minecraft.world.inventory.AbstractContainerMenu menu = screen.getMenu();
      if (mc.gameMode == null || mc.player == null || !menu.getCarried().isEmpty()) {
         return;
      }

      StandardRecipeHandler std = handler instanceof StandardRecipeHandler h ? h : null;
      if (std == null) {
         for (Object h : EmiRecipeFiller.getAllHandlers((AbstractContainerScreen)screen)) {
            if (h instanceof StandardRecipeHandler sh) {
               std = sh;
               break;
            }
         }
      }

      if (std == null) {
         return;
      }

      List<net.minecraft.world.inventory.Slot> slots;
      try {
         slots = recipe != null ? std.getCraftingSlots(recipe, menu) : std.getCraftingSlots(menu);
      } catch (Throwable t) {
         return;
      }

      if (slots == null) {
         return;
      }

      Bound.unlockModernIndustrialization(std, menu);

      for (net.minecraft.world.inventory.Slot slot : slots) {
         if (slot != null && slot.hasItem() && slot.mayPickup(mc.player)) {
            mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
         }
      }
   }
}
