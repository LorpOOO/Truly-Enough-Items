package com.yanny.ali.neoforge;

import com.yanny.ali.compatibility.common.EntityStorage;
import com.yanny.ali.manager.PluginManager;
import com.yanny.ali.network.RequestLootDataMessage;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@EventBusSubscriber(
   modid = "tei",
   bus = Bus.GAME
)
public class NeoForgeClientBusSubscriber {
   @SubscribeEvent
   public static void onClientLevelUnload(Unload event) {
      LevelAccessor level = event.getLevel();
      if (level.isClientSide()) {
         EntityStorage.onUnloadLevel();
      }
   }

   @SubscribeEvent
   public static void onLoggingIn(LoggingIn event) {
      PluginManager.getInstance()
         .clientRegistry
         .loggingIn(NetworkRegistry.hasChannel(event.getConnection(), ConnectionProtocol.PLAY, RequestLootDataMessage.TYPE.id()));
   }

   @SubscribeEvent
   public static void onLoggingOut(LoggingOut event) {
      PluginManager.getInstance().clientRegistry.loggingOut();
   }
}
