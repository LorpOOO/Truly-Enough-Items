package com.yanny.ali.plugin.mods;

import com.yanny.aci.tooltip.TooltipNode;
import com.yanny.ali.api.IDataNode;
import com.yanny.ali.api.IServerUtils;
import java.util.List;
import net.minecraft.world.item.Item;
import oshi.util.tuples.Pair;

public interface IItemListing {
   IDataNode getNode(IServerUtils var1, TooltipNode var2);

   Pair<List<Item>, List<Item>> collectItems(IServerUtils var1);
}
