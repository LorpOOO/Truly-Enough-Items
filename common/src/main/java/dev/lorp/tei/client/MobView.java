package dev.lorp.tei.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lorp.tei.TrulyEnoughItems;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntityType;

public record MobView(float yaw, float pitch, float zoom, float x, float y) {
   private static final String FOLDER = "tei/mob_views";
   public static final MobView PLAIN = new MobView(0.0F, -11.5F, 1.0F, 0.0F, 0.0F);
   private static volatile Map<ResourceLocation, MobView> views = Map.of();

   public static MobView of(EntityType<?> type) {
      return views.getOrDefault(BuiltInRegistries.ENTITY_TYPE.getKey(type), PLAIN);
   }

   public static MobView read(JsonObject json) {
      return new MobView(
         GsonHelper.getAsFloat(json, "yaw", PLAIN.yaw),
         GsonHelper.getAsFloat(json, "pitch", PLAIN.pitch),
         Math.max(0.1F, GsonHelper.getAsFloat(json, "zoom", PLAIN.zoom)),
         GsonHelper.getAsFloat(json, "x", PLAIN.x),
         GsonHelper.getAsFloat(json, "y", PLAIN.y)
      );
   }

   public static void load(ResourceManager manager) {
      Map<ResourceLocation, MobView> found = new HashMap<>();

      for (Map.Entry<ResourceLocation, java.util.List<Resource>> file : manager.listResourceStacks(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
         for (Resource resource : file.getValue()) {
            try (Reader reader = resource.openAsReader()) {
               for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                  found.put(ResourceLocation.parse(e.getKey()), read(e.getValue().getAsJsonObject()));
               }
            } catch (Exception e) {
               TrulyEnoughItems.LOGGER.error("[TEI] Could not read mob views {}: {}", file.getKey(), e.toString());
            }
         }
      }

      views = Map.copyOf(found);
   }
}
