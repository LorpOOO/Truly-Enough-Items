package dev.lorp.tei.lootview.plugin.client;

import com.mojang.math.Divisor;
import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.core.language.CoreLang;
import dev.lorp.tei.lootview.core.tooltip.CoreTooltipUtils;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.plugin.client.widget.TextureWidget;
import it.unimi.dsi.fastutil.ints.IntIterator;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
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
   public static IWidget getSequentialWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 7, 18, rect), 14, 18);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getAlternativesWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 7, 18, rect), 21, 18);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getDynamicWidget(RelativeRect rect, IDataNode node) {
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 7, 18, rect), 28, 18);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getUnknownWidget(RelativeRect rect) {
      return new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 18, 18, rect), 30, 0);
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
      TextureWidget widget = new TextureWidget(TEXTURE_LOC, new RelativeRect(0, 0, 24, 18, rect), 53, 18);
      widget.tooltipText(node.getTooltip());
      return widget;
   }

   @NotNull
   public static IWidget getLevelWidget(RelativeRect rect, final IDataNode node, int level) {
      final RelativeRect r = new RelativeRect(0, 0, 18, 18, rect);
      final String txt = Integer.toString(level);
      final int txtWidth = Minecraft.getInstance().font.width(txt);
      return new IWidget() {
         @NotNull
         @Override
         public RelativeRect getRect() {
            return r;
         }

         @NotNull
         @Override
         public WidgetDirection getDirection() {
            return WidgetDirection.VERTICAL;
         }

         @NotNull
         @Override
         public List<Component> getTooltipComponents(int mouseX, int mouseY) {
            return WidgetUtils.tooltipLines(node.getTooltip());
         }

         @Override
         public void render(GuiGraphics guiGraphics, int mouseX, int mouseY) {
            WidgetUtils.blitNineSliced(guiGraphics, WidgetUtils.TEXTURE_LOC, r.getX(), r.getY(), r.getWidth(), r.getHeight(), 2, 2, 2, 2, 18, 18, 35, 18);
            guiGraphics.drawString(Minecraft.getInstance().font, txt, r.getX() + (r.getWidth() - txtWidth) / 2, r.getY() + 9, 0, false);
         }
      };
   }

   public static void blitRepeating(
      GuiGraphics guiGraphics,
      ResourceLocation pAtlasLocation,
      int pTargetX,
      int pTargetY,
      int pTargetWidth,
      int pTargetHeight,
      int pSourceX,
      int pSourceY,
      int pSourceWidth,
      int pSourceHeight
   ) {
      int i = pTargetX;
      IntIterator intiterator = slices(pTargetWidth, pSourceWidth);

      while (intiterator.hasNext()) {
         int j = intiterator.nextInt();
         int k = (pSourceWidth - j) / 2;
         int l = pTargetY;
         IntIterator intiterator1 = slices(pTargetHeight, pSourceHeight);

         while (intiterator1.hasNext()) {
            int i1 = intiterator1.nextInt();
            int j1 = (pSourceHeight - i1) / 2;
            guiGraphics.blit(pAtlasLocation, i, l, pSourceX + k, pSourceY + j1, j, i1);
            l += i1;
         }

         i += j;
      }
   }

   public static void blitNineSliced(
      GuiGraphics guiGraphics,
      ResourceLocation pAtlasLocation,
      int pTargetX,
      int pTargetY,
      int pTargetWidth,
      int pTargetHeight,
      int pCornerWidth,
      int pCornerHeight,
      int pEdgeWidth,
      int pEdgeHeight,
      int pSourceWidth,
      int pSourceHeight,
      int pSourceX,
      int pSourceY
   ) {
      if (pAtlasLocation.equals(TEXTURE_LOC)) {
         pSourceX += 112;
      }

      pCornerWidth = Math.min(pCornerWidth, pTargetWidth / 2);
      pEdgeWidth = Math.min(pEdgeWidth, pTargetWidth / 2);
      pCornerHeight = Math.min(pCornerHeight, pTargetHeight / 2);
      pEdgeHeight = Math.min(pEdgeHeight, pTargetHeight / 2);
      if (pTargetWidth == pSourceWidth && pTargetHeight == pSourceHeight) {
         guiGraphics.blit(pAtlasLocation, pTargetX, pTargetY, pSourceX, pSourceY, pTargetWidth, pTargetHeight);
      } else if (pTargetHeight == pSourceHeight) {
         guiGraphics.blit(pAtlasLocation, pTargetX, pTargetY, pSourceX, pSourceY, pCornerWidth, pTargetHeight);
         blitRepeating(
            guiGraphics,
            pAtlasLocation,
            pTargetX + pCornerWidth,
            pTargetY,
            pTargetWidth - pEdgeWidth - pCornerWidth,
            pTargetHeight,
            pSourceX + pCornerWidth,
            pSourceY,
            pSourceWidth - pEdgeWidth - pCornerWidth,
            pSourceHeight
         );
         guiGraphics.blit(
            pAtlasLocation, pTargetX + pTargetWidth - pEdgeWidth, pTargetY, pSourceX + pSourceWidth - pEdgeWidth, pSourceY, pEdgeWidth, pTargetHeight
         );
      } else if (pTargetWidth == pSourceWidth) {
         guiGraphics.blit(pAtlasLocation, pTargetX, pTargetY, pSourceX, pSourceY, pTargetWidth, pCornerHeight);
         blitRepeating(
            guiGraphics,
            pAtlasLocation,
            pTargetX,
            pTargetY + pCornerHeight,
            pTargetWidth,
            pTargetHeight - pEdgeHeight - pCornerHeight,
            pSourceX,
            pSourceY + pCornerHeight,
            pSourceWidth,
            pSourceHeight - pEdgeHeight - pCornerHeight
         );
         guiGraphics.blit(
            pAtlasLocation, pTargetX, pTargetY + pTargetHeight - pEdgeHeight, pSourceX, pSourceY + pSourceHeight - pEdgeHeight, pTargetWidth, pEdgeHeight
         );
      } else {
         guiGraphics.blit(pAtlasLocation, pTargetX, pTargetY, pSourceX, pSourceY, pCornerWidth, pCornerHeight);
         blitRepeating(
            guiGraphics,
            pAtlasLocation,
            pTargetX + pCornerWidth,
            pTargetY,
            pTargetWidth - pEdgeWidth - pCornerWidth,
            pCornerHeight,
            pSourceX + pCornerWidth,
            pSourceY,
            pSourceWidth - pEdgeWidth - pCornerWidth,
            pCornerHeight
         );
         guiGraphics.blit(
            pAtlasLocation, pTargetX + pTargetWidth - pEdgeWidth, pTargetY, pSourceX + pSourceWidth - pEdgeWidth, pSourceY, pEdgeWidth, pCornerHeight
         );
         guiGraphics.blit(
            pAtlasLocation, pTargetX, pTargetY + pTargetHeight - pEdgeHeight, pSourceX, pSourceY + pSourceHeight - pEdgeHeight, pCornerWidth, pEdgeHeight
         );
         blitRepeating(
            guiGraphics,
            pAtlasLocation,
            pTargetX + pCornerWidth,
            pTargetY + pTargetHeight - pEdgeHeight,
            pTargetWidth - pEdgeWidth - pCornerWidth,
            pEdgeHeight,
            pSourceX + pCornerWidth,
            pSourceY + pSourceHeight - pEdgeHeight,
            pSourceWidth - pEdgeWidth - pCornerWidth,
            pEdgeHeight
         );
         guiGraphics.blit(
            pAtlasLocation,
            pTargetX + pTargetWidth - pEdgeWidth,
            pTargetY + pTargetHeight - pEdgeHeight,
            pSourceX + pSourceWidth - pEdgeWidth,
            pSourceY + pSourceHeight - pEdgeHeight,
            pEdgeWidth,
            pEdgeHeight
         );
         blitRepeating(
            guiGraphics,
            pAtlasLocation,
            pTargetX,
            pTargetY + pCornerHeight,
            pCornerWidth,
            pTargetHeight - pEdgeHeight - pCornerHeight,
            pSourceX,
            pSourceY + pCornerHeight,
            pCornerWidth,
            pSourceHeight - pEdgeHeight - pCornerHeight
         );
         blitRepeating(
            guiGraphics,
            pAtlasLocation,
            pTargetX + pCornerWidth,
            pTargetY + pCornerHeight,
            pTargetWidth - pEdgeWidth - pCornerWidth,
            pTargetHeight - pEdgeHeight - pCornerHeight,
            pSourceX + pCornerWidth,
            pSourceY + pCornerHeight,
            pSourceWidth - pEdgeWidth - pCornerWidth,
            pSourceHeight - pEdgeHeight - pCornerHeight
         );
         blitRepeating(
            guiGraphics,
            pAtlasLocation,
            pTargetX + pTargetWidth - pEdgeWidth,
            pTargetY + pCornerHeight,
            pCornerWidth,
            pTargetHeight - pEdgeHeight - pCornerHeight,
            pSourceX + pSourceWidth - pEdgeWidth,
            pSourceY + pCornerHeight,
            pEdgeWidth,
            pSourceHeight - pEdgeHeight - pCornerHeight
         );
      }
   }

   @NotNull
   private static IntIterator slices(int p_282197_, int p_282161_) {
      int i = Mth.positiveCeilDiv(p_282197_, p_282161_);
      return new Divisor(p_282197_, i);
   }
}
