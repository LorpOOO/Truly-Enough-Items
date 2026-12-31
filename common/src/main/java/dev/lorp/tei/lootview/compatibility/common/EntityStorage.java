package dev.lorp.tei.lootview.compatibility.common;

import dev.lorp.tei.lootview.api.ICommonUtils;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

public class EntityStorage {
   private static final Map<EntityType<?>, Map<ResourceLocation, Entity>> ENTITIES = new HashMap<>();

   public static void onUnloadLevel() {
      ENTITIES.clear();
      dev.lorp.tei.client.MobIngredients.clear();
   }

   public static Entity getEntity(ICommonUtils utils, EntityType<?> type, Level level, ResourceLocation variant) {
      return ENTITIES.computeIfAbsent(type, t -> {
         Map<ResourceLocation, Entity> variantMap = new HashMap<>();

         for (Entity entity : utils.createEntities((EntityType<?>)t, level)) {
            if (entity instanceof Mob mob) {
               variantMap.put(mob.getLootTable().location(), entity);
            }
         }

         return variantMap;
      }).get(variant);
   }
}
