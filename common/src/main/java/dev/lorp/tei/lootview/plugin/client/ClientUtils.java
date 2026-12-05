package dev.lorp.tei.lootview.plugin.client;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.configuration.LootViewConfig;
import dev.lorp.tei.lootview.manager.PluginManager;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public abstract class ClientUtils implements IWidgetUtils, IClientUtils {
   @NotNull
   public List<IWidget> createWidgets(IWidgetUtils registry, List<IDataNode> entries, RelativeRect parent, int maxWidth) {
      return PluginManager.getInstance().clientRegistry.createWidgets(registry, entries, parent, maxWidth);
   }

   @NotNull
   @Override
   public BiFunction<IClientUtils, RegistryFriendlyByteBuf, IDataNode> getDataNodeFactory(ResourceLocation id) {
      return PluginManager.getInstance().clientRegistry.getDataNodeFactory(id);
   }

   @NotNull
   @Override
   public List<Entity> createEntities(EntityType<?> type, Level level) {
      return PluginManager.getInstance().clientRegistry.createEntities(type, level);
   }

   @NotNull
   public LootViewConfig getConfiguration() {
      return PluginManager.getInstance().clientRegistry.getConfiguration();
   }
}
