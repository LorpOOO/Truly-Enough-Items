package dev.lorp.tei.lootview.core.manager;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.api.ICoreClientRegistry;
import dev.lorp.tei.lootview.core.api.ICorePlugin;
import java.util.List;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public abstract class CorePluginManager<TCommonRegistry, TServerRegistry, TCoreCommonRegistry extends CoreCommonRegistry<?>, TCoreClientRegistry extends CoreClientRegistry<?, ?, ?, ?, ?>, TCoreServerRegistry extends CoreServerRegistry<?, ?, ?>, TClientRegistry extends ICoreClientRegistry<?, ?, ?>, TPlugin extends ICorePlugin<TCommonRegistry, TClientRegistry, TServerRegistry>> {
   private static final Logger LOGGER = LogUtils.getLogger();
   public static CorePluginManager<?, ?, ?, ?, ?, ?, ?> INSTANCE;
   public TCoreCommonRegistry commonRegistry;
   public TCoreClientRegistry clientRegistry;
   public TCoreServerRegistry serverRegistry;
   private List<TPlugin> plugins;

   protected CorePluginManager() {
      INSTANCE = this;
   }

   @NotNull
   protected abstract List<TPlugin> getPlugins();

   @NotNull
   protected abstract TCoreCommonRegistry createCommonRegistry();

   @NotNull
   protected abstract TCoreClientRegistry createClientRegistry(TCoreCommonRegistry var1);

   @NotNull
   protected abstract TCoreServerRegistry createServerRegistry(TCoreCommonRegistry var1, Level var2, Provider var3);

   public final void registerClientEvent() {
      this.registerClientData();
   }

   public final void registerCommonEvent() {
      this.plugins = this.getPlugins();
      LOGGER.info("Registering common plugin data...");
      this.commonRegistry = this.createCommonRegistry();

      for (TPlugin plugin : this.plugins) {
         try {
            plugin.registerCommon((TCommonRegistry)this.commonRegistry);
         } catch (Throwable var4) {
            LOGGER.error("Failed to register {} common part with error: {}", new Object[]{plugin.getModId(), var4.getMessage(), var4});
         }
      }

      this.commonRegistry.printRegistrationInfo();
      LOGGER.info("Registering common plugin data finished");
   }

   public final void registerServerEvent(Level level, Provider registries) {
      this.registerServerData(level, registries);
   }

   public final void reloadServer() {
      LOGGER.info("Reloading server plugin data...");
      this.serverRegistry.clearData();

      for (TPlugin plugin : this.plugins) {
         try {
            plugin.registerServer((TServerRegistry)this.serverRegistry);
         } catch (Throwable var4) {
            LOGGER.error("Failed to reload {} server part with error: {}", new Object[]{plugin.getModId(), var4.getMessage(), var4});
         }
      }

      this.serverRegistry.printRegistrationInfo();
      LOGGER.info("Reloading server plugin data finished");
   }

   public final void deregisterServerEvent() {
      LOGGER.info("Deregistering server plugin data...");
      this.serverRegistry.clearData();
      this.serverRegistry = null;
      LOGGER.info("Deregistering server plugin data finished");
   }

   private void registerClientData() {
      LOGGER.info("Registering client plugin data...");
      this.clientRegistry = this.createClientRegistry(this.commonRegistry);

      for (TPlugin plugin : this.plugins) {
         try {
            plugin.registerClient((TClientRegistry)this.clientRegistry);
         } catch (Throwable var4) {
            LOGGER.error("Failed to register {} client part with error: {}", new Object[]{plugin.getModId(), var4.getMessage(), var4});
         }
      }

      this.clientRegistry.printRegistrationInfo();
      LOGGER.info("Registering client plugin data finished");
   }

   private void registerServerData(Level level, Provider registries) {
      LOGGER.info("Registering server plugin data...");
      this.serverRegistry = this.createServerRegistry(this.commonRegistry, level, registries);

      for (TPlugin plugin : this.plugins) {
         try {
            plugin.registerServer((TServerRegistry)this.serverRegistry);
         } catch (Throwable var5) {
            LOGGER.error("Failed to register {} server part with error: {}", new Object[]{plugin.getModId(), var5.getMessage(), var5});
         }
      }

      this.serverRegistry.printRegistrationInfo();
      LOGGER.info("Registering server plugin data finished");
   }
}
