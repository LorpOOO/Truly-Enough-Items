package dev.lorp.tei.client.transfer;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.gui.TeiDraw;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "IfStatementWithIdenticalBranches", "UnusedReturnValue"
})
public final class FillButton {
   private FillButton() {
   }

   public static boolean shows(TeiDisplay display) {
      if (display.category().id().getPath().contains("world_interaction")) {
         return false;
      } else {
         try {
            return RecipeTransfer.supported(display);
         } catch (Throwable var2) {
            return false;
         }
      }
   }

   @Nullable
   public static List<Component> render(GuiGraphics g, TeiDisplay display, int dx, int dy, int bx, int by, boolean hovered, int mx, int my) {
      Transfer t = RecipeTransfer.find(display);
      boolean can = t != null && t.canCraft();
      int v = !can ? 24 : (hovered ? 12 : 0);
      TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 0, v, 256, 256);
      if (t != null && t.buttonColor() != 0) {
         g.fill(bx + 1, by + 1, bx + 12, by + 12, t.buttonColor());
      }

      if (!hovered) {
         return null;
      } else {
         List<Component> tip = new ArrayList<>();
         if (t == null) {
            tip.add(RecipeTransfer.INAPPLICABLE);
            return tip;
         } else {
            try {
               g.pose().pushPose();
               g.pose().translate(0.0F, 0.0F, 50.0F);
               t.renderFeedback(g, dx, dy, mx, my);
               g.pose().popPose();
            } catch (Throwable var14) {
               g.pose().popPose();
            }

            if (can) {
               tip.add(RecipeTransfer.FILL);
               if (dev.lorp.tei.client.TeiConfig.HELP_LEVEL.get() != dev.lorp.tei.client.TeiConfig.HelpLevel.NONE) {
                  tip.add(Component.translatable("tei.fill.hint_max").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
                  tip.add(Component.translatable("tei.fill.hint_everything").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
               }

            }

            tip.addAll(t.tooltip());
            if (tip.isEmpty()) {
               tip.add(RecipeTransfer.INAPPLICABLE);
            }

            return tip;
         }
      }
   }

   public static boolean click(TeiDisplay display) {
      int amount = Screen.hasShiftDown() ? Integer.MAX_VALUE : 1;
      boolean filled = Screen.hasShiftDown() && Screen.hasControlDown()
         ? SlotFill.withEverything(() -> RecipeTransfer.perform(display, Integer.MAX_VALUE, Transfer.Destination.NONE))
         : RecipeTransfer.perform(display, amount, Transfer.Destination.NONE);
      if (filled) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
         return true;
      } else {
         return false;
      }
   }
}
