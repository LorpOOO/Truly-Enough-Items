package dev.lorp.tei.lootview.neoforge.plugin.mods.farmers_delight;

import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import dev.lorp.tei.lootview.plugin.mods.ClassAccessor;
import dev.lorp.tei.lootview.plugin.mods.ConditionalFunction;
import dev.lorp.tei.lootview.plugin.mods.IFunctionTooltip;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;

@ClassAccessor("vectorwing.farmersdelight.common.loot.function.CopySkilletFunction")
public class CopySkilletFunction extends ConditionalFunction implements IFunctionTooltip {
   public CopySkilletFunction(LootItemConditionalFunction conditionalFunction) {
      super(conditionalFunction);
   }

   @Override
   public TooltipBuilder getTooltip(IServerUtils utils) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, this.predicates).build(Lang.Branch.CONDITIONS))).key(Lang.Functions.COPY_SKILLET);
   }
}
