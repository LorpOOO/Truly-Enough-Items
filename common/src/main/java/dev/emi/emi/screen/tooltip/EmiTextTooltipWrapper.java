package dev.emi.emi.screen.tooltip;

import dev.emi.emi.api.stack.EmiIngredient;
import java.lang.reflect.Field;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.util.FormattedCharSequence;

public class EmiTextTooltipWrapper extends ClientTextTooltip {
   private static Field textField;
   public EmiIngredient stack;

   public EmiTextTooltipWrapper(EmiIngredient stack, FormattedCharSequence text) {
      super(text);
      this.stack = stack;
   }

   public EmiTextTooltipWrapper(EmiIngredient stack, ClientTextTooltip original) {
      super(textOf(original));
      this.stack = stack;
   }

   public static FormattedCharSequence textOf(ClientTextTooltip tooltip) {
      try {
         if (textField == null) {
            for (Field f : ClientTextTooltip.class.getDeclaredFields()) {
               if (f.getType() == FormattedCharSequence.class) {
                  f.setAccessible(true);
                  textField = f;
                  break;
               }
            }
         }

         if (textField != null) {
            return (FormattedCharSequence)textField.get(tooltip);
         }
      } catch (Throwable var5) {
      }

      return FormattedCharSequence.EMPTY;
   }
}
