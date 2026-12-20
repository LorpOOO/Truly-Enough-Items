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
   public static final List<Consumer<ServerPlayer>> DISCONNECT = new ArrayList<>();

   private ServerHooks() {
   }

   public static void fireDatapackSync(MinecraftServer server, List<ServerPlayer> players) {
      for (BiConsumer<MinecraftServer, List<ServerPlayer>> l : DATAPACK_SYNC) {
         try {
            l.accept(server, players);
         } catch (Throwable var5) {
            com.mojang.logging.LogUtils.getLogger().error("[TEI] A datapack sync listener failed", var5);
         }
      }
   }

   public static void fireDisconnect(ServerPlayer player) {
      for (Consumer<ServerPlayer> l : DISCONNECT) {
         try {
            l.accept(player);
         } catch (Throwable var4) {
            com.mojang.logging.LogUtils.getLogger().error("[TEI] A player disconnect listener failed", var4);
         }
      }
   }

   public static void fire(List<Consumer<MinecraftServer>> listeners, MinecraftServer server) {
      for (Consumer<MinecraftServer> l : listeners) {
         try {
            l.accept(server);
         } catch (Throwable var4) {
            com.mojang.logging.LogUtils.getLogger().error("[TEI] A server lifecycle listener failed", var4);
         }
      }
   }
}
