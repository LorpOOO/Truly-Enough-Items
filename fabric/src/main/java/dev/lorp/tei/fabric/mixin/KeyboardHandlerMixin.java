package dev.lorp.tei.fabric.mixin;

import dev.lorp.tei.client.TeiClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NeoForge's ScreenEvent.CharacterTyped.Pre (Fabric API only has key events): the item list search box types here. */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
   @Shadow
   @Final
   private Minecraft minecraft;

   @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
   private void tei$onChar(long window, int codePoint, int modifiers, CallbackInfo ci) {
      if (window == this.minecraft.getWindow().getWindow()
         && this.minecraft.screen instanceof Screen screen
         && this.minecraft.getOverlay() == null
         && Character.charCount(codePoint) == 1
         && TeiClient.onChar(screen, (char)codePoint, modifiers)) {
         ci.cancel();
      }
   }
}
