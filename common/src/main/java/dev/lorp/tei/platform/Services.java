package dev.lorp.tei.platform;

import java.util.ServiceLoader;

public final class Services {
   public static final Platform PLATFORM = load(Platform.class);
   public static final Net.Sender NETWORK = load(Net.Sender.class);

   private Services() {
   }

   public static <T> T load(Class<T> type) {
      return ServiceLoader.load(type, Services.class.getClassLoader())
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("[TEI] No " + type.getName() + " for this mod loader"));
   }
}
