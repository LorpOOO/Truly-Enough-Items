package dev.lorp.tei.lootview.plugin.mods;

import java.util.List;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public abstract class SingletonContainer extends BaseAccessor<LootPoolSingletonContainer> {
   public final int weight;
   public final int quality;
   public final List<LootItemFunction> functions;
   public final List<LootItemCondition> conditions;

   public SingletonContainer(LootPoolSingletonContainer parent) {
      super(parent);
      this.weight = parent.weight;
      this.quality = parent.quality;
      this.functions = parent.functions;
      this.conditions = parent.conditions;
   }
}
