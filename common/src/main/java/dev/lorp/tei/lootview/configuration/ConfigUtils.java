package dev.lorp.tei.lootview.configuration;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.lorp.tei.lootview.platform.Services;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.Registry;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public class ConfigUtils {
   private static final Logger LOGGER = LogUtils.getLogger();
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

   @NotNull
   public static LootViewConfig readConfiguration() {
      Path configDir = Services.getPlatform().getConfiguration();
      if (configDir == null) {
         LOGGER.warn("Failed to obtain config dir path!");
         return new LootViewConfig();
      } else {
         Path modConfigDir = configDir.resolve("tei");
         Path configFile = modConfigDir.resolve("loot_common.json");
         if (!Files.exists(modConfigDir)) {
            try {
               Files.createDirectories(modConfigDir);
            } catch (IOException var6) {
               LOGGER.warn("Failed to create path {} for configuration", modConfigDir);
               return new LootViewConfig();
            }
         }

         File config = configFile.toFile();
         if (!config.exists()) {
            saveConfig(configFile);
         }

         LootViewConfig loadedConfig = load(configFile);
         if (loadedConfig.configVersion < 3) {
            LOGGER.info("Config version mismatch (found {}, expected {}). Re-creating...", loadedConfig.configVersion, 3);

            try {
               File backupFile = new File(config.getAbsolutePath() + ".bak");
               if (backupFile.exists() && !backupFile.delete()) {
                  LOGGER.warn("Failed to delete backup file {}", backupFile);
               }

               if (!config.renameTo(backupFile)) {
                  LOGGER.warn("Failed to rename config file {} to {}", config, backupFile);
               }

               saveConfig(configFile);
               return load(configFile);
            } catch (Exception var7) {
               LOGGER.warn("Failed to rotate outdated config file!", var7);
            }
         }

         return loadedConfig;
      }
   }

   private static LootViewConfig load(Path configFilePath) {
      try {
         LootViewConfig var5;
         try (Reader reader = Files.newBufferedReader(configFilePath)) {
            LOGGER.info("Loading configuration file {}", configFilePath);
            JsonElement json = JsonParser.parseReader(reader);
            Provider lookup = Provider.create(BuiltInRegistries.REGISTRY.stream().map(Registry::asLookup));
            DynamicOps<JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
            var5 = (LootViewConfig)LootViewConfig.CODEC.parse(ops, json).getOrThrow(s -> new RuntimeException("Config error: " + s));
         }

         return var5;
      } catch (Exception var8) {
         LOGGER.warn("Error while reading configuration file: {}", var8.getMessage(), var8);
         return new LootViewConfig();
      }
   }

   private static void saveConfig(Path configFilePath) {
      try (FileWriter writer = new FileWriter(configFilePath.toFile())) {
         LOGGER.info("Creating new configuration file {}", configFilePath);
         LootViewConfig config = new LootViewConfig();
         config.configVersion = 3;
         Provider lookup = Provider.create(BuiltInRegistries.REGISTRY.stream().map(Registry::asLookup));
         DynamicOps<JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
         JsonElement json = (JsonElement)LootViewConfig.CODEC.encodeStart(ops, config).getOrThrow(s -> new RuntimeException("Config save error: " + s));
         GSON.toJson(json, writer);
      } catch (IOException var8) {
         LOGGER.warn("Error while writing configuration file: {}", var8.getMessage(), var8);
      }
   }
}
