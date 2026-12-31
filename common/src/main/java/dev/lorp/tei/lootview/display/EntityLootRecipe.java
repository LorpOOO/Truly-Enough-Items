package dev.lorp.tei.lootview.display;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.Rect;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IWidgetUtils;
import dev.lorp.tei.lootview.compatibility.common.EntityStorage;
import dev.lorp.tei.lootview.compatibility.common.GenericUtils;
import dev.lorp.tei.lootview.manager.PluginManager;
import dev.lorp.tei.lootview.platform.Services;
import dev.lorp.tei.lootview.plugin.client.widget.LootTableWidget;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.TextWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;

public class EntityLootRecipe extends BaseLootRecipe {
   private final EntityType<?> entityType;
   private final ResourceLocation variant;

   public EntityLootRecipe(EmiRecipeCategory category, ResourceLocation id, EntityType<?> entityType, IDataNode lootTable, List<ItemStack> outputs) {
      super(category, id, lootTable, 0, 48, Collections.emptyList(), outputs);
      this.entityType = entityType;
      this.variant = id;
      SpawnEggItem spawnEgg = Services.getPlatform().getSpawnEggItem(entityType);
      if (spawnEgg != null) {
         this.catalysts = List.of(EmiStack.of(spawnEgg));
      }
   }

   @Override
   public List<EmiIngredient> getCatalysts() {
      List<EmiIngredient> out = new java.util.ArrayList<>(super.getCatalysts());
      out.add(EmiStack.of(dev.lorp.tei.client.MobIngredients.stack(this.entityType)));
      return out;
   }

   @Override
   public int getDisplayHeight() {
      return 48 + this.getItemsHeight();
   }

   @Override
   protected List<Widget> getAdditionalWidgets(final WidgetHolder widgetHolder) {
      List<Widget> widgets = new LinkedList<>();
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         int length = Minecraft.getInstance().font.width(this.entityType.getDescription());
         widgets.add(
            new Widget() {
               private static final int WIDGET_SIZE = 36;
               final Bounds bounds = new Bounds((widgetHolder.getWidth() - 36) / 2, 10, 36, 36);
               final Rect rect = new Rect(
                  this.bounds.x(), this.bounds.y(), this.bounds.width(), this.bounds.height()
               );

               @Override
               public Bounds getBounds() {
                  return this.bounds;
               }

               @Override
               public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
                  Level level = Minecraft.getInstance().level;
                  if (level != null) {
                     Entity entity = EntityStorage.getEntity(
                        PluginManager.getInstance().commonRegistry, EntityLootRecipe.this.entityType, level, EntityLootRecipe.this.variant
                     );
                     dev.lorp.tei.client.MobIngredients.withoutHitboxes(
                        () -> GenericUtils.renderEntity(entity, this.rect, widgetHolder.getWidth(), guiGraphics, mouseX, mouseY)
                     );
                  }
               }
            }
         );
         widgets.add(new TextWidget(this.entityType.getDescription().getVisualOrderText(), (widgetHolder.getWidth() - length) / 2, 0, 0, false));
      }

      this.catalysts.forEach(catalyst -> widgets.add(new SlotWidget(catalyst, 0, 0)));
      return widgets;
   }

   @Override
   IWidget getRootWidget(IWidgetUtils utils, IDataNode entry, RelativeRect rect, int maxWidth) {
      return new LootTableWidget(utils, entry, rect, maxWidth);
   }
}
