package dev.lorp.tei.lootview.plugin.common.trades;

import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.Utils;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.api.ListNode;
import dev.lorp.tei.lootview.language.Lang;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class TradeLevelNode extends ListNode {
   public static final ResourceLocation ID = Utils.modLoc("trade_level");
   public final int level;
   @Nullable
   private TooltipNode tooltip;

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
      this.tooltip = TooltipBuilder.value(this.level).key(Lang.Value.LEVEL).build(utils.getTooltipCache());
   }

   public void encodeNode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      buf.writeInt(this.level);
   }

   @NotNull
   @Override
   public TooltipNode getTooltip() {
      return this.tooltip != null ? this.tooltip : TooltipBuilder.value(this.level).build(Lang.Value.LEVEL);
   }

   @NotNull
   @Override
   public ResourceLocation getId() {
      return ID;
   }
}
