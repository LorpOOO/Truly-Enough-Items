package dev.lorp.tei.lootview.plugin.mods;

import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import java.util.List;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public interface IEntry {
   IDataNode create(IServerUtils var1, float var2, int var3, List<LootItemFunction> var4, List<LootItemCondition> var5);
}
