package dev.lorp.tei.lootview.api;

import com.mojang.datafixers.util.Either;
import dev.lorp.tei.lootview.core.api.RangeValue;
import java.util.List;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.NotNull;

public interface IItemNode {
   @NotNull
   Either<ItemStack, TagKey<? extends ItemLike>> getModifiedItem();

   @NotNull
   List<LootItemCondition> getConditions();

   @NotNull
   List<LootItemFunction> getFunctions();

   @NotNull
   RangeValue getCount();

   float getChance();
}
