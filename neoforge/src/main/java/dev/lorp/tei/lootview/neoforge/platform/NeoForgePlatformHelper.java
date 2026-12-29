package dev.lorp.tei.lootview.neoforge.platform;

import com.google.common.base.Suppliers;
import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.api.TeiLootEntrypoint;
import dev.lorp.tei.lootview.api.IPlugin;
import dev.lorp.tei.lootview.platform.services.IPlatformHelper;
import dev.lorp.tei.platform.Services;
import java.nio.file.Path;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.loot.LootModifierManager;
import net.neoforged.neoforgespi.language.ModFileScanData;
import net.neoforged.neoforgespi.language.ModFileScanData.AnnotationData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Type;
import org.slf4j.Logger;

public class NeoForgePlatformHelper implements IPlatformHelper {
   private static final Logger LOGGER = LogUtils.getLogger();
   public static Provider PROVIDER = null;
   @Nullable
   public static LootModifierManager LOCAL_MODIFIERS;
   private final Supplier<List<IPlugin>> pluginsSupplier = Suppliers.memoize(this::loadPlugins);

   @NotNull
   @Override
   public List<IPlugin> getPlugins() {
      return this.pluginsSupplier.get();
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

   @Override
   public Runnable readLootModifiers(ResourceManager resources, Provider registries) {
      LootModifierManager manager = new LootModifierManager();
      manager.injectContext(ICondition.IContext.EMPTY, registries);
      PreparationBarrier ready = new PreparationBarrier() {
         @Override
         public <T> CompletableFuture<T> wait(T value) {
            return CompletableFuture.completedFuture(value);
         }
      };
      manager.reload(ready, resources, InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Runnable::run, Runnable::run).join();
      return () -> LOCAL_MODIFIERS = manager;
   }

   @NotNull
   private List<IPlugin> loadPlugins() {
      List<IPlugin> plugins = new LinkedList<>();
      Type type = Type.getType(TeiLootEntrypoint.class);

      for (ModFileScanData scanData : ModList.get().getAllScanData()) {
         for (AnnotationData annotationData : scanData.getAnnotations()) {
            if (type.equals(annotationData.annotationType())) {
               try {
                  Class<?> clazz = Class.forName(annotationData.memberName());
                  if (IPlugin.class.isAssignableFrom(clazz)) {
                     Class<? extends IPlugin> pluginClass = clazz.asSubclass(IPlugin.class);
                     IPlugin plugin = pluginClass.getConstructor().newInstance();
                     if (Services.PLATFORM.isModLoaded(plugin.getModId())) {
                        plugins.add(plugin);
                        LOGGER.info("Registered loot view plugin [{}] {}", plugin.getModId(), plugin.getClass().getCanonicalName());
                     }
                  } else {
                     LOGGER.warn("{} doesn't implement {}", annotationData.memberName(), IPlugin.class.getName());
                  }
               } catch (Throwable var10) {
                  LOGGER.warn("Failed to load plugin with error: {}", var10.getMessage(), var10);
               }
            }
         }
      }

      LOGGER.info("Found {} plugin(s)", plugins.size());
      return plugins;
   }
}
