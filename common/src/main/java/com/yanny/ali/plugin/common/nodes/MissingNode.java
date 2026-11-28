package com.yanny.ali.plugin.common.nodes;

import com.yanny.aci.tooltip.TooltipNode;
import com.yanny.ali.Utils;
import com.yanny.ali.api.IClientUtils;
import com.yanny.ali.api.IDataNode;
import com.yanny.ali.api.IServerUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class MissingNode implements IDataNode {
   public static final ResourceLocation ID = Utils.modLoc("missing");
   private final TooltipNode tooltip;

   public MissingNode(TooltipNode tooltip) {
      this.tooltip = tooltip;
   }

   public MissingNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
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
