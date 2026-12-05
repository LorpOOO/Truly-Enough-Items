package dev.lorp.tei.lootview.plugin.mods;

import java.util.List;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public abstract class ConditionalFunction extends BaseAccessor<LootItemConditionalFunction> {
   protected final List<LootItemCondition> predicates;

   public ConditionalFunction(LootItemConditionalFunction parent) {
      super(parent);
      this.predicates = parent.predicates;
   }
}
