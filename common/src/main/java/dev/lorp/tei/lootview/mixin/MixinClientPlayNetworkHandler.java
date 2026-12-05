package dev.lorp.tei.lootview.mixin;

import dev.lorp.tei.lootview.manager.PluginManager;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientPacketListener.class})
public class MixinClientPlayNetworkHandler {
   @Inject(
      method = {"handleUpdateTags"},
      at = {@At("TAIL")}
   )
   public void handleInvokeTags(ClientboundUpdateTagsPacket clientboundUpdateTagsPacket, CallbackInfo ci) {
      PluginManager.getInstance().clientRegistry.reloadLootData();
   }
}
