package dev.lorp.tei.client.gui;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.DefaultRecipes;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.TagTooltip;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.TooltipHandler;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.emi.EmiTooltipImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class DisplayRenderer {
   static boolean offscreen;
   public static int poseScissor;
   private static final ItemBatch BATCH = new ItemBatch();
   private static final Map<TeiSlot, DisplayRenderer.SlotInfo> SLOT_INFO = new MapMaker().weakKeys().makeMap();

   private static final String[] AMOUNT_TEXT = new String[1024];

   private DisplayRenderer() {
   }

   private static String amountText(int amount) {
      if (amount >= AMOUNT_TEXT.length) {
         return String.valueOf(amount);
      } else {
         String t = AMOUNT_TEXT[amount];
         if (t == null) {
            t = AMOUNT_TEXT[amount] = String.valueOf(amount);
         }

         return t;
      }
   }

   public static void defaultedHighlight(GuiGraphics g, ItemStack stack, int x, int y) {
      if (TeiConfig.HIGHLIGHT_DEFAULTED.get() && !stack.isEmpty()) {
         if (DefaultRecipes.get(stack) != null) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            g.fill(x, y, x + 18, y + 18, 855703296);
            g.pose().popPose();
         }
      }
   }

   public static Optional<TooltipComponent> image(@Nullable DisplayRenderer.Hover h) {
      if (h == null) {
         return Optional.empty();
      } else if (h.extraImage().isPresent()) {
         return h.extraImage();
      } else if (h.slot() == null) {
         return Optional.empty();
      } else {
         return TagTooltip.find(h.slot().stacks()) == null ? Optional.empty() : Optional.of(new TagTooltip(h.slot().stacks()));
      }
   }

   @Nullable
   public static DisplayRenderer.Hover render(GuiGraphics g, TeiDisplay d, int x, int y, int mx, int my, long tick) {
      int w = d.width();
      int h = d.height();
      int[] b = d.bounds();
      return content(g, d, x, y, mx, my, tick, x + b[0] - 3, y + b[1] - 3, x + b[0] + b[2] + d.overflowRight(), y + b[1] + b[3] + 3);
   }

   @Nullable
   public static DisplayRenderer.Hover renderScaled(GuiGraphics g, TeiDisplay d, int x, int y, float scale, int mx, int my, long tick) {
      int w = d.width();
      int h = d.height();
      g.pose().pushPose();
      g.pose().translate((float)x, (float)y, 0.0F);
      g.pose().scale(scale, scale, 1.0F);
      int lmx = (int)Math.floor((double)((float)(mx - x) / scale));
      int lmy = (int)Math.floor((double)((float)(my - y) / scale));

      DisplayRenderer.Hover var13;
      try {
         int[] b = d.bounds();
         var13 = content(g, d, 0, 0, lmx, lmy, tick, b[0] - 3, b[1] - 3, b[0] + b[2] + d.overflowRight(), b[1] + b[3] + 3);
      } finally {
         g.pose().popPose();
      }

      return var13;
   }

   @Nullable
   private static DisplayRenderer.Hover content(GuiGraphics g, TeiDisplay d, int x, int y, int mx, int my, long tick, int sx0, int sy0, int sx1, int sy1) {
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      int w = d.width();
      int h = d.height();
      int[] b = d.bounds();
      // The item batch leaves depth testing off, so these blits would paint over a tooltip already drawn at z 400.
      RenderSystem.enableDepthTest();
      TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, x + b[0] - 4, y + b[1] - 4, b[2] + 8, b[3] + 8, 27, 0, 4, 1);

      DisplayRenderer.Hover hover = null;
      boolean clip = !offscreen;
      poseScissor++;
      if (clip) {
         g.enableScissor(sx0, sy0, sx1, sy1);
      }

      try {
         d.renderBackground(g, x, y);
         List<TeiSlot> slots = d.renderSlots();

         for (TeiSlot s : slots) {
            if (s.drawBack() && !d.drawsSlotItself(s)) {
               TeiDraw.slot(g, x + s.x(), y + s.y(), s.size());
            }
         }

         d.render(g, font, x, y, mx, my, tick);
         boolean inside = mx >= x - 3 && mx < x + w + 3 && my >= y - 3 && my < y + h + 3;
         int n = slots.size();
         ItemStack[] shown = new ItemStack[n];
         DisplayRenderer.SlotInfo[] infos = new DisplayRenderer.SlotInfo[n];

         for (int k = 0; k < n; k++) {
            TeiSlot sx = slots.get(k);
            int o = (sx.size() - 16) / 2;
            int sxx = x + sx.x() + o;
            int sy = y + sx.y() + o;
            DisplayRenderer.SlotInfo info = infos[k] = info(d, sx);
            TagKey<Item> slotTag = info.tag;
            TagTooltip.Entry current = info.list != null ? TagTooltip.current(info.list) : null;
            ItemStack st = slotTag != null ? sx.stacks().getFirst() : (current != null ? current.icon() : sx.displayed(tick));
            shown[k] = st;
            if (!st.isEmpty() && !d.drawsSlotItself(sx)) {
               if (current != null) {
                  current.render(g, sxx, sy, true);
               } else if (slotTag == null || !TeiTags.renderModel(g, slotTag, sxx, sy)) {
                  if (ModIngredientStacks.isCarrier(st)) {
                     g.renderItem(st, sxx, sy);
                  } else {
                     BATCH.add(st, sxx, sy);
                  }
               }
            }
         }

         BATCH.flush(g);
         RenderSystem.enableDepthTest();

         for (int kx = 0; kx < n; kx++) {
            TeiSlot sx = slots.get(kx);
            int o = (sx.size() - 16) / 2;
            int sxx = x + sx.x() + o;
            int sy = y + sx.y() + o;
            ItemStack st = shown[kx];
            boolean own = d.drawsSlotItself(sx);
            if (!st.isEmpty() && !own) {
               String label = d.amountLabel(sx, st);
               g.renderItemDecorations(font, st, sxx, sy, label != null ? label : (sx.amount() > 0 ? amountText(sx.amount()) : null));
            }

            if (!own) {
               slotIcons(g, sx, sxx, sy, infos[kx]);
            }

            if (inside && mx >= x + sx.x() && mx < x + sx.x() + sx.size() && my >= y + sx.y() && my < y + sx.y() + sx.size()) {
               TeiDraw.slotHighlight(g, x + sx.x() + 1, y + sx.y() + 1, sx.size() - 2, sx.size() - 2);
               if (!st.isEmpty()) {
                  hover = slotHover(mc, d, sx, st, infos[kx].tag, infos[kx].list);
               }
            }
         }

         d.renderOverlay(g, font, x, y);
         if (hover == null && inside) {
            List<Component> extra = d.tooltip(mx - x, my - y);
            if (!extra.isEmpty()) {
               hover = new DisplayRenderer.Hover(null, null, extra, d.tooltipImage(mx - x, my - y));
            }
         }
      } finally {
         if (clip) {
            g.disableScissor();
         }

         poseScissor--;
      }

      return hover;
   }

   private static void slotIcons(GuiGraphics g, TeiSlot s, int sx, int sy, DisplayRenderer.SlotInfo info) {
      if (!s.stacks().isEmpty()) {
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 200.0F);
         if (s.stacks().size() > 1) {
            if (info.tag != null) {
               TeiDraw.tex(g, TeiDraw.WIDGETS, sx, sy + 12, 0, 252, 4, 4);
            } else {
               TeiDraw.tex(g, TeiDraw.WIDGETS, sx, sy, 8, 252, 4, 4);
            }
         }

         if (info.notConsumed) {
            TeiDraw.tex(g, TeiDraw.WIDGETS, sx + 12, sy, 12, 252, 4, 4);
         } else if (s.role() == TeiSlot.Role.INPUT && info.remainderU >= 0) {
            TeiDraw.tex(g, TeiDraw.WIDGETS, sx + 12, sy, info.remainderU, 252, 4, 4);
         } else if (info.chance) {
            TeiDraw.tex(g, TeiDraw.WIDGETS, sx + 12, sy, 20, 252, 4, 4);
         }

         g.pose().popPose();
      }
   }

   public static void chanceIcon(GuiGraphics g, int x, int y) {
      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 200.0F);
      TeiDraw.tex(g, TeiDraw.WIDGETS, x + 12, y, 20, 252, 4, 4);
      g.pose().popPose();
   }

   private static DisplayRenderer.SlotInfo info(TeiDisplay d, TeiSlot s) {
      int gen = TagTooltip.generation();
      DisplayRenderer.SlotInfo info = SLOT_INFO.get(s);
      if (info != null && info.stacks() == s.stacks() && info.generation() == gen) {
         return info;
      } else {
         List<ItemStack> stacks = s.stacks();
         TagKey<Item> tag = stacks.size() > 1 ? TagTooltip.find(stacks) : null;
         List<TagTooltip.Entry> list = tag == null && stacks.size() > 1 ? TagTooltip.list(stacks) : null;
         int rem = -1;

         for (ItemStack st : s.role() == TeiSlot.Role.INPUT && showsRemainders(d) ? stacks : List.<ItemStack>of()) {
            ItemStack r = Services.PLATFORM.craftingRemainder(st);
            if (!r.isEmpty()) {
               rem = ItemStack.isSameItem(r, st) ? 12 : 4;
               break;
            }
         }

         boolean chance;
         try {
            float c = d.chance(s);
            chance = c > 0.0F && c < 1.0F;
         } catch (Throwable var11) {
            chance = false;
         }

         boolean mark = s.role() == TeiSlot.Role.CATALYST ? catalystMark(d, s) : s.role() == TeiSlot.Role.INPUT && notConsumed(d, s);
         info = new DisplayRenderer.SlotInfo(stacks, gen, tag, list, rem, chance, mark);
         SLOT_INFO.put(s, info);
         return info;
      }
   }

   /**
    * An input the recipe keeps (JEI has no role for that, so mods say it in the slot tooltip: Modern Industrialization adds
    * "Not consumed" for 0% consumption). Shown with the same corner mark as catalysts.
    */
   private static boolean catalystMark(TeiDisplay d, TeiSlot s) {
      try {
         return d.catalystMark(s);
      } catch (Throwable e) {
         return true;
      }
   }

   private static boolean showsRemainders(TeiDisplay d) {
      try {
         return d.showsRemainders();
      } catch (Throwable e) {
         return false;
      }
   }

   private static boolean notConsumed(TeiDisplay d, TeiSlot s) {
      try {
         for (Component c : d.slotTooltip(s)) {
            if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
               String key = t.getKey().toLowerCase(java.util.Locale.ROOT);
               if (key.endsWith("notconsumed") || key.endsWith("not_consumed")) {
                  return true;
               }
            }
         }
      } catch (Throwable var6) {
      }

      return false;
   }

   private static DisplayRenderer.Hover slotHover(
      Minecraft mc, TeiDisplay d, TeiSlot s, ItemStack st, @Nullable TagKey<Item> tag, @Nullable List<TagTooltip.Entry> list
   ) {
      if (tag != null) {
         TagTooltip.Entry entry = new TagTooltip.Entry(tag, s.stacks(), List.of());
         List<ClientTooltipComponent> parts = new ArrayList<>(entry.tooltip());
         parts.removeFirst();
         extras(parts, d, s);
         return new DisplayRenderer.Hover(st, s, List.of(TagTooltip.name(tag)), Optional.of(new EmiTooltipImage(parts)));
      } else if (list != null) {
         List<ClientTooltipComponent> parts = new ArrayList<>(TagTooltip.listTooltip(list));
         extras(parts, d, s);
         // An output that cycles several stacks is "one of these" (e.g. a choice reward), not "accepts"
         Component head = s.role() == TeiSlot.Role.OUTPUT ? Component.translatable("tei.tooltip.one_of") : TagTooltip.accepts();
         return new DisplayRenderer.Hover(st, s, List.of(head), Optional.of(new EmiTooltipImage(parts)));
      } else {
         return new DisplayRenderer.Hover(st, s, slotTooltip(mc, d, s, st));
      }
   }

   private static void extras(List<ClientTooltipComponent> parts, TeiDisplay d, TeiSlot s) {
      for (Component c : d.slotTooltip(s)) {
         parts.add(TagTooltip.text(c));
      }

      if (s.note() != null) {
         parts.add(TagTooltip.text(s.note().copy().withStyle(ChatFormatting.DARK_GREEN)));
      }
   }

   private static List<Component> slotTooltip(Minecraft mc, TeiDisplay d, TeiSlot s, ItemStack st) {
      List<Component> lines = new ArrayList<>(
         s.role() == TeiSlot.Role.OUTPUT && mc.screen instanceof RecipeScreen
            ? TooltipHandler.outputTooltip(d, () -> Screen.getTooltipFromItem(mc, st))
            : Screen.getTooltipFromItem(mc, st)
      );
      lines.addAll(d.slotTooltip(s));
      if (s.note() != null) {
         lines.add(s.note().copy().withStyle(ChatFormatting.DARK_GREEN));
      }

      if (s.stacks().size() > 1) {
         lines.add(Component.translatable("tei.recipes.alternatives", new Object[]{s.stacks().size()}).withStyle(ChatFormatting.DARK_GRAY));
      }

      if (s.role() == TeiSlot.Role.OUTPUT && d.id() != null && (TeiConfig.SHOW_RECIPE_IDS.get() || mc.options.advancedItemTooltips)) {
         lines.add(Component.translatable("tei.recipes.id", new Object[]{d.id().toString()}).withStyle(ChatFormatting.DARK_GRAY));
      }

      return lines;
   }

   public static record Hover(@Nullable ItemStack stack, @Nullable TeiSlot slot, List<Component> tooltip, Optional<TooltipComponent> extraImage) {
      Hover(@Nullable ItemStack stack, @Nullable TeiSlot slot, List<Component> tooltip) {
         this(stack, slot, tooltip, Optional.empty());
      }
   }

   private static record SlotInfo(
      List<ItemStack> stacks, int generation, @Nullable TagKey<Item> tag, @Nullable List<TagTooltip.Entry> list, int remainderU, boolean chance, boolean notConsumed
   ) {
   }
}
