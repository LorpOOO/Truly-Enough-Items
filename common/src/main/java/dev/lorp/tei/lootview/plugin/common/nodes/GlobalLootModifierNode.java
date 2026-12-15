package dev.lorp.tei.lootview.plugin.common.nodes;

import com.mojang.datafixers.util.Either;
import dev.lorp.tei.lootview.core.api.RangeValue;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.Utils;
import dev.lorp.tei.lootview.api.IClientUtils;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IItemNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.NotNull;

/**
 * A mod's loot rule TEI has no dedicated support for. Besides the rule's tooltip it carries the items found in the
 * rule's own data, so they are shown as items (with the rule in their tooltip) instead of an unexplained marker.
 */
public class GlobalLootModifierNode implements IDataNode {
   public static final ResourceLocation ID = Utils.modLoc("glm");
   private final TooltipNode tooltip;
   private final List<Item> items;

   public GlobalLootModifierNode(TooltipNode tooltip) {
      this(tooltip, List.of());
   }

   public GlobalLootModifierNode(TooltipNode tooltip, List<Item> items) {
      this.tooltip = tooltip;
      this.items = List.copyOf(items);
   }

   public GlobalLootModifierNode(IClientUtils utils, RegistryFriendlyByteBuf buf) {
      this.tooltip = utils.getTooltipCache().getNodeById(buf.readVarInt());
      int n = buf.readVarInt();
      List<Item> read = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         Item item = BuiltInRegistries.ITEM.get(buf.readResourceLocation());
         if (item != Items.AIR) {
            read.add(item);
         }
      }

      this.items = List.copyOf(read);
   }

   @NotNull
   @Override
   public TooltipNode getTooltip() {
      return this.tooltip;
   }

   public List<Item> items() {
      return this.items;
   }

   /** One of the rule's items as a slot: the rule is its tooltip. */
   public IDataNode itemNode(Item item) {
      return new GlobalLootModifierNode.RuleItem(this.tooltip, new ItemStack(item));
   }

   @NotNull
   @Override
   public ResourceLocation getId() {
      return ID;
   }

   public void encode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
      buf.writeVarInt(utils.getTooltipCache().getNodeId(this.tooltip));
      buf.writeVarInt(this.items.size());

      for (Item item : this.items) {
         buf.writeResourceLocation(BuiltInRegistries.ITEM.getKey(item));
      }
   }

   private record RuleItem(TooltipNode tooltip, ItemStack stack) implements IDataNode, IItemNode {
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

      @NotNull
      @Override
      public Either<ItemStack, TagKey<? extends ItemLike>> getModifiedItem() {
         return Either.left(this.stack);
      }

      @NotNull
      @Override
      public List<LootItemCondition> getConditions() {
         return List.of();
      }

      @NotNull
      @Override
      public List<LootItemFunction> getFunctions() {
         return List.of();
      }

      @NotNull
      @Override
      public RangeValue getCount() {
         return new RangeValue(1.0F);
      }

      @Override
      public float getChance() {
         return 100.0F;
      }

      @Override
      public void encode(IServerUtils utils, RegistryFriendlyByteBuf buf) {
         // Client-side only: built from an already decoded rule, never sent.
         throw new UnsupportedOperationException();
      }
   }
}
