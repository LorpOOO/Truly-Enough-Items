package dev.lorp.tei.lootview.manager;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.manager.CoreCommonRegistry;
import dev.lorp.tei.lootview.core.manager.ManagedRegistry;
import dev.lorp.tei.lootview.api.ICommonRegistry;
import dev.lorp.tei.lootview.api.ICommonUtils;
import dev.lorp.tei.lootview.configuration.LootViewConfig;
import dev.lorp.tei.lootview.configuration.ConfigUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public class LootCommonRegistry extends CoreCommonRegistry<LootViewConfig> implements ICommonRegistry, ICommonUtils {
   private static final Logger LOGGER = LogUtils.getLogger();
   private final ManagedRegistry<EntityType<?>, Function<Level, List<Entity>>> entityVariants = this.register(
      "entity variants", false, HashMap::new, EntityType::toString, null
   );

   @Override
   public <T extends Entity> void registerEntityVariants(EntityType<T> type, Function<Level, List<Entity>> factory) {
      this.entityVariants.put(type, factory);
   }

   @Override
   public boolean hasEntityVariants(EntityType<?> type) {
      return this.entityVariants.get(type).isPresent();
   }

   @NotNull
   @Override
   public List<Entity> createEntities(EntityType<?> type, Level level) {
      Optional<Function<Level, List<Entity>>> factory = this.entityVariants.get(type);
      List<Entity> entities = new ArrayList<>();
      if (factory.isEmpty()) {
         factory = Optional.of(l -> {
            Entity entity = type.create(l);
            if (entity != null) {
               return Collections.singletonList(entity);
            } else {
               LOGGER.warn("Failed to create entity: {} (NULL)", type);
               return Collections.emptyList();
            }
         });
      }

      try {
         entities.addAll(factory.get().apply(level));
      } catch (Throwable var6) {
         LOGGER.warn("Failed to create entity {}: {}", BuiltInRegistries.ENTITY_TYPE.getKey(type), var6.getMessage());
      }

      return entities;
   }

   @NotNull
   protected LootViewConfig loadConfiguration() {
      return ConfigUtils.readConfiguration();
   }
}
