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
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
         if (loadedConfig == null) {
            // Unreadable file (e.g. a typo): keep it as it is, save a copy, and run on in-memory defaults
            // instead of replacing it and the previous backup with defaults.
            Path corruptCopy = modConfigDir.resolve("loot_common.json.corrupt");

            try {
               Files.copy(configFile, corruptCopy, StandardCopyOption.REPLACE_EXISTING);
               LOGGER.warn("Configuration file {} could not be read; using defaults for this session. A copy was saved to {}", configFile, corruptCopy);
            } catch (IOException var8) {
               LOGGER.warn("Configuration file {} could not be read; using defaults for this session", configFile, var8);
            }

            LootViewConfig defaults = new LootViewConfig();
            defaults.configVersion = 3;
            return defaults;
         }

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
               LootViewConfig recreated = load(configFile);
               return recreated != null ? recreated : new LootViewConfig();
            } catch (Exception var7) {
               LOGGER.warn("Failed to rotate outdated config file!", var7);
            }
         }

         return loadedConfig;
      }
   }

   /** Returns null if the file cannot be read or parsed. */
   private static LootViewConfig load(Path configFilePath) {
      try {
         LootViewConfig var5;
         try (Reader reader = Files.newBufferedReader(configFilePath, StandardCharsets.UTF_8)) {
            LOGGER.info("Loading configuration file {}", configFilePath);
            JsonElement json = JsonParser.parseReader(reader);
            Provider lookup = Provider.create(BuiltInRegistries.REGISTRY.stream().map(Registry::asLookup));
            DynamicOps<JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
            var5 = (LootViewConfig)LootViewConfig.CODEC.parse(ops, json).getOrThrow(s -> new RuntimeException("Config error: " + s));
         }

         return var5;
      } catch (Exception var8) {
         LOGGER.warn("Error while reading configuration file: {}", var8.getMessage(), var8);
         return null;
      }
   }

   private static void saveConfig(Path configFilePath) {
      // Written as UTF-8 to a temporary file and moved into place, so a crash mid-write cannot leave a truncated config.
      Path tempFile = configFilePath.resolveSibling(configFilePath.getFileName() + ".tmp");

      try {
         LOGGER.info("Creating new configuration file {}", configFilePath);
         LootViewConfig config = new LootViewConfig();
         config.configVersion = 3;
         Provider lookup = Provider.create(BuiltInRegistries.REGISTRY.stream().map(Registry::asLookup));
         DynamicOps<JsonElement> ops = lookup.createSerializationContext(JsonOps.INSTANCE);
         JsonElement json = (JsonElement)LootViewConfig.CODEC.encodeStart(ops, config).getOrThrow(s -> new RuntimeException("Config save error: " + s));

         try (Writer writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
            GSON.toJson(json, writer);
         }

         try {
            Files.move(tempFile, configFilePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (AtomicMoveNotSupportedException var7) {
            Files.move(tempFile, configFilePath, StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (Exception var8) {
         LOGGER.warn("Error while writing configuration file: {}", var8.getMessage(), var8);

         try {
            Files.deleteIfExists(tempFile);
         } catch (IOException var6) {
         }
      }
   }
}
