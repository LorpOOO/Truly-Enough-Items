package dev.lorp.tei.lootview.api;

import dev.lorp.tei.lootview.core.api.ICoreCommonRegistry;
import java.util.List;
import java.util.function.Function;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public interface ICommonRegistry extends ICoreCommonRegistry {
   <T extends Entity> void registerEntityVariants(EntityType<T> var1, Function<Level, List<Entity>> var2);
}
