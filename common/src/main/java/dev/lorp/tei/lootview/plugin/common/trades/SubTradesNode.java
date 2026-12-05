package dev.lorp.tei.lootview.plugin.common.trades;

import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.Utils;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.api.ListNode;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class SubTradesNode<T> extends ListNode {
   public static final ResourceLocation ID = Utils.modLoc("sub_trades");
   private final TooltipNode tooltip;

   public SubTradesNode(IServerUtils utils, T listing, TooltipNode condition) {
      this.tooltip = condition;

      for (IDataNode subTrade : this.getSubTrades(utils, listing)) {
         this.addChildren(subTrade);
      }
   }

   public SubTradesNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
      this.tooltip = utils.getTooltipCache().getNodeById(buf.readVarInt());
   }

   public List<IDataNode> getSubTrades(IServerUtils ignoredUtils, T ignoredListing) {
      throw new IllegalStateException("Must be overridden");
   }

   public void encodeNode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      buf.writeVarInt(utils.getTooltipCache().getNodeId(this.tooltip));
   }

   @NotNull
   @Override
   public TooltipNode getTooltip() {
      return this.tooltip;
   }

   @NotNull
   @Override
   public ResourceLocation getId() {
      return ID;
   }
}
