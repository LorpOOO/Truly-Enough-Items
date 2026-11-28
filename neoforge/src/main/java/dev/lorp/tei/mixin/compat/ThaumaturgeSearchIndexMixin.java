package dev.lorp.tei.mixin.compat;

import dev.lorp.tei.core.IndexManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
   targets = {"com.leclowndu93150.thaumaturge.compat.jei.JeiSearchIndex"},
   remap = false
)
public abstract class ThaumaturgeSearchIndexMixin {
   @Inject(
      method = {"reindex"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0,
      remap = false
   )
   private static void tei$reindex(CallbackInfo ci) {
      try {
         IndexManager.get().search().refreshNames();
      } catch (Throwable var2) {
      }

      ci.cancel();
   }
}
