package dev.lorp.tei.lootview.platform;

import dev.lorp.tei.lootview.platform.services.IPlatformHelper;
import java.util.ServiceLoader;

public class Services {
   private static volatile IPlatformHelper INSTANCE;

   public static IPlatformHelper getPlatform() {
      if (INSTANCE == null) {
         synchronized (Services.class) {
            if (INSTANCE == null) {
               INSTANCE = ServiceLoader.load(IPlatformHelper.class, Services.class.getClassLoader())
                  .findFirst()
                  .orElseThrow(() -> new IllegalStateException("[TEI] No loot view platform helper for this mod loader"));
            }
         }
      }

      return INSTANCE;
   }
}
