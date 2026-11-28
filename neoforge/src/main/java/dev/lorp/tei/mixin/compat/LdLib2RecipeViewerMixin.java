package dev.lorp.tei.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"com.lowdragmc.lowdraglib2.LDLib2"},
   remap = false
)
public abstract class LdLib2RecipeViewerMixin {
   @Inject(
      method = {"isJeiLoaded()Z"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0,
      remap = false
   )
   private static void tei$jeiLoaded(CallbackInfoReturnable<Boolean> cir) {
      cir.setReturnValue(true);
   }
}
