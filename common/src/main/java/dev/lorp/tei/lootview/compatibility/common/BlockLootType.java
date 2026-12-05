package dev.lorp.tei.lootview.compatibility.common;

import dev.lorp.tei.lootview.api.IDataNode;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public record BlockLootType(Block block, IDataNode entry, List<ItemStack> inputs, List<ItemStack> outputs) implements IType {
   public BlockLootType(Block block, IDataNode entry, List<ItemStack> outputs) {
      this(block, entry, Collections.emptyList(), outputs);
   }
}
