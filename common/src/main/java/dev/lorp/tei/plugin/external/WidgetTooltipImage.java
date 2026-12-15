package dev.lorp.tei.plugin.external;

import dev.emi.emi.screen.tooltip.EmiTextTooltipWrapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.joml.Matrix4f;

public record WidgetTooltipImage(List<ClientTooltipComponent> parts) implements TooltipComponent {
   public static WidgetTooltipImage.Parts split(List<ClientTooltipComponent> tooltip) {
      if (tooltip != null && !tooltip.isEmpty()) {
         boolean allText = true;

         for (ClientTooltipComponent c : tooltip) {
            if (!(c instanceof ClientTextTooltip)) {
               allText = false;
               break;
            }
         }

         if (!allText) {
            ClientTooltipComponent first = tooltip.getFirst();
            if (first instanceof ClientTextTooltip t) {
               List<ClientTooltipComponent> rest = List.copyOf(tooltip.subList(1, tooltip.size()));
               return new WidgetTooltipImage.Parts(List.of(text(t)), Optional.of(new WidgetTooltipImage(rest)));
            } else {
               return new WidgetTooltipImage.Parts(List.of(Component.empty()), Optional.of(new WidgetTooltipImage(List.copyOf(tooltip))));
            }
         } else {
            List<Component> lines = new ArrayList<>();

            for (ClientTooltipComponent cx : tooltip) {
               lines.add(text((ClientTextTooltip)cx));
            }

            return new WidgetTooltipImage.Parts(lines, Optional.empty());
         }
      } else {
         return WidgetTooltipImage.Parts.EMPTY;
      }
   }

   public static List<Component> textOnly(List<ClientTooltipComponent> tooltip) {
      List<Component> lines = new ArrayList<>();

      for (ClientTooltipComponent c : tooltip) {
         if (c instanceof ClientTextTooltip t) {
            lines.add(text(t));
         }
      }

      return lines;
   }

   public static Component text(ClientTextTooltip t) {
      MutableComponent out = Component.empty();
      StringBuilder run = new StringBuilder();
      Style[] style = new Style[]{Style.EMPTY};
      EmiTextTooltipWrapper.textOf(t).accept((index, s, codePoint) -> {
         if (!s.equals(style[0]) && !run.isEmpty()) {
            out.append(Component.literal(run.toString()).setStyle(style[0]));
            run.setLength(0);
         }

         style[0] = s;
         run.appendCodePoint(codePoint);
         return true;
      });
      if (!run.isEmpty()) {
         out.append(Component.literal(run.toString()).setStyle(style[0]));
      }

      return out;
   }

   public ClientTooltipComponent client() {
      return new WidgetTooltipImage.Client(this.parts);
   }

   private static record Client(List<ClientTooltipComponent> parts) implements ClientTooltipComponent {
      public int getHeight() {
         int h = 0;

         for (ClientTooltipComponent c : this.parts) {
            h += c.getHeight();
         }

         return h;
      }

      public int getWidth(Font font) {
         int w = 0;

         for (ClientTooltipComponent c : this.parts) {
            w = Math.max(w, c.getWidth(font));
         }

         return w;
      }

      public void renderText(Font font, int x, int y, Matrix4f matrix, BufferSource buffer) {
         for (ClientTooltipComponent c : this.parts) {
            try {
               c.renderText(font, x, y, matrix, buffer);
            } catch (Throwable var9) {
            }

            y += c.getHeight();
         }
      }

      public void renderImage(Font font, int x, int y, GuiGraphics g) {
         for (ClientTooltipComponent c : this.parts) {
            try {
               c.renderImage(font, x, y, g);
            } catch (Throwable var8) {
            }

            y += c.getHeight();
         }
      }
   }

   public static record Parts(List<Component> lines, Optional<TooltipComponent> image) {
      static final WidgetTooltipImage.Parts EMPTY = new WidgetTooltipImage.Parts(List.of(), Optional.empty());
   }
}
