package dev.lorp.tei.lootview.plugin.mods;

import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import java.util.List;
import net.minecraft.world.item.Item;
import oshi.util.tuples.Pair;

public interface IItemListing {
   IDataNode getNode(IServerUtils var1, TooltipNode var2);

   Pair<List<Item>, List<Item>> collectItems(IServerUtils var1);
}
