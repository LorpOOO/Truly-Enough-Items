package dev.lorp.tei.mixin;

import dev.lorp.tei.core.IndexManager;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the "Loading terrain" screen up while TEI builds the first recipe index of a world just joined, so that
 * work (plugin registration runs on the render thread) happens here instead of stuttering the first seconds of
 * play.
 */
@Mixin(ReceivingLevelScreen.class)
public abstract class ReceivingLevelScreenMixin extends Screen {
   protected ReceivingLevelScreenMixin(Component title) {
      super(title);
   }

   @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
   private void tei$waitForRecipes(CallbackInfo ci) {
      if (IndexManager.holdJoinScreen()) {
         ci.cancel();
      }
   }

}
