package dev.lorp.tei.lootview.plugin.mods;

import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.api.IServerUtils;

public interface INumberProvider {
   RangeValue convertNumber(IServerUtils var1);
}
