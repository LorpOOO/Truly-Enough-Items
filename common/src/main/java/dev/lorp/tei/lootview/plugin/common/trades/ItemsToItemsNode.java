package dev.lorp.tei.lootview.plugin.common.trades;

import com.mojang.datafixers.util.Either;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.Utils;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.api.ListNode;
import dev.lorp.tei.lootview.language.Lang;
import dev.lorp.tei.lootview.plugin.common.nodes.ItemNode;
import java.util.Collections;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.NotNull;

public class ItemsToItemsNode extends ListNode {
   public static final ResourceLocation ID = Utils.modLoc("items_to_items");
   private final TooltipNode tooltip;

   public ItemsToItemsNode(
      IServerUtils utils,
      Either<ItemStack, TagKey<? extends ItemLike>> input1,
      RangeValue input1Count,
      Either<ItemStack, TagKey<? extends ItemLike>> output,
      RangeValue outputCount,
      int maxUses,
      int xp,
      float priceMultiplier,
      TooltipNode condition
   ) {
      this(utils, input1, input1Count, Either.left(ItemStack.EMPTY), new RangeValue(1.0F), output, outputCount, maxUses, xp, priceMultiplier, condition);
   }

   public ItemsToItemsNode(
      IServerUtils utils,
      Either<ItemStack, TagKey<? extends ItemLike>> input1,
      RangeValue input1Count,
      Either<ItemStack, TagKey<? extends ItemLike>> input2,
      RangeValue input2Count,
      Either<ItemStack, TagKey<? extends ItemLike>> output,
      RangeValue outputCount,
      int maxUses,
      int xp,
      float priceMultiplier,
      TooltipNode condition
   ) {
      this(
         utils,
         input1,
         input1Count,
         TooltipNode.empty(),
         input2,
         input2Count,
         TooltipNode.empty(),
         output,
         outputCount,
         TooltipNode.empty(),
         maxUses,
         xp,
         priceMultiplier,
         condition
      );
   }

   public ItemsToItemsNode(
      IServerUtils utils,
      Either<ItemStack, TagKey<? extends ItemLike>> input1,
      RangeValue input1Count,
      TooltipNode input1Condition,
      Either<ItemStack, TagKey<? extends ItemLike>> input2,
      RangeValue input2Count,
      TooltipNode input2Condition,
      Either<ItemStack, TagKey<? extends ItemLike>> output,
      RangeValue outputCount,
      TooltipNode outputCondition,
      int maxUses,
      int xp,
      float priceMultiplier,
      TooltipNode condition
   ) {
      this.addChildren(getChildren(input1, input1Count, input1Condition));
      this.addChildren(getChildren(input2, input2Count, input2Condition));
      this.addChildren(getChildren(output, outputCount, outputCondition));
      this.tooltip = TooltipBuilder.array(
            b -> b.add(condition)
                  .add(utils.getValueTooltip(utils, Integer.valueOf(maxUses)).build(Lang.Value.USES))
                  .add(utils.getValueTooltip(utils, Integer.valueOf(xp)).build(Lang.Value.XP))
                  .add(utils.getValueTooltip(utils, Float.valueOf(priceMultiplier)).build(Lang.Value.PRICE_MULTIPLIER))
         )
         .build();
   }

   public ItemsToItemsNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      super(utils, buf);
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

   public void encodeNode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      buf.writeVarInt(utils.getTooltipCache().getNodeId(this.tooltip));
   }

   private static IDataNode getChildren(Either<ItemStack, TagKey<? extends ItemLike>> item, RangeValue count, TooltipNode condition) {
      return (IDataNode)item.map(
         i -> new ItemNode(1.0F, count, i, condition, Collections.emptyList(), Collections.emptyList()),
         t -> new ItemNode(1.0F, count, t, condition, Collections.emptyList(), Collections.emptyList())
      );
   }
}
