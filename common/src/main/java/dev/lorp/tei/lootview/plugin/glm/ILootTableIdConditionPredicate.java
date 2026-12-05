package dev.lorp.tei.lootview.plugin.glm;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public interface ILootTableIdConditionPredicate {
   boolean isLootTableIdCondition(LootItemCondition var1);

   ResourceLocation getTargetLootTableId(LootItemCondition var1);
}
