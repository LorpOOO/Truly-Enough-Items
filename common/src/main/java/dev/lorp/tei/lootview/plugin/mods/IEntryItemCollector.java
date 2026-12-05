package dev.lorp.tei.lootview.plugin.mods;

import dev.lorp.tei.lootview.api.IServerUtils;
import java.util.List;
import net.minecraft.world.item.Item;

public interface IEntryItemCollector {
   List<Item> collectItems(IServerUtils var1);
}
