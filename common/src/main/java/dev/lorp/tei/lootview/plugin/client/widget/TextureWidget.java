package dev.lorp.tei.lootview.plugin.client.widget;

import dev.lorp.tei.lootview.core.api.IWidget;
import dev.lorp.tei.lootview.core.api.RelativeRect;
import dev.lorp.tei.lootview.core.api.WidgetDirection;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.plugin.client.WidgetUtils;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class TextureWidget implements IWidget {
   protected final ResourceLocation texture;
   protected final RelativeRect rect;
   protected final int u;
   protected final int v;
   protected final int regionWidth;
   protected final int regionHeight;
   protected final int textureWidth;
   protected final int textureHeight;
   private final List<Component> components = new LinkedList<>();
   private final List<TooltipNode> tooltips = new ArrayList<>();

   public TextureWidget(ResourceLocation texture, RelativeRect rect, int u, int v, int regionWidth, int regionHeight, int textureWidth, int textureHeight) {
      this.texture = texture;
      this.rect = rect;
      this.u = texture.equals(WidgetUtils.TEXTURE_LOC) ? u + 112 : u;
      this.v = v;
      this.regionWidth = regionWidth;
      this.regionHeight = regionHeight;
      this.textureWidth = textureWidth;
      this.textureHeight = textureHeight;
      rect.setDimensions(rect.getWidth(), rect.getHeight());
   }

   public TextureWidget(ResourceLocation texture, RelativeRect rect, int u, int v) {
      this(texture, rect, u, v, rect.getWidth(), rect.getHeight(), 256, 256);
   }

   @NotNull
   @Override
   public RelativeRect getRect() {
      return this.rect;
   }

   @NotNull
   @Override
   public WidgetDirection getDirection() {
      return WidgetDirection.VERTICAL;
   }

   public void tooltipText(TooltipNode tooltip) {
      this.tooltips.add(tooltip);
   }

   @NotNull
   @Override
   public List<Component> getTooltipComponents(int mouseX, int mouseY) {
      if (this.tooltips.isEmpty()) {
         return this.components;
      } else {
         List<Component> lines = new ArrayList<>(this.components);
         this.tooltips.forEach(t -> lines.addAll(WidgetUtils.tooltipLines(t)));
         return lines;
      }
   }

   @Override
   public void render(GuiGraphics draw, int mouseX, int mouseY) {
      draw.blit(
         this.texture,
         this.rect.getX(),
         this.rect.getY(),
         this.rect.getWidth(),
         this.rect.getHeight(),
         (float)this.u,
         (float)this.v,
         this.regionWidth,
         this.regionHeight,
         this.textureWidth,
         this.textureHeight
      );
   }
}
