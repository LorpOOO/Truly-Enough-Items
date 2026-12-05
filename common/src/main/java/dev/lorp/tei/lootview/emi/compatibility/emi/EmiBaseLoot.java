package dev.lorp.tei.lootview.emi.compatibility.emi;

import com.mojang.datafixers.util.Either;
import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.Rect;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.tooltip.TooltipNodePalette;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IItemNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.compatibility.common.AbstractScrollWidget;
import dev.lorp.tei.lootview.manager.PluginManager;
import dev.lorp.tei.lootview.plugin.client.ClientUtils;
import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class EmiBaseLoot extends BasicEmiRecipe {
   static final int CATEGORY_WIDTH = 162 - AbstractScrollWidget.getScrollbarExtraWidth();
   private final Widget widget;
   private final List<EmiBaseLoot.Holder> slotWidgets = new LinkedList<>();

   public EmiBaseLoot(
      EmiRecipeCategory category, ResourceLocation id, IDataNode lootTable, int widgetX, int widgetY, List<ItemStack> inputs, List<ItemStack> outputs
   ) {
      super(
         category,
         ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "/" + id.getPath()),
         CATEGORY_WIDTH + AbstractScrollWidget.getScrollbarExtraWidth(),
         1024
      );
      RelativeRect rect = new RelativeRect(widgetX, widgetY, CATEGORY_WIDTH, 0);
      this.widget = new EmiWidgetWrapper(this.getRootWidget(this.getEmiUtils(this), lootTable, rect, CATEGORY_WIDTH));
      this.inputs.addAll(inputs.stream().map(EmiStack::of).toList());
      this.outputs.addAll(outputs.stream().map(EmiStack::of).toList());
   }

   @Override
   public void addWidgets(WidgetHolder widgetHolder) {
      Rect rect = new Rect(0, 0, CATEGORY_WIDTH + AbstractScrollWidget.getScrollbarExtraWidth(), Math.min(this.getDisplayHeight(), widgetHolder.getHeight()));
      List<Widget> widgets = new ArrayList<>();
      widgets.addAll(this.slotWidgets.stream().map(h -> {
         EmiIngredient ingredient = (EmiIngredient)h.item.map(EmiStack::of, EmiIngredient::of);
         EmiLootSlotWidget widget = new EmiLootSlotWidget(h.entry, ingredient, h.rect.getX(), h.rect.getY(), ((IItemNode)h.entry).getCount());
         widget.recipeContext(h.recipe);
         return widget;
      }).toList());
      widgets.addAll(this.getAdditionalWidgets(widgetHolder));
      widgets.add(this.widget);
      widgetHolder.add(new EmiScrollWidget(rect, this.getDisplayHeight(), widgets));
   }

   @Override
   public RecipeHolder<?> getBackingRecipe() {
      return null;
   }

   @Override
   public boolean supportsRecipeTree() {
      return false;
   }

   protected int getItemsHeight() {
      return this.widget.getBounds().height();
   }

   protected List<Widget> getAdditionalWidgets(WidgetHolder widgetHolder) {
      return List.of();
   }

   abstract IWidget getRootWidget(IWidgetUtils var1, IDataNode var2, RelativeRect var3, int var4);

   @NotNull
   private IWidgetUtils getEmiUtils(final EmiRecipe recipe) {
      return new ClientUtils() {
         @Nullable
         @Override
         public String getTranslationKey(int index) {
            return null;
         }

         @NotNull
         @Override
         public TooltipNodePalette getTooltipCache() {
            return PluginManager.getInstance().clientRegistry.getTooltipCache();
         }

         public void addSlotWidget(Either<ItemStack, TagKey<? extends ItemLike>> item, IDataNode entry, RelativeRect rect) {
            EmiBaseLoot.this.slotWidgets.add(new EmiBaseLoot.Holder(this, item, entry, rect, recipe));
         }
      };
   }

   private static record Holder(IWidgetUtils utils, Either<ItemStack, TagKey<? extends ItemLike>> item, IDataNode entry, RelativeRect rect, EmiRecipe recipe) {
   }
}
