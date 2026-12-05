package dev.lorp.tei.lootview.compatibility.common;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import dev.lorp.tei.lootview.core.api.Rect;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;
import dev.lorp.tei.client.gui.DisplayRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public abstract class AbstractScrollWidget {
   protected static final int SCROLLBAR_PADDING = 2;
   protected static final int SCROLLBAR_WIDTH = 8;
   protected static final int MIN_SCROLL_MARKER_HEIGHT = 14;
   protected static final int SCROLL_RATE = 8;
   protected final Rect rect;
   protected final Rect contentRect;
   protected final Rect scrollRect;
   protected double dragOriginY = -1.0;
   protected float scrollOffsetY = 0.0F;

   public AbstractScrollWidget(Rect rect, int contentHeight) {
      this.rect = rect;
      this.contentRect = new Rect(0, 0, rect.width() - getScrollbarExtraWidth(), contentHeight);
      this.scrollRect = calculateScrollArea(rect.width(), rect.height());
   }

   public abstract void renderWidgets(GuiGraphics var1, double var2, double var4);

   public void render(GuiGraphics guiGraphics, double mouseX, double mouseY) {
      WidgetUtils.blitNineSliced(
         guiGraphics,
         WidgetUtils.TEXTURE_LOC,
         this.scrollRect.x(),
         this.scrollRect.y(),
         this.scrollRect.width(),
         this.scrollRect.height(),
         2,
         2,
         2,
         2,
         16,
         16,
         2,
         2
      );
      Rect markerArea = this.calculateScrollbarMarkerArea();
      WidgetUtils.blitNineSliced(
         guiGraphics, WidgetUtils.TEXTURE_LOC, markerArea.x(), markerArea.y(), markerArea.width(), markerArea.height(), 2, 2, 2, 1, 12, 17, 18, 0
      );
      this.drawContents(guiGraphics, mouseX, mouseY);
   }

   public boolean onMouseScrolled(double mouseX, double mouseY, double scrollDeltaY) {
      if (this.rect.contains((int)mouseX, (int)mouseY)) {
         if (this.getHiddenAmount() > 0) {
            this.scrollOffsetY = this.scrollOffsetY - this.calculateScrollAmount(scrollDeltaY);
            this.scrollOffsetY = Mth.clamp(this.scrollOffsetY, 0.0F, 1.0F);
         } else {
            this.scrollOffsetY = 0.0F;
         }

         return true;
      } else {
         return false;
      }
   }

   public boolean onMouseDragged(double mouseX, double mouseY, int button) {
      if (this.rect.contains((int)mouseX, (int)mouseY)) {
         if (!(this.dragOriginY < 0.0) && button == 0) {
            Rect scrollbarMarkerArea = this.calculateScrollbarMarkerArea();
            double topY = mouseY - this.dragOriginY;
            this.moveScrollbarTo(scrollbarMarkerArea, topY);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public boolean onScrollbarClicked(double mouseX, double mouseY, int button) {
      if (this.scrollRect.contains((int)mouseX, (int)mouseY)) {
         if (this.getHiddenAmount() == 0) {
            return false;
         } else {
            if (button == 0) {
               Rect scrollMarkerArea = this.calculateScrollbarMarkerArea();
               if (!scrollMarkerArea.contains((int)mouseX, (int)mouseY)) {
                  this.moveScrollbarCenterTo(scrollMarkerArea, mouseY);
                  scrollMarkerArea = this.calculateScrollbarMarkerArea();
               }

               this.dragOriginY = mouseY - (double)scrollMarkerArea.y();
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public float getScrollAmount() {
      return (float)this.getHiddenAmount() * this.scrollOffsetY;
   }

   protected Rect calculateScrollbarMarkerArea() {
      int totalSpace = this.scrollRect.height() - 2;
      int scrollMarkerWidth = this.scrollRect.width() - 2;
      int scrollMarkerHeight = Math.round((float)totalSpace * Math.min(1.0F, (float)this.rect.height() / (float)this.contentRect.height()));
      scrollMarkerHeight = Math.max(scrollMarkerHeight, 14);
      int scrollbarMarkerY = Math.round((float)(totalSpace - scrollMarkerHeight) * this.scrollOffsetY);
      return new Rect(this.scrollRect.x() + 1, this.scrollRect.y() + 1 + scrollbarMarkerY, scrollMarkerWidth, scrollMarkerHeight);
   }

   protected void moveScrollbarCenterTo(Rect scrollMarkerArea, double centerY) {
      double topY = centerY - (double)scrollMarkerArea.height() / 2.0;
      this.moveScrollbarTo(scrollMarkerArea, topY);
   }

   protected int getHiddenAmount() {
      return Math.max(this.contentRect.height() - this.rect.height(), 0);
   }

   private void moveScrollbarTo(Rect scrollMarkerArea, double topY) {
      int minY = this.scrollRect.y();
      int maxY = this.scrollRect.y() + this.scrollRect.height() - scrollMarkerArea.height();
      double relativeY = topY - (double)minY;
      int totalSpace = maxY - minY;
      this.scrollOffsetY = (float)(relativeY / (double)((float)totalSpace));
      this.scrollOffsetY = Mth.clamp(this.scrollOffsetY, 0.0F, 1.0F);
   }

   private float calculateScrollAmount(double scrollDeltaY) {
      int totalHeight = Math.max(1, this.contentRect.height() - this.rect.height());
      double scrollAmount = scrollDeltaY * 8.0;
      return (float)(scrollAmount / (double)totalHeight);
   }

   private void drawContents(GuiGraphics guiGraphics, double mouseX, double mouseY) {
      PoseStack poseStack = guiGraphics.pose();
      Pose last = poseStack.last();
      Matrix4f pose = last.pose();
      ScreenRectangle scissorArea = DisplayRenderer.poseScissor > 0
         ? new ScreenRectangle(this.rect.x(), this.rect.y(), this.rect.width(), this.rect.height())
         : transform(this.rect, pose);
      float scrollAmount = this.getScrollAmount();
      guiGraphics.enableScissor(scissorArea.left(), scissorArea.top(), scissorArea.right(), scissorArea.bottom());
      poseStack.pushPose();
      poseStack.translate(0.0, (double)(-scrollAmount), 0.0);

      try {
         this.renderWidgets(guiGraphics, mouseX, mouseY + (double)scrollAmount);
      } finally {
         poseStack.popPose();
         guiGraphics.disableScissor();
      }
   }

   public static int getScrollbarExtraWidth() {
      return 10;
   }

   @NotNull
   private static ScreenRectangle transform(Rect rect, Matrix4f pose) {
      Vector3f topLeft = new Vector3f((float)rect.x(), (float)rect.y(), 1.0F);
      Vector3f bottomRight = new Vector3f((float)(rect.x() + rect.width()), (float)(rect.y() + rect.height()), 1.0F);
      topLeft = pose.transformPosition(topLeft);
      bottomRight = pose.transformPosition(bottomRight);
      int x = Math.round(topLeft.x);
      int y = Math.round(topLeft.y);
      return new ScreenRectangle(x, y, Math.round(bottomRight.x) - x, Math.round(bottomRight.y) - y);
   }

   @NotNull
   private static Rect calculateScrollArea(int width, int height) {
      return new Rect(width - 8, 0, 8, height);
   }
}
