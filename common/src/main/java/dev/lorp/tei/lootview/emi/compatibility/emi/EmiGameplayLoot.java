package dev.lorp.tei.lootview.emi.compatibility.emi;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.Rect;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.compatibility.common.AbstractScrollWidget;
import dev.lorp.tei.lootview.compatibility.common.GenericUtils;
import dev.lorp.tei.lootview.plugin.client.widget.LootTableWidget;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.TextWidget;
import dev.emi.emi.api.widget.TooltipWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.Collections;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import oshi.util.tuples.Triplet;

public class EmiGameplayLoot extends EmiBaseLoot {
   private final ResourceLocation location;

   public EmiGameplayLoot(EmiRecipeCategory category, ResourceLocation id, IDataNode lootTable, List<ItemStack> outputs) {
      super(category, id, lootTable, 0, 10, Collections.emptyList(), outputs);
      this.location = id;
   }

   @Override
   public int getDisplayHeight() {
      return 10 + this.getItemsHeight();
   }

   @Override
   protected List<Widget> getAdditionalWidgets(WidgetHolder widgetHolder) {
      Triplet<Component, Component, Rect> title = GenericUtils.prepareGameplayTitle(
         this.location, widgetHolder.getWidth() - AbstractScrollWidget.getScrollbarExtraWidth()
      );
      Rect rect = (Rect)title.getC();
      return List.of(
         new TextWidget(((Component)title.getA()).getVisualOrderText(), 0, 0, 0, false),
         new EmiGameplayLoot.TitleWidget(new Bounds(rect.x(), rect.y(), rect.width(), rect.height()), (Component)title.getB())
      );
   }

   @Override
   IWidget getRootWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      return new LootTableWidget(utils, entry, rect, maxWidth);
   }

   private static class TitleWidget extends TooltipWidget {
      public TitleWidget(Bounds bounds, Component component) {
         super(getTooltipSupplier(bounds, component), 0, 0, bounds.width(), bounds.height());
      }

      @NotNull
      private static BiFunction<Integer, Integer, List<ClientTooltipComponent>> getTooltipSupplier(Bounds bounds, Component component) {
         return (mx, my) -> bounds.contains(mx, my) ? List.of(ClientTooltipComponent.create(component.getVisualOrderText())) : List.of();
      }
   }
}
