package dev.lorp.tei.lootview.compatibility.common;

import dev.lorp.tei.lootview.api.IDataNode;
import java.util.Collections;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;

public record EntityLootType(EntityType<?> entityType, ResourceLocation variant, IDataNode entry, List<ItemStack> inputs, List<ItemStack> outputs)
   implements IType {
   public EntityLootType(EntityType<?> entityType, ResourceLocation variant, IDataNode entry, List<ItemStack> outputs) {
      this(entityType, variant, entry, Collections.emptyList(), outputs);
   }
}
