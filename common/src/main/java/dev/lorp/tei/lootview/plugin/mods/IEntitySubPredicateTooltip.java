package dev.lorp.tei.lootview.plugin.mods;

import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IServerUtils;

public interface IEntitySubPredicateTooltip {
   TooltipBuilder getTooltip(IServerUtils var1);
}
