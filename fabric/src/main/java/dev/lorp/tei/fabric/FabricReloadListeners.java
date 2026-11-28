package dev.lorp.tei.fabric;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

/** Fabric wants an id on every reload listener; this gives one to a plain vanilla listener. */
public final class FabricReloadListeners {
   private FabricReloadListeners() {
   }

   public static IdentifiableResourceReloadListener identified(ResourceLocation id, PreparableReloadListener l) {
      return new IdentifiableResourceReloadListener() {
         @Override
         public ResourceLocation getFabricId() {
            return id;
         }

         @Override
         public CompletableFuture<Void> reload(
            PreparableReloadListener.PreparationBarrier barrier,
            ResourceManager manager,
            ProfilerFiller prepProfiler,
            ProfilerFiller applyProfiler,
            Executor backgroundExecutor,
            Executor gameExecutor
         ) {
            return l.reload(barrier, manager, prepProfiler, applyProfiler, backgroundExecutor, gameExecutor);
         }

         @Override
         public String getName() {
            return l.getName();
         }
      };
   }
}
