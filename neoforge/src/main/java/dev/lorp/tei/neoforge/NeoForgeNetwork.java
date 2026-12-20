package dev.lorp.tei.neoforge;

import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class NeoForgeNetwork implements Net.Sender {
   @Override
   public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
      PacketDistributor.sendToPlayer(player, payload, new CustomPacketPayload[0]);
   }

   @Override
   public void sendToServer(CustomPacketPayload payload) {
      PacketDistributor.sendToServer(payload, new CustomPacketPayload[0]);
   }

   @Override
   public boolean hasChannel(ServerPlayer player, Type<?> type) {
      return player.connection.hasChannel(type);
   }

   @Override
   public boolean serverHasChannel(Type<?> type) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      return connection != null && NetworkRegistry.hasChannel(connection, type.id());
   }

   static void init(IEventBus modBus) {
      modBus.addListener(NeoForgeNetwork::registerAll);
      NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> ServerHooks.fireDatapackSync(e.getPlayerList().getServer(), e.getRelevantPlayers().toList()));
      NeoForge.EVENT_BUS.addListener((ServerStartingEvent e) -> ServerHooks.fire(ServerHooks.STARTING, e.getServer()));
      NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> ServerHooks.fire(ServerHooks.STARTED, e.getServer()));
      NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> ServerHooks.fire(ServerHooks.STOPPING, e.getServer()));
      NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> ServerHooks.fire(ServerHooks.STOPPED, e.getServer()));
      NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            ServerHooks.fireDisconnect(player);
         }
      });
      NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
         for (Function<Provider, PreparableReloadListener> factory : ServerHooks.RELOAD_LISTENERS) {
            e.addListener(factory.apply(e.getRegistryAccess()));
         }
      });
   }

   private static void registerAll(RegisterPayloadHandlersEvent event) {
      for (Net.Registration<?> r : Net.registrations()) {
         register(event, r);
      }
   }

   private static <T extends CustomPacketPayload> void register(RegisterPayloadHandlersEvent event, Net.Registration<T> r) {
      PayloadRegistrar registrar = event.registrar(r.version()).optional();
      StreamCodec<? super RegistryFriendlyByteBuf, T> codec = r.codec();
      BiConsumer<T, IPayloadContext> handler = (payload, ctx) -> r.handler().accept(payload, context(ctx));
      if (r.toClient()) {
         registrar.playToClient(r.type(), codec, handler::accept);
      } else {
         registrar.playToServer(r.type(), codec, handler::accept);
      }
   }

   private static Net.Context context(final IPayloadContext ctx) {
      return new Net.Context() {
         @Override
         public Player player() {
            return ctx.player();
         }

         @Override
         public void enqueueWork(Runnable task) {
            ctx.enqueueWork(task);
         }
      };
   }
}
