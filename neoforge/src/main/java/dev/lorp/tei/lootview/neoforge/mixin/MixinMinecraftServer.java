package dev.lorp.tei.lootview.neoforge.mixin;

import dev.lorp.tei.lootview.manager.PluginManager;
import dev.lorp.tei.lootview.neoforge.TeiLootMod;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({MinecraftServer.class})
public class MixinMinecraftServer {
   @Inject(
      method = {"reloadResources"},
      at = {@At("TAIL")}
   )
   private void endResourceReload(Collection<String> collection, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
      ((CompletableFuture)cir.getReturnValue()).handleAsync((value, throwable) -> {
         if (throwable == null) {
            MinecraftServer server = (MinecraftServer)(Object)this;
            if (server != null) {
               try {
                  TeiLootMod.SERVER.finishReading();
                  PluginManager.getInstance().reloadServer();
               } catch (Throwable var4) {
                  org.slf4j.LoggerFactory.getLogger("tei-loot").error("Loot plugin reload failed", var4);
               }

               TeiLootMod.SERVER.readLootTables(server.reloadableRegistries());
            }
         }

         return (Void)value;
      }, (MinecraftServer)(Object)this);
   }
}
