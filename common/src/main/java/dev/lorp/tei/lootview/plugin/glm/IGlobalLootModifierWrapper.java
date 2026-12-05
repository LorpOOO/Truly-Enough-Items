package dev.lorp.tei.lootview.plugin.glm;

import com.google.gson.JsonElement;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public interface IGlobalLootModifierWrapper {
   ResourceLocation getName();

   Class<?> getLootModifierClass();

   boolean isLootModifier();

   List<LootItemCondition> getConditions();

   JsonElement serialize();
}
