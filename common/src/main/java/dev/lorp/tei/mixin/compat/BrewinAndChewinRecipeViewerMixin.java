package dev.lorp.tei.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"umpaz.brewinandchewin.neoforge.platform.BnCPlatformHelperNeoForge"},
   remap = false
)
public abstract class BrewinAndChewinRecipeViewerMixin {
   @Inject(
      method = {"isModLoaded(Ljava/lang/String;)Z"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0,
      remap = false
   )
   private void tei$recipeViewerLoaded(String modId, CallbackInfoReturnable<Boolean> cir) {
      if ("jei".equals(modId) || "emi".equals(modId)) {
         cir.setReturnValue(true);
      }
   }
}
