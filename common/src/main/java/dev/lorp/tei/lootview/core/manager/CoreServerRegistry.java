package dev.lorp.tei.lootview.core.manager;

import dev.lorp.tei.lootview.core.api.ICoreCommonUtils;
import dev.lorp.tei.lootview.core.api.ICoreServerUtils;
import dev.lorp.tei.lootview.core.tooltip.TooltipNodePalette;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;

public abstract class CoreServerRegistry<TConfig, TCommonUtils extends CoreCommonRegistry<TConfig>, TServerUtils extends ICoreServerUtils<?>>
   extends BaseRegistry
   implements ICoreServerUtils<TServerUtils>,
   ICoreCommonUtils<TConfig> {
   private final ServerLevel serverLevel;
   private final TooltipNodePalette tooltipNodeCache = new TooltipNodePalette();
   protected final TCommonUtils commonUtils;

   public CoreServerRegistry(TCommonUtils registry, ServerLevel level) {
      this.commonUtils = registry;
      this.serverLevel = level;
   }

   @NotNull
   @Override
   public ServerLevel getServerLevel() {
      return this.serverLevel;
   }

   @NotNull
   @Override
   public Provider lookupProvider() {
      return this.serverLevel.registryAccess();
   }

   @NotNull
   @Override
   public TConfig getConfiguration() {
      return this.commonUtils.getConfiguration();
   }

   @NotNull
   @Override
   public TooltipNodePalette getTooltipCache() {
      return this.tooltipNodeCache;
   }

   @Override
   public int getTranslationKeyIndex(String key) {
      Integer value = (Integer)this.commonUtils.getDictionary().getOrDefault(key, -1);
      return value == null ? -1 : value;
   }
}
