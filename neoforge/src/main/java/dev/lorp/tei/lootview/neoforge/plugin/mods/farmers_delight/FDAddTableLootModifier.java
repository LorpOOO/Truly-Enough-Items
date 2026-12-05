package dev.lorp.tei.lootview.neoforge.plugin.mods.farmers_delight;

import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IOperation;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import dev.lorp.tei.lootview.neoforge.plugin.GlobalLootModifier;
import dev.lorp.tei.lootview.plugin.common.NodeUtils;
import dev.lorp.tei.lootview.plugin.glm.GlobalLootModifierUtils;
import dev.lorp.tei.lootview.plugin.glm.IGlobalLootModifierAccessor;
import dev.lorp.tei.lootview.plugin.glm.ILootTableIdConditionPredicate;
import dev.lorp.tei.lootview.plugin.mods.ClassAccessor;
import dev.lorp.tei.lootview.plugin.mods.FieldAccessor;
import dev.lorp.tei.lootview.plugin.server.GenericTooltipUtils;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.LootModifier;

@ClassAccessor("vectorwing.farmersdelight.common.loot.modifier.FDAddTableLootModifier")
public class FDAddTableLootModifier extends GlobalLootModifier implements IGlobalLootModifierAccessor {
   @FieldAccessor
   private ResourceKey<LootTable> lootTable;

   public FDAddTableLootModifier(LootModifier parent) {
      super(parent);
   }

   @Override
   public Optional<ILootModifier<?>> getLootModifier(IServerUtils utils, ILootTableIdConditionPredicate predicate) {
      List<LootItemCondition> conditionList = Arrays.asList(this.conditions);
      return GlobalLootModifierUtils.getLootModifier(
         conditionList,
         c -> {
            TooltipNode tooltip = TooltipBuilder.array(
                  b -> b.add(TooltipBuilder.keyOnly(Lang.Group.ALL)).add(GenericTooltipUtils.getConditionsSectionTooltip(utils, c))
               )
               .build();
            IDataNode node = NodeUtils.getReferenceNode(utils, this.lootTable.location(), c, tooltip);
            return Collections.singletonList(new IOperation.AddOperation(itemStack -> true, node));
         },
         predicate
      );
   }
}
