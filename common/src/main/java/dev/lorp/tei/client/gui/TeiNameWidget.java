package dev.lorp.tei.client.gui;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public final class TeiNameWidget {
   private static final int RED = 16546683;
   private static final int ORANGE = 16562299;
   private static final int YELLOW = 16575355;
   private static final List<String[]> NAMES = List.of(
      "Truly Enough Items".split(" "),
      "Totally Enough Ingredients".split(" "),
      "The Endless Index".split(" "),
      "Thoroughly Explained Items".split(" "),
      "Tirelessly Enumerated Ingredients".split(" "),
      "Tremendously Extensive Index".split(" "),
      "Trust Every Ingredient".split(" "),
      "Tools, Elements, Ingots".split(" "),
      "Tidy Encyclopedia, Indeed".split(" "),
      "Too Easy, Innit?".split(" "),
      "Tracking Every Input".split(" "),
      "Tea, Eggs, Iron".split(" "),
      "Teach Everyone Inventions".split(" "),
      "Terribly Efficient Interface".split(" "),
      "Treasury, Every Item".split(" "),
      "That's Enough, Items!".split(" "),
      "T E I".split(" ")
   );

   private TeiNameWidget() {
   }

   private static IntSet pruneSet(Random rand, int bound, int portion) {
      IntList ints = new IntArrayList();

      for (int i = 0; i < bound; i++) {
         ints.add(i);
      }

      for (int i = 0; i < portion && !ints.isEmpty(); i++) {
         ints.removeInt(rand.nextInt(ints.size()));
      }

      return new IntOpenHashSet(ints);
   }

   private static String interpolate(Font font, Random source, String first, String second, float progress) {
      String both = first + second;
      int fw = font.width(first);
      int sw = font.width(second);
      int width = fw + Math.round((float)(sw - fw) * progress);
      StringBuilder ret = new StringBuilder();
      Random rand = new Random(source.nextLong() + (long)width);

      label21:
      while (true) {
         for (int i = 0; i < 10; i++) {
            char c = both.charAt(rand.nextInt(both.length()));
            if (font.width(ret.toString() + c) <= width) {
               ret.append(c);
               continue label21;
            }
         }

         return ret.toString();
      }
   }

   private static String transformString(Random rand, String string, float progress) {
      StringBuilder ret = new StringBuilder();
      IntSet glitched = pruneSet(new Random(rand.nextLong()), string.length(), Math.round((float)string.length() * (1.0F - progress)));

      for (int i = 0; i < string.length(); i++) {
         if (glitched.contains(i)) {
            ret.append("§k");
         }

         ret.append(string.charAt(i));
      }

      return ret.toString();
   }

   public static void render(GuiGraphics g, int x, int y) {
      Font font = Minecraft.getInstance().font;
      long time = System.currentTimeMillis();
      long progress = time % 5000L;
      Random rand = new Random(time / 5000L);
      String[] parts = (String[])NAMES.get(rand.nextInt(NAMES.size())).clone();
      if (progress < 500L) {
         float p = (float)progress / 500.0F;
         String[] orig = (String[])NAMES.get(new Random((time - 5000L) / 5000L).nextInt(NAMES.size())).clone();

         for (int i = 0; i < 3; i++) {
            parts[i] = transformString(rand, interpolate(font, rand, orig[i], parts[i], p), 2.0F);
         }
      } else if (progress < 1000L) {
         float p = 1.0F - (float)(progress - 500L) / 500.0F;

         for (int i = 0; i < 3; i++) {
            parts[i] = transformString(rand, parts[i], p);
         }
      } else if (progress >= 4500L) {
         float p = (float)(progress - 4500L) / 500.0F;

         for (int i = 0; i < 3; i++) {
            parts[i] = transformString(rand, parts[i], p);
         }
      }

      Component title = Component.literal(parts[0])
         .withStyle(Style.EMPTY.withColor(16546683))
         .append(Component.literal("  "))
         .append(Component.literal(parts[1]).withStyle(Style.EMPTY.withColor(16562299)))
         .append(Component.literal("  "))
         .append(Component.literal(parts[2]).withStyle(Style.EMPTY.withColor(16575355)));
      g.drawCenteredString(font, title, x, y, -1);
   }
}
