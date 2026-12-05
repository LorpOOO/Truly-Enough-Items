package dev.lorp.tei.neoforge;

import dev.lorp.tei.TrulyEnoughItems;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.neoforged.neoforge.common.VillagerTradingManager;

/**
 * NeoForge fills the villager and wandering-trader trade tables (VillagerTradesEvent / WandererTradesEvent, where mods
 * add their trades) only where server data loads. A client on a dedicated server never runs that, so it only knew the
 * vanilla trades and TEI showed no modded ones. Post the same events on such a client when the server's tags arrive
 * (its registries are synced by then), the way NeoForge does it on the server.
 */
final class ClientVillagerTrades {
   private static boolean warned;
   /** The connection's registries the trades were last posted for: a /reload re-sends tags, but trades are code. */
   private static java.lang.ref.WeakReference<RegistryAccess> doneFor = new java.lang.ref.WeakReference<>(null);
   private static Method wanderer;
   private static Method villagers;

   private ClientVillagerTrades() {
   }

   static void onServerTags(RegistryAccess access) {
      if (Minecraft.getInstance().hasSingleplayerServer()) {
         // The integrated server already ran them in this JVM, on the same static tables.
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
