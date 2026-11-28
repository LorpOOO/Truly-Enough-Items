package dev.lorp.tei.plugin.emi;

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

public final class EmiTransfer implements TransferHandler {
   private static Field textField;

   @Override
   public boolean alwaysShows(TeiDisplay display) {
      if (!(display instanceof EmiDisplay ed)) {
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
      if (display instanceof EmiDisplay ed) {
         EmiRecipe recipe = ed.emiRecipe();
         EmiRecipeHandler handler = EmiRecipeFiller.getFirstValidHandler(recipe, screen);
         return handler == null ? null : new EmiTransfer.Bound(screen, ed, recipe, handler);
      } else {
         return null;
      }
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
      final EmiDisplay display;
      final EmiRecipe recipe;
      final EmiRecipeHandler handler;
      EmiCraftContext context;
      boolean can;
      List<Component> tooltip = List.of();

      Bound(AbstractContainerScreen<?> screen, EmiDisplay display, EmiRecipe recipe, EmiRecipeHandler handler) {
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
               this.tooltip = EmiTransfer.convert(handler.getTooltip(recipe, this.context));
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
               this.handler.render(this.recipe, this.context, this.display.emiWidgets(), g);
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
         return EmiRecipeFiller.performFill(this.recipe, this.screen, EmiCraftContext.Type.FILL_BUTTON, d, amount);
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
}
