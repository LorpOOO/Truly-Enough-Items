package dev.lorp.tei.lootview.plugin.mods;

import dev.lorp.tei.lootview.api.IServerUtils;
import net.minecraft.world.item.ItemStack;

public interface IItemStackModifier {
   ItemStack applyItemStackModifier(IServerUtils var1, ItemStack var2);
}
