package dev.lorp.tei.fabric;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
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
      return ServerPlayNetworking.canSend(player, type) && versionMatches(ServerPlayNetworking.getSendable(player), type);
   }

   @Override
   public boolean serverHasChannel(Type<?> type) {
      return FabricClientNetwork.canSend(type);
   }

   private static final Map<ResourceLocation, String> VERSIONS = new HashMap<>();
   private static final Map<ResourceLocation, Type<FabricNetwork.VersionMarker>> MARKERS = new HashMap<>();

   private static String markerPrefix(ResourceLocation id) {
      return "netver/" + id.getPath() + "/";
   }

   private static ResourceLocation markerId(ResourceLocation id, String version) {
      return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), markerPrefix(id) + version.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_"));
   }

   static Type<FabricNetwork.VersionMarker> marker(Net.Registration<?> r) {
      return MARKERS.get(r.type().id());
   }

   static boolean versionMatches(Set<ResourceLocation> sendable, Type<?> type) {
      String version = VERSIONS.get(type.id());
      if (version == null) {
         return true;
      } else if (sendable.contains(markerId(type.id(), version))) {
         return true;
      } else {
         String prefix = markerPrefix(type.id());

         for (ResourceLocation id : sendable) {
            if (id.getNamespace().equals(type.id().getNamespace()) && id.getPath().startsWith(prefix)) {
               TrulyEnoughItems.LOGGER.debug("[TEI] Channel {} has another version on the other side ({}, ours {}); not using it", type.id(), id, version);
               return false;
            }
         }

         return "1".equals(version);
      }
   }

   static void initCommon() {
      for (Net.Registration<?> r : Net.registrations()) {
         registerType(r);
      }

      for (Net.Registration<?> r : Net.registrations()) {
         if (!r.toClient()) {
            registerServer(r);
            ServerPlayNetworking.registerGlobalReceiver(marker(r), (payload, ctx) -> {
            });
         }
      }

      ServerLifecycleEvents.SERVER_STARTED.register(s -> {
         ServerHooks.fire(ServerHooks.STARTING, s);
         ServerHooks.fire(ServerHooks.STARTED, s);
      });
      ServerLifecycleEvents.SERVER_STOPPING.register(s -> ServerHooks.fire(ServerHooks.STOPPING, s));
      ServerLifecycleEvents.SERVER_STOPPED.register(s -> ServerHooks.fire(ServerHooks.STOPPED, s));
      ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ServerHooks.fireDisconnect(handler.player));
      ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> ServerHooks.fireDatapackSync(player.server, List.of(player)));
      int n = 0;

      for (Function<Provider, PreparableReloadListener> factory : ServerHooks.RELOAD_LISTENERS) {
         ResourceLocation id = TrulyEnoughItems.id("server_data_" + n++);
         ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(id, registries -> FabricReloadListeners.identified(id, factory.apply(registries)));
      }
   }

   private static <T extends CustomPacketPayload> void registerType(Net.Registration<T> r) {
      Type<FabricNetwork.VersionMarker> markerType = new Type<>(markerId(r.type().id(), r.version()));
      StreamCodec<RegistryFriendlyByteBuf, FabricNetwork.VersionMarker> markerCodec = StreamCodec.unit(new FabricNetwork.VersionMarker(markerType));
      VERSIONS.put(r.type().id(), r.version());
      MARKERS.put(r.type().id(), markerType);
      if (r.toClient()) {
         PayloadTypeRegistry.playS2C().register(r.type(), r.codec());
         PayloadTypeRegistry.playS2C().register(markerType, markerCodec);
      } else {
         PayloadTypeRegistry.playC2S().register(r.type(), r.codec());
         PayloadTypeRegistry.playC2S().register(markerType, markerCodec);
      }
   }

   private static <T extends CustomPacketPayload> void registerServer(Net.Registration<T> r) {
      ServerPlayNetworking.registerGlobalReceiver(r.type(), (payload, ctx) -> r.handler().accept(payload, context(ctx.player(), ctx.server())));
   }

   record VersionMarker(Type<FabricNetwork.VersionMarker> type) implements CustomPacketPayload {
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
