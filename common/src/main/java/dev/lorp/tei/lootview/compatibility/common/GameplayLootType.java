package dev.lorp.tei.lootview.compatibility.common;

import dev.lorp.tei.lootview.api.IDataNode;
import java.util.Collections;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record GameplayLootType(IDataNode entry, ResourceLocation id, List<ItemStack> inputs, List<ItemStack> outputs) implements IType {
   public GameplayLootType(IDataNode entry, ResourceLocation id, List<ItemStack> outputs) {
      this(entry, id, Collections.emptyList(), outputs);
   }
}
