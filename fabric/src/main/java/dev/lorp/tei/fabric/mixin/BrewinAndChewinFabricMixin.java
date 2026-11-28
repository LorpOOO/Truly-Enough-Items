package dev.lorp.tei.fabric.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fabric twin of BrewinAndChewinRecipeViewerMixin: Brewin' and Chewin' only shows its recipes when a viewer is loaded. */
@Pseudo
@Mixin(targets = "umpaz.brewinandchewin.fabric.platform.BnCPlatformHelperFabric", remap = false)
public abstract class BrewinAndChewinFabricMixin {
   @Inject(method = "isModLoaded(Ljava/lang/String;)Z", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
   private void tei$recipeViewerLoaded(String modId, CallbackInfoReturnable<Boolean> cir) {
      if ("jei".equals(modId) || "emi".equals(modId)) {
         cir.setReturnValue(true);
      }
   }
}
