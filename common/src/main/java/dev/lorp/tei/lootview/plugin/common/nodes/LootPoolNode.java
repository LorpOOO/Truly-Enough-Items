package dev.lorp.tei.lootview.plugin.common.nodes;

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

public class LootPoolNode extends ListNode {
   public static final ResourceLocation ID = Utils.modLoc("loot_pool");
   private final TooltipNode tooltip;

   public LootPoolNode(List<IDataNode> children, TooltipNode tooltip) {
      children.forEach(this::addChildren);
      this.tooltip = tooltip;
   }

   public LootPoolNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
      this.tooltip = utils.getTooltipCache().getNodeById(buf.readVarInt());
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
