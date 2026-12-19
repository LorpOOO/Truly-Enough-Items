package dev.lorp.tei.client;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeTree;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public record CostTooltip(List<ItemStack> stacks, List<String> amounts) implements TooltipComponent {
   private static final Component COST = Component.translatable("tei.cost_per");
   private static final int WRAP = 160;
   private static final int PADDING = 8;
   private static final int MAX_DEPTH = 16;

   private static TeiDisplay lastDisplay;
   private static Item lastItem;
   private static Object lastIndex;
   private static int lastVersion = -1;
   @Nullable
   private static CostTooltip lastResult;

   @Nullable
   public static CostTooltip of(TeiDisplay d, Item output) {
      Object index = dev.lorp.tei.core.IndexManager.get();
      int version = dev.lorp.tei.client.gui.RecipeTreeScreen.stateVersion();
      if (d == lastDisplay && output == lastItem && index == lastIndex && version == lastVersion) {
         return lastResult;
      }

      CostTooltip result = compute(d, output);
      lastDisplay = d;
      lastItem = output;
      lastIndex = index;
      lastVersion = version;
      lastResult = result;
      return result;
   }

   @Nullable
   private static CostTooltip compute(TeiDisplay d, Item output) {
      RecipeTree.Plan plan = RecipeTree.planOf(output, d);
      if (plan != null && !plan.inputs().isEmpty()) {
         Map<Object, Long> best = null;
         long bestBatches = 1L;
         long bestLeft = Long.MAX_VALUE;

         for (long b = 1L; b <= 64L; b++) {
            Map<Object, Long> raw = new LinkedHashMap<>();
            Map<Object, Long> surplus = new LinkedHashMap<>();

            for (RecipeTree.Input in : plan.inputs()) {
               walk(in.item(), in.count() * b, raw, surplus, new HashSet<>(), 0);
            }

            long left = surplus.values().stream().mapToLong(Long::longValue).sum();
            if (left < bestLeft) {
               bestLeft = left;
               best = raw;
               bestBatches = b;
               if (left == 0L) {
                  break;
               }
            }
         }

         if (best != null && !best.isEmpty()) {
            List<ItemStack> stacks = new ArrayList<>();
            List<String> amounts = new ArrayList<>();

            for (Entry<Object, Long> e : best.entrySet()) {
               stacks.add(dev.lorp.tei.core.TreeKey.stack(e.getKey()));
               amounts.add(format((double)e.getValue().longValue() / (double)bestBatches));
            }

            return new CostTooltip(stacks, amounts);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static void walk(Object item, long amount, Map<Object, Long> raw, Map<Object, Long> surplus, Set<Object> path, int depth) {
      long have = surplus.getOrDefault(item, 0L);
      if (have > 0L) {
         long use = Math.min(have, amount);
         surplus.put(item, have - use);
         amount -= use;
         if (amount == 0L) {
            return;
         }
      }

      ResourceLocation id = DefaultRecipes.get(item);
      TeiDisplay def = id != null ? IndexManager.get().byRecipeId(id) : null;
      RecipeTree.Plan p = def != null && depth < 16 && !path.contains(item) ? RecipeTree.planOf(item, def) : null;
      if (p != null && !p.inputs().isEmpty()) {
         long crafts = (amount + p.outputCount() - 1L) / p.outputCount();
         long extra = crafts * p.outputCount() - amount;
         if (extra > 0L) {
            surplus.merge(item, extra, Long::sum);
         }

         path.add(item);

         for (RecipeTree.Input in : p.inputs()) {
            walk(in.item(), in.count() * crafts, raw, surplus, path, depth + 1);
         }

         path.remove(item);
      } else {
         raw.merge(item, amount, Long::sum);
      }
   }

   private static String format(double v) {
      return v == Math.floor(v) ? String.valueOf((long)v) : String.format(Locale.ROOT, "%.2f", v).replaceAll("0+$", "").replaceAll("[.]$", "");
   }

   public static final class Client implements ClientTooltipComponent {
      private final CostTooltip data;
      private final int[] xs;
      private final int[] ys;
      private int maxWidth;
      private int height = 10;

      public Client(CostTooltip data) {
         this.data = data;
         this.xs = new int[data.stacks.size()];
         this.ys = new int[data.stacks.size()];
         int x = 0;
         int y = 10;

         for (int i = 0; i < this.xs.length; i++) {
            int w = 16 + TeiDraw.amountOverflow(data.amounts.get(i));
            if (x + w > 160) {
               x = 0;
               y += 18;
            }

            this.maxWidth = Math.max(this.maxWidth, x + w);
            this.xs[i] = x;
            this.ys[i] = y;
            x += w + 8;
         }

         if (this.xs.length > 0) {
            this.height = this.ys[this.xs.length - 1] + 18;
         }
      }

      public int getHeight() {
         return this.height;
      }

      public int getWidth(Font font) {
         return Math.max(font.width(CostTooltip.COST), this.maxWidth);
      }

      public void renderText(Font font, int x, int y, Matrix4f matrix, BufferSource buffer) {
         font.drawInBatch(CostTooltip.COST, (float)x, (float)y, ChatFormatting.GRAY.getColor(), true, matrix, buffer, DisplayMode.NORMAL, 0, 15728880);
      }

      public void renderImage(Font font, int x, int y, GuiGraphics g) {
         for (int i = 0; i < this.xs.length; i++) {
            g.renderItem(this.data.stacks.get(i), x + this.xs[i], y + this.ys[i]);
            TeiDraw.amount(g, x + this.xs[i], y + this.ys[i], this.data.amounts.get(i));
         }
      }
   }
}
