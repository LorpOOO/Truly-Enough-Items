package dev.lorp.tei.mixin.compat;

import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(
   targets = {"com.starion.createjeicompat.CreateJeiCompatMod"},
   remap = false
)
public abstract class CreateJeiCompatMixin {
   @Redirect(
      method = {"<init>"},
      require = 0,
      remap = false,
      at = @At(
         value = "INVOKE",
         target = "Lnet/neoforged/fml/ModList;isLoaded(Ljava/lang/String;)Z",
         remap = false
      )
   )
   private boolean tei$withoutJeiScreens(ModList list, String modId) {
      return !"jei".equals(modId) && list.isLoaded(modId);
   }
}
