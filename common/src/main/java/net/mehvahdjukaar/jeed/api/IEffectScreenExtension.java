package net.mehvahdjukaar.jeed.api;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.effect.MobEffectInstance;
import org.jetbrains.annotations.Nullable;

@FunctionalInterface
public interface IEffectScreenExtension<T extends Screen> {
   IEffectScreenExtension<?> NO_OP = (screen, mouseX, mouseY, reason) -> null;

   @Nullable
   MobEffectInstance getEffectAtPosition(T var1, double var2, double var4, IEffectScreenExtension.CallReason var6);

   default boolean showDurationOnTooltip() {
      return false;
   }

   public static enum CallReason {
      TOOLTIP,
      RECIPE_KEY,
      MOUSE_CLICKED;

      public boolean isForRender() {
         return this == TOOLTIP;
      }
   }
}
