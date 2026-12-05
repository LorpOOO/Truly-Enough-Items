package dev.lorp.tei.lootview.neoforge.plugin;

import dev.lorp.tei.lootview.neoforge.mixin.MixinLootModifier;
import dev.lorp.tei.lootview.plugin.mods.BaseAccessor;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.LootModifier;

public abstract class GlobalLootModifier extends BaseAccessor<LootModifier> {
   protected final LootItemCondition[] conditions;

   public GlobalLootModifier(LootModifier parent) {
      super(parent);
      this.conditions = ((MixinLootModifier)parent).getConditions();
   }
}
