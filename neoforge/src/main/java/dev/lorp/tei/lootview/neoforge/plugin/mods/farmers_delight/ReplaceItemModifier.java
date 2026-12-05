package dev.lorp.tei.lootview.neoforge.plugin.mods.farmers_delight;

import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IItemNode;
import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IOperation;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.neoforge.plugin.GlobalLootModifier;
import dev.lorp.tei.lootview.plugin.common.NodeUtils;
import dev.lorp.tei.lootview.plugin.common.nodes.ItemNode;
import dev.lorp.tei.lootview.plugin.common.nodes.ModifiedNode;
import dev.lorp.tei.lootview.plugin.glm.GlobalLootModifierUtils;
import dev.lorp.tei.lootview.plugin.glm.IGlobalLootModifierAccessor;
import dev.lorp.tei.lootview.plugin.glm.ILootTableIdConditionPredicate;
import dev.lorp.tei.lootview.plugin.mods.ClassAccessor;
import dev.lorp.tei.lootview.plugin.mods.FieldAccessor;
import dev.lorp.tei.lootview.plugin.server.EnchantedRanges;
import dev.lorp.tei.lootview.plugin.server.EntryTooltipUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.LootModifier;

@ClassAccessor("vectorwing.farmersdelight.common.loot.modifier.ReplaceItemModifier")
public class ReplaceItemModifier extends GlobalLootModifier implements IGlobalLootModifierAccessor {
   @FieldAccessor
   private Item removedItem;
   @FieldAccessor
   private Item addedItem;
   @FieldAccessor
   private int addedCount;

   public ReplaceItemModifier(LootModifier parent) {
      super(parent);
   }

   @Override
   public Optional<ILootModifier<?>> getLootModifier(IServerUtils utils, ILootTableIdConditionPredicate predicate) {
      List<LootItemCondition> conditionList = Arrays.asList(this.conditions);
      return GlobalLootModifierUtils.getLootModifier(
         conditionList,
         c -> {
            Function<IDataNode, List<IDataNode>> factory = src -> {
               List<IDataNode> nodes = new ArrayList<>();
               IItemNode node = (IItemNode)src;
               List<LootItemCondition> allConditions = Stream.concat(c.stream(), node.getConditions().stream()).toList();
               EnchantedRanges chance = NodeUtils.getEnchantedChance(utils, allConditions, 1.0F);
               EnchantedRanges count = NodeUtils.getEnchantedCount(utils, Collections.emptyList());
               TooltipBuilder tooltip = EntryTooltipUtils.getTooltip(utils, 0, chance, count, Collections.emptyList(), allConditions);
               if (!c.isEmpty()) {
                  nodes.add(
                     new ModifiedNode(
                        utils,
                        src,
                        new ItemNode(
                           1.0F,
                           new RangeValue((float)this.addedCount),
                           this.addedItem.getDefaultInstance(),
                           tooltip.build(),
                           Collections.emptyList(),
                           allConditions
                        )
                     )
                  );
               } else {
                  nodes.add(
                     new ItemNode(
                        1.0F,
                        new RangeValue((float)this.addedCount),
                        this.addedItem.getDefaultInstance(),
                        tooltip.build(),
                        Collections.emptyList(),
                        allConditions
                     )
                  );
               }

               return nodes;
            };
            return Collections.singletonList(new IOperation.ReplaceOperation(itemStack -> itemStack.getItem().equals(this.removedItem), factory));
         },
         predicate
      );
   }
}
