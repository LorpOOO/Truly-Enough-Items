package dev.lorp.tei.lootview.core.api;

import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNodePalette;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface ICoreServerUtils<SELF extends ICoreServerUtils<?>> {
   @NotNull
   <T> TooltipBuilder getValueTooltip(SELF var1, @Nullable T var2);

   @NotNull
   Level getLevel();

   @NotNull
   TooltipNodePalette getTooltipCache();

   @NotNull
   Provider lookupProvider();

   int getTranslationKeyIndex(String var1);
}
