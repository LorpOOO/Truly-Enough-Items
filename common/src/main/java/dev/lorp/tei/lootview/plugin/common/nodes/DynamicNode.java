package dev.lorp.tei.lootview.plugin.common.nodes;

import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.Utils;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class DynamicNode implements IDataNode {
   public static final ResourceLocation ID = Utils.modLoc("dynamic");
   private final TooltipNode tooltip;
   private final float chance;

   public DynamicNode(float chance, TooltipNode tooltip) {
      this.chance = chance;
      this.tooltip = tooltip;
   }

   public DynamicNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      this.tooltip = utils.getTooltipCache().getNodeById(buf.readVarInt());
      this.chance = buf.readFloat();
   }

   public void encode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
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
