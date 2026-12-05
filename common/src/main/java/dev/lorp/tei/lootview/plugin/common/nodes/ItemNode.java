package dev.lorp.tei.lootview.plugin.common.nodes;

import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.Utils;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IItemNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public class ItemNode implements IDataNode, IItemNode {
   public static final ResourceLocation ID = Utils.modLoc("item");
   private static final Logger LOGGER = LogUtils.getLogger();
   private static final StreamCodec<RegistryFriendlyByteBuf, TagKey<Item>> ITEM_TAG_STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(
      TagKey.codec(Registries.ITEM)
   );
   private static final StreamCodec<RegistryFriendlyByteBuf, TagKey<Block>> BLOCK_TAG_STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(
      TagKey.codec(Registries.BLOCK)
   );
   private static final StreamCodec<RegistryFriendlyByteBuf, TagKey<? extends ItemLike>> ITEM_LIKE_TAG_CODEC = new StreamCodec<RegistryFriendlyByteBuf, TagKey<? extends ItemLike>>() {
      @NotNull
      public TagKey<? extends ItemLike> decode(RegistryFriendlyByteBuf buf) {
         boolean isItem = buf.readBoolean();
         return isItem ? (TagKey)ItemNode.ITEM_TAG_STREAM_CODEC.decode(buf) : (TagKey)ItemNode.BLOCK_TAG_STREAM_CODEC.decode(buf);
      }

      public void encode(RegistryFriendlyByteBuf buf, TagKey<? extends ItemLike> tag) {
         if (tag.registry().equals(Registries.ITEM)) {
            buf.writeBoolean(true);
            ItemNode.ITEM_TAG_STREAM_CODEC.encode(buf, (TagKey)tag);
         } else {
            if (!tag.registry().equals(Registries.BLOCK)) {
               throw new IllegalArgumentException("Unsupported TagKey registry: " + tag.registry());
            }

            buf.writeBoolean(false);
            ItemNode.BLOCK_TAG_STREAM_CODEC.encode(buf, (TagKey)tag);
         }
      }
   };
   private static final StreamCodec<RegistryFriendlyByteBuf, Either<ItemStack, TagKey<? extends ItemLike>>> EITHER_CODEC = ByteBufCodecs.either(
      ItemStack.OPTIONAL_STREAM_CODEC, ITEM_LIKE_TAG_CODEC
   );
   private final TooltipNode tooltip;
   private final List<LootItemCondition> conditions;
   private final List<LootItemFunction> functions;
   private final Either<ItemStack, TagKey<? extends ItemLike>> item;
   private final RangeValue count;
   private final float chance;

   public ItemNode(float chance, RangeValue count, ItemStack item, TooltipNode tooltip, List<LootItemFunction> functions, List<LootItemCondition> conditions) {
      this(chance, count, Either.left(item), tooltip, functions, conditions);
   }

   public ItemNode(
      float chance, RangeValue count, TagKey<? extends ItemLike> tag, TooltipNode tooltip, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      this(chance, count, Either.right(tag), tooltip, functions, conditions);
   }

   public ItemNode(
      float chance,
      RangeValue count,
      Either<ItemStack, TagKey<? extends ItemLike>> item,
      TooltipNode tooltip,
      List<LootItemFunction> functions,
      List<LootItemCondition> conditions
   ) {
      this.chance = chance;
      this.count = count.clamp(0.0F, 9999.0F);
      this.item = item;
      this.tooltip = tooltip;
      this.functions = functions;
      this.conditions = conditions;
   }

   public ItemNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      this.item = (Either<ItemStack, TagKey<? extends ItemLike>>)EITHER_CODEC.decode(buf);
      this.tooltip = utils.getTooltipCache().getNodeById(buf.readVarInt());
      this.count = new RangeValue(buf);
      this.chance = buf.readFloat();
      this.conditions = Collections.emptyList();
      this.functions = Collections.emptyList();
   }

   @NotNull
   @Override
   public Either<ItemStack, TagKey<? extends ItemLike>> getModifiedItem() {
      return this.item;
   }

   @NotNull
   @Override
   public List<LootItemCondition> getConditions() {
      return this.conditions;
   }

   @NotNull
   @Override
   public List<LootItemFunction> getFunctions() {
      return this.functions;
   }

   @NotNull
   @Override
   public RangeValue getCount() {
      return this.count;
   }

   @Override
   public float getChance() {
      return this.chance;
   }

   public void encode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      int index = buf.writerIndex();

      try {
         EITHER_CODEC.encode(buf, this.item);
      } catch (Throwable var5) {
         buf.writerIndex(index);
         EITHER_CODEC.encode(buf, Either.left(ItemStack.EMPTY));
         LOGGER.warn(
            "Failed to encode {}/{}",
            new Object[]{BuiltInRegistries.ITEM.getKey(this.item.left().<Item>map(ItemStack::getItem).orElse(Items.AIR)), this.item.right().orElse(null), var5}
         );
      }

      buf.writeVarInt(utils.getTooltipCache().getNodeId(this.tooltip));
      this.count.encode(buf);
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
}
