package dev.lorp.tei.lootview.plugin.client;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.language.CoreLang;
import dev.lorp.tei.lootview.core.tooltip.CoreTooltipUtils;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.plugin.client.widget.TextureWidget;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class WidgetUtils {
   public static final ResourceLocation TEXTURE_LOC = ResourceLocation.fromNamespaceAndPath("tei", "textures/gui/widgets.png");
   public static final int U = 112;
   private static final int GROUP_WIDGET_WIDTH = 7;
   private static final int GROUP_WIDGET_HEIGHT = 18;

   @NotNull
   public static List<Component> tooltipLines(TooltipNode node) {
      boolean details = Minecraft.getInstance().options.advancedItemTooltips || Screen.hasShiftDown();
      List<Component> lines = new ArrayList<>(CoreTooltipUtils.toComponents(node, 0, details));
      if (!details && node.hasAdvanced()) {
         lines.add(
            Component.translatable(CoreLang.Utils.SHIFT_FOR_DETAILS.singular())
               .withStyle(new ChatFormatting[]{ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC})
         );
      }

      return lines;
   }

   @NotNull
   public static IWidget getAllWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 7, 18, rect), 0, 18);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getRandomWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 7, 18, rect), 7, 18);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getAlternativesWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 7, 18, rect), 14, 18);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getDynamicWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 7, 18, rect), 21, 18);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getMissingWidget(RelativeRect rect) {
      return new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 18, 18, rect), 48, 0);
   }

   @NotNull
   public static IWidget getEmptyWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 18, 18, rect), 66, 0);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getArrowWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 24, 18, rect), 0, 0) {
         @Override
         public void render(GuiGraphics draw, int mouseX, int mouseY) {
            dev.lorp.tei.client.gui.TeiDraw.emptyArrow(draw, this.rect.getX(), this.rect.getY());
         }
      };
      widget.tooltipText(node.getTooltip());
      return widget;
   }

}
