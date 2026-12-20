package dev.lorp.tei.lootview.api;

import dev.lorp.tei.lootview.core.api.ICoreCommonUtils;
import dev.lorp.tei.lootview.configuration.LootViewConfig;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public interface ICommonUtils extends ICoreCommonUtils<LootViewConfig> {
   @NotNull
   List<Entity> createEntities(EntityType<?> var1, Level var2);

   /** True when a plugin registered loot variants for this type (their loot tables differ from the default one). */
   default boolean hasEntityVariants(EntityType<?> type) {
      return false;
   }
}
