package dev.lorp.tei.mixin;

import dev.lorp.tei.client.VanillaKeys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
   @Inject(method = "same", at = @At("HEAD"), cancellable = true)
   private void tei$ignoreMenuKeys(KeyMapping other, CallbackInfoReturnable<Boolean> cir) {
      KeyMapping self = (KeyMapping)(Object)this;
      if (other instanceof VanillaKeys.MenuKey key && !(self instanceof VanillaKeys.MenuKey) && !key.clashesWith(self)) {
         cir.setReturnValue(false);
      }
   }
}
