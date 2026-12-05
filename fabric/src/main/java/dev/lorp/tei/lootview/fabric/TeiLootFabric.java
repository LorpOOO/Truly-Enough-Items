package dev.lorp.tei.lootview.fabric;

import dev.lorp.tei.lootview.manager.PluginManager;
import dev.lorp.tei.lootview.network.AbstractServer;
import dev.lorp.tei.lootview.network.DoneMessage;
import dev.lorp.tei.lootview.network.LootDataChunkMessage;
import dev.lorp.tei.lootview.network.RequestLootDataMessage;
import dev.lorp.tei.lootview.network.StartMessage;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;

/** The bundled the loot view on Fabric: started by TEI, not a separate mod (the NeoForge side is TeiLootMod). */
public final class TeiLootFabric {
   public static final AbstractServer SERVER = new AbstractServer() {
      @Override
      protected void sendStartMessage(ServerPlayer player, StartMessage message) {
         if (Net.hasChannel(player, StartMessage.TYPE)) {
            Net.sendToPlayer(player, message);
         }
      }

      @Override
      protected void sendLootDataChunkMessage(ServerPlayer player, LootDataChunkMessage message) {
         if (Net.hasChannel(player, LootDataChunkMessage.TYPE)) {
            Net.sendToPlayer(player, message);
         }
      }

      @Override
      protected void sendDoneMessage(ServerPlayer player, DoneMessage message) {
         if (Net.hasChannel(player, DoneMessage.TYPE)) {
            Net.sendToPlayer(player, message);
         }
      }
   };

   private static boolean commonDone;

   private TeiLootFabric() {
   }

   /** NeoForge runs this in FMLCommonSetupEvent, after every mod has registered; here it waits for the game to start. */
   static synchronized void commonSetup() {
      if (!commonDone) {
         commonDone = true;
         PluginManager.getInstance().registerCommonEvent();
      }
   }

   public static void init() {
      PayloadTypeRegistry.playS2C().register(LootDataChunkMessage.TYPE, LootDataChunkMessage.CODEC);
      PayloadTypeRegistry.playS2C().register(StartMessage.TYPE, StartMessage.CODEC);
      PayloadTypeRegistry.playS2C().register(DoneMessage.TYPE, DoneMessage.CODEC);
      PayloadTypeRegistry.playC2S().register(RequestLootDataMessage.TYPE, RequestLootDataMessage.CODEC);
      ServerPlayNetworking.registerGlobalReceiver(RequestLootDataMessage.TYPE, (msg, ctx) -> ctx.server().execute(() -> SERVER.syncLootTables(ctx.player())));
      ResourceManagerHelper.get(PackType.SERVER_DATA)
         .registerReloadListener(TrulyEnoughItems.id("lootview_loot_data"), registries -> {
            FabricLootPlatformHelper.PROVIDER = registries;
            return dev.lorp.tei.fabric.FabricReloadListeners.identified(TrulyEnoughItems.id("lootview_loot_data"), SERVER.getFakeLootDataManager());
         });
      // Not SERVER_STARTING: on Fabric that runs before the levels are created, and the loot view needs the overworld.
      ServerLifecycleEvents.SERVER_STARTED.register(server -> {
         commonSetup();
         PluginManager.getInstance().registerServerEvent(server.overworld());
         SERVER.readLootTables(server.reloadableRegistries());
      });
      ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
         PluginManager.getInstance().deregisterServerEvent();
         SERVER.clearChunks();
         FabricLootPlatformHelper.PROVIDER = null;
      });
   }
}
