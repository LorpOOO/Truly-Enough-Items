package dev.lorp.tei.lootview.core.manager;

import dev.lorp.tei.lootview.core.api.ICoreCommonUtils;
import dev.lorp.tei.lootview.core.api.ICoreServerUtils;
import dev.lorp.tei.lootview.core.tooltip.TooltipNodePalette;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public abstract class CoreServerRegistry<TConfig, TCommonUtils extends CoreCommonRegistry<TConfig>, TServerUtils extends ICoreServerUtils<?>>
   extends BaseRegistry
   implements ICoreServerUtils<TServerUtils>,
   ICoreCommonUtils<TConfig> {
   private final Level level;
   private final Provider registries;
   private final TooltipNodePalette tooltipNodeCache = new TooltipNodePalette();
   protected final TCommonUtils commonUtils;

   public CoreServerRegistry(TCommonUtils registry, Level level, Provider registries) {
      this.commonUtils = registry;
      this.level = level;
      this.registries = registries;
   }

   @NotNull
   @Override
   public Level getLevel() {
      return this.level;
   }

   @NotNull
   @Override
   public Provider lookupProvider() {
      return this.registries;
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
