package dev.lorp.tei.lootview.fabric.mixin;

import dev.lorp.tei.lootview.fabric.TeiLootFabric;
import dev.lorp.tei.lootview.manager.PluginManager;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Re-reads the loot tables after /reload, as the NeoForge side does. */
@Mixin(MinecraftServer.class)
public class MixinMinecraftServer {
   @Inject(method = "reloadResources", at = @At("TAIL"))
   private void tei$aliEndResourceReload(Collection<String> packs, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
      MinecraftServer server = (MinecraftServer)(Object)this;
      cir.getReturnValue().handleAsync((value, throwable) -> {
         if (throwable == null) {
            try {
               PluginManager.getInstance().reloadServer();
            } catch (Throwable t) {
               org.slf4j.LoggerFactory.getLogger("tei-loot").error("Loot plugin reload failed", t);
            }

            TeiLootFabric.SERVER.readLootTables(server.reloadableRegistries());
         }

         return value;
      }, server);
   }
}
