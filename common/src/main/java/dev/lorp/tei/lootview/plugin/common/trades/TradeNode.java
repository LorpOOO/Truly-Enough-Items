package dev.lorp.tei.lootview.plugin.common.trades;

import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.Utils;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.api.ListNode;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry;
import java.util.Comparator;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class TradeNode extends ListNode {
   public static final ResourceLocation ID = Utils.modLoc("trade");
   @Nullable
   private TooltipNode tooltip;

   public TradeNode(IServerUtils utils, Int2ObjectMap<ItemListing[]> itemListingMap) {
      for (Entry<ItemListing[]> entry : itemListingMap.int2ObjectEntrySet().stream().sorted(Comparator.comparingInt(Entry::getIntKey)).toList()) {
         if (((ItemListing[])entry.getValue()).length > 0) {
            this.addChildren(new TradeLevelNode(utils, entry.getIntKey(), (ItemListing[])entry.getValue()));
         }
      }
   }

   public TradeNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
      this.tooltip = TooltipNode.empty(utils.getTooltipCache());
   }

   public void encodeNode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
   }

   @NotNull
   @Override
   public TooltipNode getTooltip() {
      return this.tooltip != null ? this.tooltip : TooltipNode.empty();
   }

   @NotNull
   @Override
   public ResourceLocation getId() {
      return ID;
   }
}
