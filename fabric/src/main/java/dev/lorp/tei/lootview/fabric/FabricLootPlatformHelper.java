package dev.lorp.tei.lootview.fabric;

import dev.lorp.tei.lootview.api.IPlugin;
import dev.lorp.tei.lootview.platform.services.IPlatformHelper;
import dev.lorp.tei.platform.Services;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.SpawnEggItem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

public class FabricLootPlatformHelper implements IPlatformHelper {
   private static final Logger LOGGER = LogUtils.getLogger();
   public static Provider PROVIDER = null;
   private List<IPlugin> plugins;

   /** The built-in loot view plugin plus every "tei_lootview" entrypoint (Fabric has no annotation scan). */
   @NotNull
   @Override
   public synchronized List<IPlugin> getPlugins() {
      if (this.plugins == null) {
         List<IPlugin> out = new ArrayList<>();
         out.add(new dev.lorp.tei.lootview.plugin.Plugin());

         for (EntrypointContainer<IPlugin> c : FabricLoader.getInstance().getEntrypointContainers("tei_lootview", IPlugin.class)) {
            try {
               IPlugin p = c.getEntrypoint();
               if (Services.PLATFORM.isModLoaded(p.getModId())) {
                  out.add(p);
               }
            } catch (Throwable e) {
               LOGGER.warn("Failed to load loot view plugin from {}: {}", c.getProvider().getMetadata().getId(), e.toString());
            }
         }

         LOGGER.info("Found {} plugin(s)", out.size());
         this.plugins = out;
      }

      return this.plugins;
   }

   @NotNull
   @Override
   public Path getConfiguration() {
      return Services.PLATFORM.configDir();
   }

   @NotNull
   @Override
   public Provider getLookupProvider() {
      return PROVIDER;
   }

   @Nullable
   @Override
   public SpawnEggItem getSpawnEggItem(EntityType<?> entityType) {
      return SpawnEggItem.byId(entityType);
   }
}
