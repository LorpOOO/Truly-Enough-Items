package dev.lorp.tei.fabric;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.player.Player;

public final class FabricNetwork implements Net.Sender {
   @Override
   public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
      ServerPlayNetworking.send(player, payload);
   }

   @Override
   public void sendToServer(CustomPacketPayload payload) {
      FabricClientNetwork.send(payload);
   }

   @Override
   public boolean hasChannel(ServerPlayer player, Type<?> type) {
      return ServerPlayNetworking.canSend(player, type);
   }

   @Override
   public boolean serverHasChannel(Type<?> type) {
      return FabricClientNetwork.canSend(type);
   }

   /** Payload types and server receivers; call once every module has added its registrations. */
   static void initCommon() {
      for (Net.Registration<?> r : Net.registrations()) {
         registerType(r);
      }

      for (Net.Registration<?> r : Net.registrations()) {
         if (!r.toClient()) {
            registerServer(r);
         }
      }

      // Fabric's SERVER_STARTING runs before the levels exist; NeoForge's ServerStartingEvent runs after loadLevel.
      // Both hooks therefore fire once the server has started, in NeoForge's order.
      ServerLifecycleEvents.SERVER_STARTED.register(s -> {
         ServerHooks.fire(ServerHooks.STARTING, s);
         ServerHooks.fire(ServerHooks.STARTED, s);
      });
      ServerLifecycleEvents.SERVER_STOPPING.register(s -> ServerHooks.fire(ServerHooks.STOPPING, s));
      ServerLifecycleEvents.SERVER_STOPPED.register(s -> ServerHooks.fire(ServerHooks.STOPPED, s));
      // Fires for one player on join and for every player after /reload, like NeoForge's OnDatapackSyncEvent.
      ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> ServerHooks.fireDatapackSync(player.server, List.of(player)));
      int n = 0;

      for (Function<Provider, PreparableReloadListener> factory : ServerHooks.RELOAD_LISTENERS) {
         ResourceLocation id = TrulyEnoughItems.id("server_data_" + n++);
         ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(id, registries -> FabricReloadListeners.identified(id, factory.apply(registries)));
      }
   }

   private static <T extends CustomPacketPayload> void registerType(Net.Registration<T> r) {
      if (r.toClient()) {
         PayloadTypeRegistry.playS2C().register(r.type(), r.codec());
      } else {
         PayloadTypeRegistry.playC2S().register(r.type(), r.codec());
      }
   }

   private static <T extends CustomPacketPayload> void registerServer(Net.Registration<T> r) {
      ServerPlayNetworking.registerGlobalReceiver(r.type(), (payload, ctx) -> r.handler().accept(payload, context(ctx.player(), ctx.server())));
   }

   static Net.Context context(Player player, Executor executor) {
      return new Net.Context() {
         @Override
         public Player player() {
            return player;
         }

         @Override
         public void enqueueWork(Runnable task) {
            executor.execute(task);
         }
      };
   }
}
