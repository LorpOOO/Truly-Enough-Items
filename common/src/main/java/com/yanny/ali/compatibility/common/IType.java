package com.yanny.ali.compatibility.common;

import com.yanny.ali.api.IDataNode;
import java.util.List;
import net.minecraft.world.item.ItemStack;

public interface IType {
   IDataNode entry();

   List<ItemStack> inputs();

   List<ItemStack> outputs();
}
