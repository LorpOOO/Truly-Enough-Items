package dev.lorp.tei.fabric.mixin;

import dev.lorp.tei.client.TeiClient;
import dev.lorp.tei.client.transfer.RecipeTransfer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NeoForge's ScreenEvent.Opening and RenderFrameEvent.Pre, which Fabric API has no event for. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
   @Shadow
   @Nullable
   public Screen screen;

   @Inject(method = "setScreen", at = @At("HEAD"))
   private void tei$onOpening(@Nullable Screen next, CallbackInfo ci) {
      if (next != null) {
         RecipeTransfer.onOpening(this.screen, next);
      }
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V"))
   private void tei$onRenderFrameStart(boolean renderLevel, CallbackInfo ci) {
      TeiClient.onRenderFrameStart();
   }
}
