package dev.lorp.tei.mixin.compat;

import dev.lorp.tei.platform.Services;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(
   targets = {"snownee.jade.util.ClientProxy"},
   remap = false
)
public abstract class JadeRecipeViewerMixin {
   @Redirect(
      method = {"<clinit>"},
      require = 0,
      remap = false,
      at = @At(
         value = "INVOKE",
         target = "Lsnownee/jade/util/CommonProxy;isModLoaded(Ljava/lang/String;)Z",
         remap = false
      )
   )
   private static boolean tei$jeiLoaded(String modId) {
      if ("jei".equals(modId)) {
         return true;
      } else {
         try {
            return Services.PLATFORM.isModLoaded(modId);
         } catch (Throwable var2) {
            return false;
         }
      }
   }
}
