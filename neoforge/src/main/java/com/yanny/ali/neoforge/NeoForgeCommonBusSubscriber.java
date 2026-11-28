package com.yanny.ali.neoforge;

import com.yanny.ali.manager.PluginManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@EventBusSubscriber(
   modid = "tei",
   bus = Bus.GAME
)
public class NeoForgeCommonBusSubscriber {
   @SubscribeEvent
   public static void onServerStarting(ServerStartingEvent event) {
      PluginManager.getInstance().registerServerEvent(event.getServer().overworld());
      AliMod.SERVER.readLootTables(event.getServer().reloadableRegistries());
   }

   @SubscribeEvent
   public static void onServerStopping(ServerStoppingEvent event) {
      PluginManager.getInstance().deregisterServerEvent();
      // Both pin the stopping server's registries and loot data until the next server starts.
      AliMod.SERVER.clearChunks();
      com.yanny.ali.neoforge.platform.NeoForgePlatformHelper.PROVIDER = null;
   }
}
