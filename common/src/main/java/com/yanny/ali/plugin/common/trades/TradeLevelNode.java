package com.yanny.ali.plugin.common.trades;

import com.yanny.aci.tooltip.TooltipBuilder;
import com.yanny.aci.tooltip.TooltipNode;
import com.yanny.ali.Utils;
import com.yanny.ali.api.IClientUtils;
import com.yanny.ali.api.IServerUtils;
import com.yanny.ali.api.ListNode;
import com.yanny.ali.language.Lang;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import org.jetbrains.annotations.NotNull;

public class TradeLevelNode extends ListNode {
   public static final ResourceLocation ID = Utils.modLoc("trade_level");
   public final int level;

   public TradeLevelNode(IServerUtils utils, int level, ItemListing[] itemListings) {
      this.level = level;

      for (ItemListing itemListing : itemListings) {
         if (itemListing != null) {
            this.addChildren(utils.getItemListing(utils, itemListing, TooltipNode.empty()));
         }
      }
   }

   public TradeLevelNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
      this.level = buf.readInt();
   }

   public void encodeNode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      buf.writeInt(this.level);
   }

   @NotNull
   @Override
   public TooltipNode getTooltip() {
      return TooltipBuilder.value(this.level).build(Lang.Value.LEVEL);
   }

   @NotNull
   @Override
   public ResourceLocation getId() {
      return ID;
   }
}
