package dev.lorp.tei.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.lorp.tei.client.TeiClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** NeoForge's ScreenEvent.MouseDragged.Pre: Fabric API has no drag event, so the screen's drag call is gated here. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
   @Shadow
   @Final
   private Minecraft minecraft;
   @Shadow
   private double xpos;
   @Shadow
   private double ypos;

   @WrapWithCondition(
      method = "handleAccumulatedMovement",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;wrapScreenError(Ljava/lang/Runnable;Ljava/lang/String;Ljava/lang/String;)V", ordinal = 1)
   )
   private boolean tei$onMouseDrag(Runnable action, String name, String screenClass) {
      Screen screen = this.minecraft.screen;
      if (screen == null) {
         return true;
      }

      double x = this.xpos * this.minecraft.getWindow().getGuiScaledWidth() / this.minecraft.getWindow().getScreenWidth();
      double y = this.ypos * this.minecraft.getWindow().getGuiScaledHeight() / this.minecraft.getWindow().getScreenHeight();
      return !TeiClient.onMouseDrag(screen, x, y);
   }
}
