package dev.lorp.tei.fabric.mixin;

import dev.lorp.tei.client.TeiClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
   @Inject(method = "handleUpdateRecipes", at = @At("TAIL"))
   private void tei$onRecipesUpdated(ClientboundUpdateRecipesPacket packet, CallbackInfo ci) {
      TeiClient.onRecipesUpdated();
   }
}
