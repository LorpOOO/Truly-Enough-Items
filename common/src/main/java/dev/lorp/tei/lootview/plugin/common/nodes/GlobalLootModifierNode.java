package dev.lorp.tei.lootview.plugin.common.nodes;

import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.Utils;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class GlobalLootModifierNode implements IDataNode {
   public static final ResourceLocation ID = Utils.modLoc("glm");
   private final TooltipNode tooltip;

   public GlobalLootModifierNode(TooltipNode tooltip) {
      this.tooltip = tooltip;
   }

   public GlobalLootModifierNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      this.tooltip = utils.getTooltipCache().getNodeById(buf.readVarInt());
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

   public void encode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      buf.writeVarInt(utils.getTooltipCache().getNodeId(this.tooltip));
   }
}
