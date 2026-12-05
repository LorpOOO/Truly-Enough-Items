package dev.lorp.tei.lootview.emi.compatibility.emi;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.plugin.client.widget.LootTableWidget;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.Collections;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;

public class EmiBlockLoot extends EmiBaseLoot {
   private final Block block;
   private final boolean isSpecial;

   public EmiBlockLoot(EmiRecipeCategory category, ResourceLocation id, Block block, IDataNode lootTable, List<ItemStack> outputs) {
      super(category, id, lootTable, 0, !(block instanceof BushBlock) && block.asItem() != Items.AIR ? 22 : 30, Collections.emptyList(), outputs);
      this.block = block;
      this.isSpecial = block instanceof BushBlock || block.asItem() == Items.AIR;
      this.inputs = List.of(EmiStack.of(block));
   }

   @Override
   public int getDisplayHeight() {
      return (this.isSpecial ? 30 : 22) + this.getItemsHeight();
   }

   @Override
   protected List<Widget> getAdditionalWidgets(WidgetHolder widgetHolder) {
      return this.isSpecial
         ? List.of(new EmiBlockSlotWidget(this.block, CATEGORY_WIDTH / 2 - 13, 0))
         : List.of(new SlotWidget(this.inputs.getFirst(), CATEGORY_WIDTH / 2 - 9, 0));
   }

   @Override
   IWidget getRootWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      return new LootTableWidget(utils, entry, rect, maxWidth);
   }
}
