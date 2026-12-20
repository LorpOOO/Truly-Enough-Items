package dev.lorp.tei.neoforge;

import dev.lorp.tei.TrulyEnoughItems;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.neoforged.neoforge.common.VillagerTradingManager;

final class ClientVillagerTrades {
   private static boolean warned;
   private static boolean unavailable;
   private static java.lang.ref.WeakReference<RegistryAccess> doneFor = new java.lang.ref.WeakReference<>(null);
   private static Method wanderer;
   private static Method villagers;

   private ClientVillagerTrades() {
   }

   static void onServerTags(RegistryAccess access) {
      if (Minecraft.getInstance().hasSingleplayerServer()) {
         return;
      }

      if (unavailable || doneFor.get() == access) {
         return;
      }

      if (wanderer == null) {
         try {
            Method w = VillagerTradingManager.class.getDeclaredMethod("postWandererEvent", RegistryAccess.class);
            Method v = VillagerTradingManager.class.getDeclaredMethod("postVillagerEvents", RegistryAccess.class);
            w.setAccessible(true);
            v.setAccessible(true);
            villagers = v;
            wanderer = w;
         } catch (Throwable t) {
            unavailable = true;
            TrulyEnoughItems.LOGGER.warn("[TEI] This NeoForge version has no villager trade hooks TEI can call; modded trades are not shown on remote servers", t);
            return;
         }
      }

      try {

         doneFor = new java.lang.ref.WeakReference<>(access);
         wanderer.invoke(null, access);
         villagers.invoke(null, access);
      } catch (Throwable t) {
         if (!warned) {
            warned = true;
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not load modded villager trades on this client", t);
         }
      }
   }
}
