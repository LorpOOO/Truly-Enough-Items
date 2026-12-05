package dev.lorp.tei.lootview.plugin.mods;

import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.plugin.server.EnchantedRanges;

public interface IChanceModifier {
   void applyChanceModifier(IServerUtils var1, EnchantedRanges var2);
}
