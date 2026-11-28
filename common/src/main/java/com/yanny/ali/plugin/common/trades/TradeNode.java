package com.yanny.ali.plugin.common.trades;

import com.yanny.aci.tooltip.TooltipNode;
import com.yanny.ali.Utils;
import com.yanny.ali.api.IClientUtils;
import com.yanny.ali.api.IServerUtils;
import com.yanny.ali.api.ListNode;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry;
import java.util.Comparator;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import org.jetbrains.annotations.NotNull;

public class TradeNode extends ListNode {
   public static final ResourceLocation ID = Utils.modLoc("trade");

   public TradeNode(IServerUtils utils, Int2ObjectMap<ItemListing[]> itemListingMap) {
      for (Entry<ItemListing[]> entry : itemListingMap.int2ObjectEntrySet().stream().sorted(Comparator.comparingInt(Entry::getIntKey)).toList()) {
         if (((ItemListing[])entry.getValue()).length > 0) {
            this.addChildren(new TradeLevelNode(utils, entry.getIntKey(), (ItemListing[])entry.getValue()));
         }
      }
   }

   public TradeNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
   }

   public void encodeNode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
   }

   @NotNull
   @Override
   public TooltipNode getTooltip() {
      return TooltipNode.empty();
   }

   @NotNull
   @Override
   public ResourceLocation getId() {
      return ID;
   }
}
