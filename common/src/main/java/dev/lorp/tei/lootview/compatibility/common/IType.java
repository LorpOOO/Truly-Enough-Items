package dev.lorp.tei.lootview.compatibility.common;

import dev.lorp.tei.lootview.api.IDataNode;
import java.util.List;
import net.minecraft.world.item.ItemStack;

public interface IType {
   IDataNode entry();

   List<ItemStack> inputs();

   List<ItemStack> outputs();
}
