package dev.lorp.tei.neoforge;

import dev.lorp.tei.TrulyEnoughItems;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.neoforged.neoforge.common.VillagerTradingManager;

final class ClientVillagerTrades {
   private static boolean warned;
   private static java.lang.ref.WeakReference<RegistryAccess> doneFor = new java.lang.ref.WeakReference<>(null);
   private static Method wanderer;
   private static Method villagers;

   private ClientVillagerTrades() {
   }

   static void onServerTags(RegistryAccess access) {
      if (Minecraft.getInstance().hasSingleplayerServer()) {
         return;
      }

      if (doneFor.get() == access) {
         return;
      }

      try {
         if (wanderer == null) {
            Method w = VillagerTradingManager.class.getDeclaredMethod("postWandererEvent", RegistryAccess.class);
            Method v = VillagerTradingManager.class.getDeclaredMethod("postVillagerEvents", RegistryAccess.class);
            w.setAccessible(true);
            v.setAccessible(true);
            villagers = v;
            wanderer = w;
         }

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
