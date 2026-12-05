package dev.lorp.tei.lootview.plugin.common.trades;

import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import java.util.ArrayList;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.npc.VillagerTrades.EmeraldsForVillagerTypeItem;
import net.minecraft.world.entity.npc.VillagerTrades.ItemsForEmeralds;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import oshi.util.tuples.Pair;

public class EmeraldsForVillagerTypeItemNode extends SubTradesNode<EmeraldsForVillagerTypeItem> {
   public EmeraldsForVillagerTypeItemNode(IServerUtils utils, EmeraldsForVillagerTypeItem listing, TooltipNode conditions) {
      super(utils, listing, conditions);
   }

   public List<IDataNode> getSubTrades(IServerUtils utils, EmeraldsForVillagerTypeItem listing) {
      List<IDataNode> nodes = new ArrayList<>();

      for (Entry<VillagerType, Item> entry : listing.trades.entrySet()) {
         VillagerType type = entry.getKey();
         Item item = entry.getValue();
         TooltipNode cond = utils.getValueTooltip(utils, type.toString()).build(Lang.Value.VILLAGER_TYPE);
         nodes.add(utils.getItemListing(utils, new ItemsForEmeralds(new ItemStack(item), listing.cost, 1, listing.maxUses, listing.villagerXp, 0.05F), cond));
      }

      return nodes;
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, EmeraldsForVillagerTypeItem listing) {
      return new Pair(List.of(Items.EMERALD), listing.trades.values().stream().toList());
   }
}
