package com.yanny.ali.api;

import com.yanny.aci.api.ICoreCommonUtils;
import com.yanny.ali.configuration.AliConfig;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public interface ICommonUtils extends ICoreCommonUtils<AliConfig> {
   @NotNull
   List<Entity> createEntities(EntityType<?> var1, Level var2);
}
