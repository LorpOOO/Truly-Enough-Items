package dev.lorp.tei.lootview.neoforge.plugin.mods.farmers_delight;

import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IOperation;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.neoforge.plugin.GlobalLootModifier;
import dev.lorp.tei.lootview.plugin.common.NodeUtils;
import dev.lorp.tei.lootview.plugin.common.nodes.ItemNode;
import dev.lorp.tei.lootview.plugin.glm.GlobalLootModifierUtils;
import dev.lorp.tei.lootview.plugin.glm.IGlobalLootModifierAccessor;
import dev.lorp.tei.lootview.plugin.glm.ILootTableIdConditionPredicate;
import dev.lorp.tei.lootview.plugin.mods.ClassAccessor;
import dev.lorp.tei.lootview.plugin.mods.FieldAccessor;
import dev.lorp.tei.lootview.plugin.server.EnchantedRanges;
import dev.lorp.tei.lootview.plugin.server.EntryTooltipUtils;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.LootModifier;

@ClassAccessor("vectorwing.farmersdelight.common.loot.modifier.PastrySlicingModifier")
public class PastrySlicingModifier extends GlobalLootModifier implements IGlobalLootModifierAccessor {
   @FieldAccessor
   private Item pastrySlice;

   public PastrySlicingModifier(LootModifier parent) {
      super(parent);
   }

   @Override
   public Optional<ILootModifier<?>> getLootModifier(IServerUtils utils, ILootTableIdConditionPredicate predicate) {
      List<LootItemCondition> conditionList = Arrays.asList(this.conditions);
      return GlobalLootModifierUtils.getLootModifier(conditionList, c -> {
         EnchantedRanges chance = NodeUtils.getEnchantedChance(utils, c, 1.0F);
         EnchantedRanges count = new EnchantedRanges(1.0F, 7.0F);
         TooltipBuilder tooltip = EntryTooltipUtils.getTooltip(utils, 0, chance, count, Collections.emptyList(), c);
         IDataNode node = new ItemNode(1.0F, new RangeValue(1.0F, 7.0F), this.pastrySlice.getDefaultInstance(), tooltip.build(), Collections.emptyList(), c);
         return Collections.singletonList(new IOperation.AddOperation(itemStack -> true, node));
      }, predicate);
   }
}
