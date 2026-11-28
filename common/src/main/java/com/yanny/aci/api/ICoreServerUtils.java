package com.yanny.aci.api;

import com.yanny.aci.tooltip.TooltipBuilder;
import com.yanny.aci.tooltip.TooltipNodePalette;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface ICoreServerUtils<SELF extends ICoreServerUtils<?>> {
   @NotNull
   <T> TooltipBuilder getValueTooltip(SELF var1, @Nullable T var2);

   @NotNull
   ServerLevel getServerLevel();

   @NotNull
   TooltipNodePalette getTooltipCache();

   @NotNull
   Provider lookupProvider();

   int getTranslationKeyIndex(String var1);
}
