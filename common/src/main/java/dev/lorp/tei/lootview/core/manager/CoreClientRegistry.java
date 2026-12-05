package dev.lorp.tei.lootview.core.manager;

import dev.lorp.tei.lootview.core.api.ICoreClientRegistry;
import dev.lorp.tei.lootview.core.api.ICoreClientUtils;
import dev.lorp.tei.lootview.core.api.ICoreCommonUtils;
import dev.lorp.tei.lootview.core.api.ICoreDataNode;
import dev.lorp.tei.lootview.core.api.ICoreWidgetUtils;
import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.core.tooltip.TooltipNodePalette;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class CoreClientRegistry<TConfig, TCommonUtils extends CoreCommonRegistry<TConfig>, TDataNode extends ICoreDataNode<?>, TWidgetUtils extends ICoreWidgetUtils<?>, TClientUtils extends ICoreClientUtils<?, ?, ?>>
   extends BaseRegistry
   implements ICoreClientUtils<TDataNode, TWidgetUtils, TClientUtils>,
   ICoreCommonUtils<TConfig>,
   ICoreClientRegistry<TDataNode, TWidgetUtils, TClientUtils> {
   private final ManagedRegistry<ResourceLocation, ICoreClientRegistry.IWidgetFactory<TDataNode, TWidgetUtils>> widgetMap = this.register(
      "node widgets", false, HashMap::new, ResourceLocation::toString, null
   );
   private final ManagedRegistry<ResourceLocation, BiFunction<TClientUtils, RegistryFriendlyByteBuf, TDataNode>> dataNodeFactoryMap = this.register(
      "data node factories", false, HashMap::new, ResourceLocation::toString, null
   );
   protected final TCommonUtils commonUtils;
   private final TooltipNodePalette tooltipNodeCache = new TooltipNodePalette();

   public CoreClientRegistry(TCommonUtils registry) {
      this.commonUtils = registry;
   }

   @NotNull
   public abstract ICoreClientRegistry.IWidgetFactory<TDataNode, TWidgetUtils> getMissingWidgetFactory();

   @Override
   public final void registerWidget(ResourceLocation id, ICoreClientRegistry.IWidgetFactory<TDataNode, TWidgetUtils> factory) {
      this.widgetMap.put(id, factory);
   }

   @Override
   public final void registerDataNode(ResourceLocation id, BiFunction<TClientUtils, RegistryFriendlyByteBuf, TDataNode> dataFactory) {
      this.dataNodeFactoryMap.put(id, dataFactory);
   }

   @NotNull
   @Override
   public final List<IWidget> createWidgets(TWidgetUtils utils, List<TDataNode> entries, RelativeRect parent, int maxWidth) {
      int posX = 0;
      int posY = 0;
      List<IWidget> widgets = new ArrayList<>(entries.size());
      WidgetDirection lastDirection = null;

      for (TDataNode entry : entries) {
         ICoreClientRegistry.IWidgetFactory<TDataNode, TWidgetUtils> widgetFactory = this.widgetMap.get(entry.getId()).orElse(this.getMissingWidgetFactory());
         IWidget widget = widgetFactory.create(utils, entry, new RelativeRect(0, 0, maxWidth, 0, parent), maxWidth);
         widgets.add(widget);
      }

      int w = 0;
      int h = 0;

      for (int i = 0; i < widgets.size(); i++) {
         IWidget widget = widgets.get(i);
         WidgetDirection direction = widget.getDirection();
         RelativeRect bounds = widget.getRect();
         if (lastDirection != null) {
            if (lastDirection == WidgetDirection.HORIZONTAL && direction == WidgetDirection.HORIZONTAL) {
               if (parent.getX() + posX + bounds.getWidth() <= maxWidth) {
                  bounds.setOffset(posX, posY);
                  posX += bounds.getWidth();
               } else {
                  posX = bounds.getWidth();
                  posY += widgets.get(i - 1).getRect().getHeight();
                  bounds.setOffset(0, posY);
               }
            } else {
               posX = 0;
               if (direction != lastDirection) {
                  if (lastDirection == WidgetDirection.HORIZONTAL) {
                     posY += widgets.get(i - 1).getRect().getHeight() + 2;
                  }

                  bounds.setOffset(posX, posY);
               } else {
                  bounds.setOffset(posX, posY);
               }

               if (direction != WidgetDirection.HORIZONTAL) {
                  posY += bounds.getHeight() + 2;
               } else {
                  posX += bounds.getWidth();
               }
            }
         } else {
            bounds.setOffset(posX, posY);
            if (direction == WidgetDirection.HORIZONTAL) {
               posX += bounds.getWidth();
            } else {
               posY += bounds.getHeight() + 2;
            }
         }

         w = Math.max(w, bounds.getOffsetX() + bounds.getWidth());
         h = Math.max(h, bounds.getOffsetY() + bounds.getHeight());
         lastDirection = direction;
      }

      parent.setDimensions(w, h);
      return widgets;
   }

   @NotNull
   @Override
   public final BiFunction<TClientUtils, RegistryFriendlyByteBuf, TDataNode> getDataNodeFactory(ResourceLocation id) {
      Optional<BiFunction<TClientUtils, RegistryFriendlyByteBuf, TDataNode>> dataFactory = this.dataNodeFactoryMap.get(id);
      return dataFactory.orElseThrow(() -> new IllegalStateException(String.format("Failed to construct data node - node {%s} was not registered!", id)));
   }

   @NotNull
   @Override
   public final TConfig getConfiguration() {
      return this.commonUtils.getConfiguration();
   }

   @NotNull
   @Override
   public TooltipNodePalette getTooltipCache() {
      return this.tooltipNodeCache;
   }

   @Nullable
   @Override
   public String getTranslationKey(int index) {
      return (String)this.commonUtils.getDictionary().inverse().get(index);
   }
}
