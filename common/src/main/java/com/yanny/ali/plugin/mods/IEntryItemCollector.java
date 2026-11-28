package com.yanny.ali.plugin.mods;

import com.yanny.ali.api.IServerUtils;
import java.util.List;
import net.minecraft.world.item.Item;

public interface IEntryItemCollector {
   List<Item> collectItems(IServerUtils var1);
}
