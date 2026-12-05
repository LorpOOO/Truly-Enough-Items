package dev.lorp.tei.lootview.plugin.common.trades;

import com.mojang.datafixers.util.Either;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import dev.lorp.tei.lootview.plugin.server.DataComponentTooltipUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.npc.VillagerTrades.DyedArmorForEmeralds;
import net.minecraft.world.entity.npc.VillagerTrades.EmeraldForItems;
import net.minecraft.world.entity.npc.VillagerTrades.EnchantBookForEmeralds;
import net.minecraft.world.entity.npc.VillagerTrades.EnchantedItemForEmeralds;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.entity.npc.VillagerTrades.ItemsAndEmeraldsToItems;
import net.minecraft.world.entity.npc.VillagerTrades.ItemsForEmeralds;
import net.minecraft.world.entity.npc.VillagerTrades.SuspiciousStewForEmerald;
import net.minecraft.world.entity.npc.VillagerTrades.TippedArrowForItemsAndEmeralds;
import net.minecraft.world.entity.npc.VillagerTrades.TreasureMapForEmeralds;
import net.minecraft.world.entity.npc.VillagerTrades.TypeSpecificTrade;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import org.jetbrains.annotations.NotNull;
import oshi.util.tuples.Pair;

public class TradeUtils {
   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, MerchantOffer offer, TooltipNode condition) {
      return new ItemsToItemsNode(
         utils,
         Either.left(offer.getBaseCostA()),
         new RangeValue((float)offer.getBaseCostA().getCount()),
         Either.left(offer.getCostB()),
         new RangeValue((float)offer.getCostB().getCount()),
         Either.left(offer.getResult()),
         new RangeValue((float)offer.getResult().getCount()),
         offer.getMaxUses(),
         offer.getXp(),
         offer.getPriceMultiplier(),
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, DyedArmorForEmeralds listing, TooltipNode condition) {
      return new ItemsToItemsNode(
         utils,
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue((float)listing.value),
         TooltipNode.empty(),
         Either.left(ItemStack.EMPTY),
         new RangeValue(1.0F),
         TooltipNode.empty(),
         Either.left(listing.item.getDefaultInstance()),
         new RangeValue(1.0F),
         TooltipBuilder.keyOnly(Lang.Functions.DYED_RANDOMLY).build(),
         listing.maxUses,
         listing.villagerXp,
         0.2F,
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, EmeraldForItems listing, TooltipNode condition) {
      return new ItemsToItemsNode(
         utils,
         Either.left(listing.itemStack.itemStack()),
         new RangeValue((float)listing.itemStack.count()),
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue(1.0F),
         listing.maxUses,
         listing.villagerXp,
         listing.priceMultiplier,
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, EnchantBookForEmeralds listing, TooltipNode condition) {
      return new ItemsToItemsNode(
         utils,
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue(5.0F, 64.0F),
         TooltipNode.empty(),
         Either.left(ItemStack.EMPTY),
         new RangeValue(1.0F),
         TooltipNode.empty(),
         Either.left(Items.ENCHANTED_BOOK.getDefaultInstance()),
         new RangeValue(1.0F),
         TooltipBuilder.keyOnly(Lang.Functions.ENCHANT_RANDOMLY).build(),
         12,
         listing.villagerXp,
         0.2F,
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, EnchantedItemForEmeralds listing, TooltipNode condition) {
      TooltipNode tooltip = TooltipBuilder.branch(
            b -> b.add(utils.getValueTooltip(utils, UniformGenerator.between(5.0F, 19.0F)).build(Lang.Value.LEVELS))
                  .add(utils.getValueTooltip(utils, Boolean.valueOf(false)).build(Lang.Value.TREASURE))
         )
         .build(Lang.Functions.ENCHANT_WITH_LEVELS);
      return new ItemsToItemsNode(
         utils,
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue((float)(listing.baseEmeraldCost + 5), (float)(listing.baseEmeraldCost + 19)),
         TooltipNode.empty(),
         Either.left(ItemStack.EMPTY),
         new RangeValue(1.0F),
         TooltipNode.empty(),
         Either.left(listing.itemStack),
         new RangeValue(1.0F),
         tooltip,
         listing.maxUses,
         listing.villagerXp,
         listing.priceMultiplier,
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, ItemsAndEmeraldsToItems listing, TooltipNode condition) {
      return new ItemsToItemsNode(
         utils,
         Either.left(listing.fromItem.itemStack()),
         new RangeValue((float)listing.fromItem.count()),
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue((float)listing.emeraldCost),
         Either.left(listing.toItem),
         new RangeValue((float)listing.toItem.getCount()),
         listing.maxUses,
         listing.villagerXp,
         listing.priceMultiplier,
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, ItemsForEmeralds listing, TooltipNode condition) {
      return new ItemsToItemsNode(
         utils,
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue((float)listing.emeraldCost),
         Either.left(listing.itemStack),
         new RangeValue((float)listing.itemStack.getCount()),
         listing.maxUses,
         listing.villagerXp,
         listing.priceMultiplier,
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, SuspiciousStewForEmerald listing, TooltipNode condition) {
      ItemStack stew = Items.SUSPICIOUS_STEW.getDefaultInstance();
      stew.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, listing.effects);
      return new ItemsToItemsNode(
         utils,
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue(1.0F),
         TooltipNode.empty(),
         Either.left(ItemStack.EMPTY),
         new RangeValue(1.0F),
         TooltipNode.empty(),
         Either.left(stew),
         new RangeValue(1.0F),
         DataComponentTooltipUtils.getSuspiciousStewEffectsTooltip(utils, listing.effects).build(),
         12,
         listing.xp,
         listing.priceMultiplier,
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, TippedArrowForItemsAndEmeralds listing, TooltipNode condition) {
      return new ItemsToItemsNode(
         utils,
         Either.left(listing.fromItem.getDefaultInstance()),
         new RangeValue((float)listing.fromCount),
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue((float)listing.emeraldCost),
         Either.left(listing.toItem),
         new RangeValue((float)listing.toCount),
         listing.maxUses,
         listing.villagerXp,
         listing.priceMultiplier,
         condition
      );
   }

   @NotNull
   public static ItemsToItemsNode getNode(IServerUtils utils, TreasureMapForEmeralds listing, TooltipNode condition) {
      ItemStack map = Items.MAP.getDefaultInstance();
      map.set(DataComponents.ITEM_NAME, Component.translatable(listing.displayName));
      return new ItemsToItemsNode(
         utils,
         Either.left(Items.EMERALD.getDefaultInstance()),
         new RangeValue((float)listing.emeraldCost),
         TooltipNode.empty(),
         Either.left(Items.COMPASS.getDefaultInstance()),
         new RangeValue(1.0F),
         TooltipNode.empty(),
         Either.left(map),
         new RangeValue(1.0F),
         TooltipBuilder.array(
               b -> b.add(utils.getValueTooltip(utils, listing.destination).build(Lang.Value.DESTINATION))
                     .add(utils.getValueTooltip(utils, listing.destinationType).build(Lang.Value.MAP_DECORATION))
            )
            .build(),
         listing.maxUses,
         listing.villagerXp,
         0.2F,
         condition
      );
   }

   @NotNull
   public static SubTradesNode<TypeSpecificTrade> getNode(IServerUtils utils, TypeSpecificTrade listing, TooltipNode condition) {
      return new SubTradesNode<TypeSpecificTrade>(utils, listing, condition) {
         public List<IDataNode> getSubTrades(IServerUtils utils, TypeSpecificTrade listing) {
            List<IDataNode> nodes = new ArrayList<>();

            for (Entry<VillagerType, ItemListing> entry : listing.trades().entrySet()) {
               VillagerType type = entry.getKey();
               TooltipNode cond = utils.getValueTooltip(utils, type.toString()).build(Lang.Value.VILLAGER_TYPE);
               nodes.add(utils.getItemListing(utils, entry.getValue(), cond));
            }

            return nodes;
         }
      };
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, MerchantOffer offer) {
      return new Pair(List.of(offer.getBaseCostA().getItem(), offer.getCostB().getItem()), List.of(offer.getResult().getItem()));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, DyedArmorForEmeralds listing) {
      return new Pair(List.of(Items.EMERALD), List.of(listing.item));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, EmeraldForItems listing) {
      return new Pair(List.of(listing.itemStack.itemStack().getItem()), List.of(Items.EMERALD));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, EnchantBookForEmeralds ignoredListing) {
      return new Pair(List.of(Items.EMERALD), List.of(Items.ENCHANTED_BOOK));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, EnchantedItemForEmeralds listing) {
      return new Pair(List.of(Items.EMERALD), List.of(listing.itemStack.getItem()));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, ItemsAndEmeraldsToItems listing) {
      return new Pair(List.of(Items.EMERALD, listing.fromItem.itemStack().getItem()), List.of(listing.toItem.getItem()));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, ItemsForEmeralds listing) {
      return new Pair(List.of(Items.EMERALD), List.of(listing.itemStack.getItem()));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, SuspiciousStewForEmerald ignoredListing) {
      return new Pair(List.of(Items.EMERALD), List.of(Items.SUSPICIOUS_STEW));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, TippedArrowForItemsAndEmeralds listing) {
      return new Pair(List.of(Items.EMERALD, listing.fromItem), List.of(Items.TIPPED_ARROW));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils ignoredUtils, TreasureMapForEmeralds ignoredListing) {
      return new Pair(List.of(Items.EMERALD, Items.COMPASS), List.of(Items.MAP));
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectItems(IServerUtils utils, TypeSpecificTrade listing) {
      Pair<List<Item>, List<Item>> result = new Pair(new ArrayList(), new ArrayList());

      for (ItemListing itemListing : listing.trades().values()) {
         Pair<List<Item>, List<Item>> pair = utils.collectItems(utils, itemListing);
         ((List)result.getA()).addAll((Collection)pair.getA());
         ((List)result.getB()).addAll((Collection)pair.getB());
      }

      return result;
   }
}
