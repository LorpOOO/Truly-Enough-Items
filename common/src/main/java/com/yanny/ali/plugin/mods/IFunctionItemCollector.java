package com.yanny.ali.plugin.mods;

import com.yanny.ali.api.IServerUtils;
import java.util.List;
import net.minecraft.world.item.Item;

public interface IFunctionItemCollector {
   List<Item> collectItems(IServerUtils var1, List<Item> var2);
}
