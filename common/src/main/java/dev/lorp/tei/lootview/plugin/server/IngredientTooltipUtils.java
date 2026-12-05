package dev.lorp.tei.lootview.plugin.server;

import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Ingredient.ItemValue;
import net.minecraft.world.item.crafting.Ingredient.TagValue;
import net.minecraft.world.item.crafting.Ingredient.Value;
import org.jetbrains.annotations.NotNull;

public class IngredientTooltipUtils {
   @NotNull
   public static TooltipBuilder getIngredientTooltip(IServerUtils utils, Ingredient ingredient) {
      return TooltipBuilder.array(b -> {
         for (Value value : ingredient.values) {
            if (value instanceof ItemValue itemValue) {
               b.add(utils.getValueTooltip(utils, itemValue.item()).build(Lang.Branch.ITEM));
            } else if (value instanceof TagValue tagValue) {
               b.add(utils.getValueTooltip(utils, tagValue.tag()).build(Lang.Value.TAG));
            } else {
               b.add(TooltipBuilder.error(value.getClass().getSimpleName()).build());
            }
         }
      }).key(Lang.Branch.ITEMS);
   }
}
