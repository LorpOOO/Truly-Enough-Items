package dev.lorp.tei.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.PreparableReloadListener;

public final class ServerHooks {
   public static final List<BiConsumer<MinecraftServer, List<ServerPlayer>>> DATAPACK_SYNC = new ArrayList<>();
   public static final List<Consumer<MinecraftServer>> STARTING = new ArrayList<>();
   public static final List<Consumer<MinecraftServer>> STARTED = new ArrayList<>();
   public static final List<Consumer<MinecraftServer>> STOPPING = new ArrayList<>();
   public static final List<Consumer<MinecraftServer>> STOPPED = new ArrayList<>();
   public static final List<Function<Provider, PreparableReloadListener>> RELOAD_LISTENERS = new ArrayList<>();

   private ServerHooks() {
   }

   public static void fireDatapackSync(MinecraftServer server, List<ServerPlayer> players) {
      for (BiConsumer<MinecraftServer, List<ServerPlayer>> l : DATAPACK_SYNC) {
         l.accept(server, players);
      }
   }

   public static void fire(List<Consumer<MinecraftServer>> listeners, MinecraftServer server) {
      for (Consumer<MinecraftServer> l : listeners) {
         l.accept(server);
      }
   }
}
