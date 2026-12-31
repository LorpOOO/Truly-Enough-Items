package dev.lorp.tei.lootview.manager;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.lorp.tei.lootview.platform.Services;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;
import org.slf4j.Logger;

public class FakeLootDataManager extends SimpleJsonResourceReloadListener {
   private static final Logger LOGGER = LogUtils.getLogger();
   private static final String FOLDER = "fake_loot";
   private static final Gson GSON = new Gson();
   private final Map<ResourceLocation, LootTable> fakeTables = new HashMap<>();

   public FakeLootDataManager() {
      super(GSON, "fake_loot");
   }

   protected void apply(Map<ResourceLocation, JsonElement> object, ResourceManager resourceManager, ProfilerFiller profilerFiller) {
      this.fakeTables.clear();
      this.fakeTables.putAll(parse(object, Services.getPlatform().getLookupProvider()));
      LOGGER.info("Loaded {} fake loot tables", this.fakeTables.size());
   }

   public static Map<ResourceLocation, LootTable> read(ResourceManager resources, Provider provider) {
      Map<ResourceLocation, JsonElement> files = new HashMap<>();
      scanDirectory(resources, FOLDER, GSON, files);
      return parse(files, provider);
   }

   private static Map<ResourceLocation, LootTable> parse(Map<ResourceLocation, JsonElement> object, Provider provider) {
      Map<ResourceLocation, LootTable> map = new HashMap<>();
      DynamicOps<JsonElement> dynamicOps = RegistryOps.create(JsonOps.INSTANCE, provider);
      withLinks(object).forEach(
         (location, json) -> {
            try {
               LootDataType.TABLE
                  .codec()
                  .parse(dynamicOps, json)
                  .resultOrPartial(e -> LOGGER.warn("Failed to parse fake loot table {}: {}", location, e))
                  .ifPresent(lootTable -> map.put(location, lootTable));
            } catch (Throwable var5x) {
               LOGGER.warn("Failed to parse fake loot table {}", location, var5x);
            }
         }
      );
      return map;
   }

   static Map<ResourceLocation, JsonElement> withLinks(Map<ResourceLocation, JsonElement> files) {
      Map<ResourceLocation, JsonElement> out = new HashMap<>();
      java.util.List<com.google.gson.JsonObject> links = new java.util.ArrayList<>();
      files.forEach((id, json) -> {
         if (json.isJsonObject() && json.getAsJsonObject().get("tables") instanceof com.google.gson.JsonObject) {
            links.add(json.getAsJsonObject());
         } else {
            out.put(id, json);
         }
      });

      for (com.google.gson.JsonObject link : links) {
         if (link.has("mod") && !dev.lorp.tei.platform.Services.PLATFORM.isModLoaded(link.get("mod").getAsString())) {
            continue;
         }

         for (Map.Entry<String, JsonElement> e : link.getAsJsonObject("tables").entrySet()) {
            ResourceLocation id = ResourceLocation.parse(e.getKey());
            com.google.gson.JsonObject table = out.get(id) instanceof com.google.gson.JsonObject known ? known.deepCopy() : new com.google.gson.JsonObject();
            com.google.gson.JsonArray pools = table.get("pools") instanceof com.google.gson.JsonArray p ? p : new com.google.gson.JsonArray();
            com.google.gson.JsonObject entry = new com.google.gson.JsonObject();
            entry.addProperty("type", "minecraft:loot_table");
            entry.add("value", e.getValue());
            com.google.gson.JsonArray entries = new com.google.gson.JsonArray();
            entries.add(entry);
            com.google.gson.JsonObject pool = new com.google.gson.JsonObject();
            pool.addProperty("rolls", 1);
            pool.add("entries", entries);
            pools.add(pool);
            table.add("pools", pools);
            out.put(id, table);
         }
      }

      return out;
   }

   public Map<ResourceLocation, LootTable> getLootTables() {
      return this.fakeTables;
   }

   public void clearLootTables() {
      this.fakeTables.clear();
   }
}
