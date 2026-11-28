package com.yanny.ali.plugin.common.nodes;

import com.yanny.aci.tooltip.TooltipNode;
import com.yanny.ali.Utils;
import com.yanny.ali.api.IClientUtils;
import com.yanny.ali.api.IDataNode;
import com.yanny.ali.api.IServerUtils;
import com.yanny.ali.api.ListNode;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class ReferenceNode extends ListNode {
   public static final ResourceLocation ID = Utils.modLoc("reference");
   private final TooltipNode tooltip;
   private final float chance;

   public ReferenceNode(List<IDataNode> children, float chance, TooltipNode tooltip) {
      children.forEach(this::addChildren);
      this.chance = chance;
      this.tooltip = tooltip;
   }

   public ReferenceNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
      this.tooltip = utils.getTooltipCache().getNodeById(buf.readVarInt());
      this.chance = buf.readFloat();
   }

   public void encodeNode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      buf.writeVarInt(utils.getTooltipCache().getNodeId(this.tooltip));
      buf.writeFloat(this.chance);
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

   @Override
   public float getChance() {
      return this.chance;
   }
}
