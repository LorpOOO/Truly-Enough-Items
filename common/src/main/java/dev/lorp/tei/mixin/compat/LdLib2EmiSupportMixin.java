package dev.lorp.tei.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * LDLib2 only wires its EMI support (slot stack providers for R/U and hover, ghost drag-and-drop, recipe ingredients,
 * MBD2's recipe viewer pages) when a mod with the id "emi" is loaded. TEI runs EMI plugins and bundles the EMI API that
 * code uses, so LDLib2 UIs get the same integration they would get with EMI installed.
 */
@Pseudo
@Mixin(targets = "com.lowdragmc.lowdraglib2.LDLib2", remap = false)
public abstract class LdLib2EmiSupportMixin {
   @Inject(method = "isEmiLoaded()Z", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
   private static void tei$emiPresent(CallbackInfoReturnable<Boolean> cir) {
      cir.setReturnValue(true);
   }
}
