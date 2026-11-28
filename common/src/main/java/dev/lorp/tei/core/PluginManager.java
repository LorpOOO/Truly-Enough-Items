package dev.lorp.tei.core;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.platform.BuiltinPlugins;
import dev.lorp.tei.platform.Platform;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class PluginManager {
   private static List<ITeiPlugin> plugins;

   private PluginManager() {
   }

   public static synchronized List<ITeiPlugin> plugins() {
      if (plugins == null) {
         plugins = discover();
      }

      return plugins;
   }

   private static List<ITeiPlugin> discover() {
      List<ITeiPlugin> found = new ArrayList<>();
      Platform.PluginKind kind = Platform.PluginKind.TEI;

      for (Platform.PluginCandidate c : BuiltinPlugins.with(kind, Services.PLATFORM.plugins(kind))) {
         String name = c.className();

         try {
            Class<?> cls = Class.forName(name);
            if (!ITeiPlugin.class.isAssignableFrom(cls)) {
               TrulyEnoughItems.LOGGER.warn("[TEI] {} is declared as a TEI plugin but does not implement ITeiPlugin", name);
            } else {
               found.add((ITeiPlugin)cls.getDeclaredConstructor().newInstance());
            }
         } catch (Throwable var6) {
            TrulyEnoughItems.LOGGER.error("[TEI] Failed to load plugin {}", name, var6);
         }
      }

      found.sort(Comparator.comparingInt(ITeiPlugin::priority).thenComparing(p -> p.id().toString()));
      TrulyEnoughItems.LOGGER.info("[TEI] Loaded {} plugin(s): {}", found.size(), found.stream().map(p -> p.id().toString()).toList());
      return List.copyOf(found);
   }
}
