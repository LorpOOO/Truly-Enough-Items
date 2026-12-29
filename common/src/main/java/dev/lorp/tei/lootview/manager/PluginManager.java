package dev.lorp.tei.lootview.manager;

import dev.lorp.tei.lootview.core.manager.CorePluginManager;
import dev.lorp.tei.lootview.api.IClientRegistry;
import dev.lorp.tei.lootview.api.ICommonRegistry;
import dev.lorp.tei.lootview.api.IPlugin;
import dev.lorp.tei.lootview.api.IServerRegistry;
import dev.lorp.tei.lootview.platform.Services;
import java.util.List;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public class PluginManager
   extends CorePluginManager<ICommonRegistry, IServerRegistry, LootCommonRegistry, LootClientRegistry, LootServerRegistry, IClientRegistry, IPlugin> {
   private static PluginManager pluginManager;

   public static PluginManager getInstance() {
      if (pluginManager == null) {
         pluginManager = new PluginManager();
      }

      return pluginManager;
   }

   @NotNull
   @Override
   protected List<IPlugin> getPlugins() {
      return Services.getPlatform().getPlugins();
   }

   @NotNull
   protected LootCommonRegistry createCommonRegistry() {
      return new LootCommonRegistry();
   }

   @NotNull
   protected LootClientRegistry createClientRegistry(LootCommonRegistry commonRegistry) {
      return new LootClientRegistry(commonRegistry);
   }

   @NotNull
   protected LootServerRegistry createServerRegistry(LootCommonRegistry commonRegistry, Level level, Provider registries) {
      return new LootServerRegistry(commonRegistry, level, registries);
   }
}
