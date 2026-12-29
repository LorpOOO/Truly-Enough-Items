package dev.lorp.tei.lootview.platform.services;

import dev.lorp.tei.lootview.core.platform.ICorePlatformHelper;
import dev.lorp.tei.lootview.api.IPlugin;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.SpawnEggItem;
import org.jetbrains.annotations.Nullable;

public interface IPlatformHelper extends ICorePlatformHelper<IPlugin> {
   @Nullable
   SpawnEggItem getSpawnEggItem(EntityType<?> var1);

   default Runnable readLootModifiers(ResourceManager resources, Provider registries) {
      return () -> {
      };
   }
}
