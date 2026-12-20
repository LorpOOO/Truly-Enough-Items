package dev.lorp.tei.client;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class LongList {
   private static final int MAX_WIDTH = 260;

   private LongList() {
   }

   public static void append(List<Component> lines, List<Component> names, int limit, ChatFormatting style) {
      append(lines, names, limit, style, Screen.hasShiftDown());
   }

   public static void append(List<Component> lines, List<Component> names, int limit, ChatFormatting style, boolean expanded) {
      if (names.size() <= limit) {
         for (Component n : names) {
            lines.add(Component.literal(" ").append(n).withStyle(style));
         }
      } else if (expanded) {
         Font font = Minecraft.getInstance().font;
         MutableComponent row = null;
         int width = 0;
         int sep = font.width(", ");
         for (Component n : names) {
            int w = font.width(n);
            if (row != null && width + sep + w > MAX_WIDTH) {
               lines.add(row.withStyle(style));
               row = null;
            }

            if (row == null) {
               row = Component.literal(" ").append(n);
               width = font.width(" ") + w;
            } else {
               row.append(", ").append(n);
               width += sep + w;
            }
         }

         if (row != null) {
            lines.add(row.withStyle(style));
         }
      } else {
         for (int i = 0; i < limit; i++) {
            lines.add(Component.literal(" ").append(names.get(i)).withStyle(style));
         }

         lines.add(Component.translatable("tei.tooltip.more_shift", names.size() - limit).withStyle(ChatFormatting.DARK_GRAY));
      }
   }
}
