package dev.lorp.tei.mixin.compat;

import dev.lorp.tei.platform.Services;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"com.glodblock.github.glodium.util.GlodUtil"},
   remap = false
)
public abstract class GlodiumAe2JeiMixin {
   @Inject(
      method = {"checkMod(Ljava/lang/String;)Z"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0,
      remap = false
   )
   private static void tei$ae2JeiIntegration(String modId, CallbackInfoReturnable<Boolean> cir) {
      if ("ae2jeiintegration".equals(modId) && Services.PLATFORM.isModLoaded("ae2")) {
         cir.setReturnValue(true);
      }

      if ("emi".equals(modId) || "jei".equals(modId)) {
         cir.setReturnValue(true);
      }
   }
}
