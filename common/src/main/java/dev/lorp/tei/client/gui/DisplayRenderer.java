package dev.lorp.tei.client.gui;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.core.Reuse;
import dev.lorp.tei.client.DefaultRecipes;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.LeftoverTooltip;
import dev.lorp.tei.client.TagTooltip;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.TooltipHandler;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.external.WidgetTooltipImage;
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

@SuppressWarnings({
   "DataFlowIssue", "IfStatementWithIdenticalBranches", "UnusedReturnValue"
})
public final class DisplayRenderer {
   static boolean offscreen;

   private static boolean holdsEffect(TeiSlot s) {
      return !s.large() && !s.stacks().isEmpty() && dev.lorp.tei.client.effect.EffectIngredients.isEffect(s.stacks().getFirst());
   }

   public static boolean offscreen() {
      return offscreen;
   }
   public static int poseScissor;
   private static final ItemBatch BATCH = new ItemBatch();
   private static final Map<TeiSlot, DisplayRenderer.SlotInfo> SLOT_INFO = new MapMaker().weakKeys().makeMap();

   private static final String[] AMOUNT_TEXT = new String[1024];

   private DisplayRenderer() {
   }

   private static String compactAmount(int amount) {
      String[] suffix = new String[]{"K", "M", "G"};
      double v = amount;
      int i = -1;

      while (v >= 1000.0 && i < suffix.length - 1) {
         v /= 1000.0;
         i++;
      }

      String num = v < 10.0 && Math.floor(v) != v ? String.format(java.util.Locale.ROOT, "%.1f", Math.floor(v * 10.0) / 10.0) : String.valueOf((long)v);
      return num + suffix[i];
   }

   private static void smallCount(GuiGraphics g, net.minecraft.client.gui.Font font, String text, int x, int y) {
      float scale = 0.75F;
      g.pose().pushPose();
      g.pose().translate((float)(x + 17) - font.width(text) * scale, (float)y + 16.0F - 7.0F * scale, 200.0F);
      g.pose().scale(scale, scale, 1.0F);
      g.drawString(font, text, 0, 0, -1, true);
      g.pose().popPose();
   }

   private static String amountText(int amount) {
      if (amount >= 1000) {
         return compactAmount(amount);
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
      int[] b = bounds(d);
      return content(g, d, x, y, mx, my, tick, x + b[0] - 3, y + b[1] - 3, x + b[0] + b[2] + overflowRight(d), y + b[1] + b[3] + 3, true);
   }

   @Nullable
   public static DisplayRenderer.Hover renderEmbedded(GuiGraphics g, TeiDisplay d, int x, int y, int mx, int my, long tick) {
      int[] b = bounds(d);
      return content(g, d, x, y, mx, my, tick, x + b[0] - 3, y + b[1] - 3, x + b[0] + b[2] + overflowRight(d), y + b[1] + b[3] + 3, false);
   }

   private static int[] bounds(TeiDisplay d) {
      try {
         int[] b = d.bounds();
         if (b != null && b.length >= 4) {
            return b;
         }
      } catch (Throwable ignored) {
      }

      int w = 16;
      int h = 16;

      try {
         w = d.width();
         h = d.height();
      } catch (Throwable ignored) {
      }

      return new int[]{0, 0, w, h};
   }

   private static int overflowRight(TeiDisplay d) {
      try {
         return d.overflowRight();
      } catch (Throwable var2) {
         return 0;
      }
   }

   @Nullable
   public static DisplayRenderer.Hover renderScaled(GuiGraphics g, TeiDisplay d, int x, int y, float scale, int mx, int my, long tick) {
      g.pose().pushPose();
      g.pose().translate((float)x, (float)y, 0.0F);
      g.pose().scale(scale, scale, 1.0F);
      int lmx = (int)Math.floor(((float)(mx - x) / scale));
      int lmy = (int)Math.floor(((float)(my - y) / scale));

      DisplayRenderer.Hover var13;
      try {
         int[] b = bounds(d);
         var13 = content(g, d, 0, 0, lmx, lmy, tick, b[0] - 3, b[1] - 3, b[0] + b[2] + overflowRight(d), b[1] + b[3] + 3, true);
      } finally {
         g.pose().popPose();
      }

      return var13;
   }

   @Nullable
   private static DisplayRenderer.Hover content(
      GuiGraphics g, TeiDisplay d, int x, int y, int mx, int my, long tick, int sx0, int sy0, int sx1, int sy1, boolean panel
   ) {
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      int[] b = bounds(d);
      RenderSystem.enableDepthTest();
      if (panel) {
         dev.lorp.tei.api.TeiMenus.Menu look = dev.lorp.tei.api.TeiMenus.get(d.category().id());
         TeiDraw.panel(g, x + b[0] - 4, y + b[1] - 4, b[2] + 8, b[3] + 8, look == null ? 0 : look.panelColor());
      }
      DisplayRenderer.Fail known = FAILS.isEmpty() ? null : FAILS.get(d);
      if (known != null && known.count >= 5) {
         return failed(g, d, known.last, x, y, mx, my);
      }

      com.mojang.blaze3d.vertex.PoseStack.Pose top = g.pose().last();
      org.joml.Matrix4f savedPose = new org.joml.Matrix4f(top.pose());
      org.joml.Matrix3f savedNormal = new org.joml.Matrix3f(top.normal());
      DisplayRenderer.Hover hover = null;
      boolean clip = !offscreen;
      poseScissor++;
      if (clip) {
         g.enableScissor(sx0, sy0, sx1, sy1);
      }

      try {
         int w = d.width();
         int h = d.height();
         d.renderBackground(g, x, y);
         dev.lorp.tei.api.TeiMenus.Menu menu = d instanceof dev.lorp.tei.api.SimpleDisplay sdm && sdm.menuOwned() ? null : dev.lorp.tei.api.TeiMenus.get(d.category().id());
         if (menu != null) {
            dev.lorp.tei.api.TeiMenus.drawAll(menu.background(), g, font, x, y);
         }
         List<TeiSlot> slots = d.renderSlots();

         boolean effects = false;

         for (TeiSlot s : slots) {
            if (s.drawBack() && !d.drawsSlotItself(s)) {
               if (holdsEffect(s)) {
                  effects = true;
               } else {
                  TeiDraw.slot(g, x + s.x(), y + s.y(), s.size());
               }
            }
         }

         if (effects) {
            for (TeiSlot s : slots) {
               if (s.drawBack() && !d.drawsSlotItself(s) && holdsEffect(s)) {
                  TeiDraw.effectSlot(g, x + s.x(), y + s.y());
               }
            }
         }

         d.render(g, font, x, y, mx, my, tick);
         if (menu != null) {
            dev.lorp.tei.api.TeiMenus.drawAll(menu.decorations(), g, font, x, y);
         }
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
            ItemStack st = info.shown().isEmpty() ? ItemStack.EMPTY : slotTag != null ? TagTooltip.rotating(slotTag, info.shown(), tick / 20L) : (current != null ? current.icon(TagTooltip.turn(info.list)) : displayed(info.shown(), tick));
            shown[k] = st;
            if (!st.isEmpty() && !d.drawsSlotItself(sx)) {
               if (current != null) {
                  current.render(g, sxx, sy, true, TagTooltip.turn(info.list));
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

         TeiSlot lit = null;

         for (int kx = 0; kx < n; kx++) {
            TeiSlot sx = slots.get(kx);
            int o = (sx.size() - 16) / 2;
            int sxx = x + sx.x() + o;
            int sy = y + sx.y() + o;
            ItemStack st = shown[kx];
            boolean own = d.drawsSlotItself(sx);
            if (!st.isEmpty() && !own) {
               String label = d.amountLabel(sx, st);
               String text = label != null ? label : (sx.amount() > 0 ? amountText(sx.amount()) : (st.getCount() >= 1000 ? compactAmount(st.getCount()) : null));
               if (text != null && font.width(text) > 16) {
                  g.renderItemDecorations(font, st, sxx, sy, "");
                  smallCount(g, font, text, sxx, sy);
               } else {
                  g.renderItemDecorations(font, st, sxx, sy, text);
               }
            }

            if (!own) {
               slotIcons(g, sx, sxx, sy, infos[kx]);
            }

            if (inside && mx >= x + sx.x() && mx < x + sx.x() + sx.size() && my >= y + sx.y() && my < y + sx.y() + sx.size()) {
               lit = sx;
               if (!st.isEmpty()) {
                  hover = slotHover(mc, d, sx, st, infos[kx].tag, infos[kx].list);
               }
            }
         }

         d.renderOverlay(g, font, x, y);
         if (menu != null) {
            dev.lorp.tei.api.TeiMenus.drawAll(menu.overlay(), g, font, x, y);
         }

         if (lit != null) {
            int edge = lit.drawBack() && holdsEffect(lit) ? 0 : 1;
            TeiDraw.slotHighlight(g, x + lit.x() + edge, y + lit.y() + edge, lit.size() - edge * 2, lit.size() - edge * 2);
         }

         if (hover == null && inside) {
            List<Component> extra = menu != null ? dev.lorp.tei.api.TeiMenus.tooltipAt(menu.tooltips(), mx - x, my - y) : List.of();
            if (extra.isEmpty()) {
               extra = d.tooltip(mx - x, my - y);
            }

            TeiDisplay.DrawnItem drawn = d.drawnItemAt(mx - x, my - y);
            if (drawn != null && !drawn.stack().isEmpty()) {
               // A slot the display draws itself: keep its own tooltip, but tell the screen which item is there.
               hover = new DisplayRenderer.Hover(drawn.stack(), drawn.slot(), extra, d.tooltipImage(mx - x, my - y));
            } else if (!extra.isEmpty()) {
               hover = new DisplayRenderer.Hover(null, null, extra, d.tooltipImage(mx - x, my - y));
            }
         }

         if (known != null) {
            FAILS.remove(d);
         }
      } catch (Throwable t) {
         BATCH.discard();

         try {
            while (g.pose().last() != top && !g.pose().clear()) {
               g.pose().popPose();
            }

            if (g.pose().last() == top) {
               top.pose().set(savedPose);
               top.normal().set(savedNormal);
            }
         } catch (Throwable ignored) {
         }

         DisplayRenderer.Fail f = FAILS.computeIfAbsent(d, k -> new DisplayRenderer.Fail());
         f.count++;
         f.last = t;
         hover = failed(g, d, t, x, y, mx, my);
      } finally {
         if (clip) {
            g.disableScissor();
         }

         poseScissor--;
      }

      return hover;
   }

   private static final java.util.Set<TeiDisplay> FAILED = java.util.Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());
   private static final Map<TeiDisplay, DisplayRenderer.Fail> FAILS = new MapMaker().weakKeys().makeMap();

   private static final class Fail {
      int count;
      Throwable last;
   }

   public static int failedCount() {
      return FAILED.size();
   }

   @Nullable
   private static DisplayRenderer.Hover failed(GuiGraphics g, TeiDisplay d, Throwable t, int x, int y, int mx, int my) {
      if (FAILED.add(d)) {
         dev.lorp.tei.TrulyEnoughItems.LOGGER.warn("[TEI] Recipe {} ({}) failed to draw", d.id(), d.category().id(), t);
      }

      int[] b = bounds(d);
      int x0 = x + b[0];
      int y0 = y + b[1];
      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 300.0F);
      g.fill(x0, y0, x0 + b[2], y0 + b[3], 0x60FF0000);
      g.renderOutline(x0, y0, b[2], b[3], 0xFFFF5555);
      g.pose().popPose();
      if (mx >= x0 && mx < x0 + b[2] && my >= y0 && my < y0 + b[3]) {
         List<Component> lines = new ArrayList<>();
         lines.add(Component.translatable("tei.recipes.draw_error").withStyle(ChatFormatting.RED));
         if (TeiConfig.DEV_MODE.get()) {
            lines.add(Component.literal(String.valueOf(t)).withStyle(ChatFormatting.GRAY));
            if (d.id() != null) {
               lines.add(Component.translatable("tei.recipes.id", d.id().toString()).withStyle(ChatFormatting.DARK_GRAY));
            }
         }

         return new DisplayRenderer.Hover(null, null, lines);
      } else {
         return null;
      }
   }

   private static void slotIcons(GuiGraphics g, TeiSlot s, int sx, int sy, DisplayRenderer.SlotInfo info) {
      if (!s.stacks().isEmpty()) {
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 200.0F);
         if (info.tag != null) {
            TeiDraw.tex(g, TeiDraw.WIDGETS, sx, sy + 12, 0, 252, 4, 4);
         } else if (info.several) {
            TeiDraw.tex(g, TeiDraw.WIDGETS, sx, sy, 8, 252, 4, 4);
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

   private static final DisplayRenderer.SlotInfo NO_INFO = new DisplayRenderer.SlotInfo(List.of(), List.of(), 0, null, null, -1, false, false, false);

   private static ItemStack displayed(List<ItemStack> stacks, long tick) {
      return stacks.get((int)(tick / 20L % (long)stacks.size()));
   }

   private static DisplayRenderer.SlotInfo info(TeiDisplay d, TeiSlot s) {
      if (s.stacks().isEmpty() && s.role() != TeiSlot.Role.CATALYST) {
         return NO_INFO;
      }

      int gen = dev.lorp.tei.client.HiddenStacks.stamp();
      DisplayRenderer.SlotInfo info = SLOT_INFO.get(s);
      if (info != null && info.stacks() == s.stacks() && info.generation() == gen) {
         return info;
      } else {
         List<ItemStack> stacks = dev.lorp.tei.client.HiddenStacks.visible(s.stacks());
         TagKey<Item> tag = TagTooltip.find(s.stacks());
         List<TagTooltip.Entry> list = tag == null && stacks.size() > 1 ? TagTooltip.visibleList(s.stacks()) : null;
         int rem = -1;

         for (ItemStack st : s.role() == TeiSlot.Role.INPUT && showsRemainders(d) ? stacks : List.<ItemStack>of()) {
            ItemStack r = Services.PLATFORM.craftingRemainder(st);
            if (!r.isEmpty()) {
               rem = ItemStack.isSameItem(r, st) ? 12 : 4;
               break;
            }
         }

         if (rem == -1 && s.role() == TeiSlot.Role.INPUT && !stacks.isEmpty()) {
            ItemStack r = Reuse.remainder(d, s, stacks.getFirst());
            if (!r.isEmpty()) {
               rem = ItemStack.isSameItem(r, stacks.getFirst()) ? 12 : 4;
            }
         }

         if (s.role() == TeiSlot.Role.INPUT && !stacks.isEmpty() && Reuse.tool(d, s, stacks.getFirst()) != null) {
            rem = 12;
         }

         boolean chance;
         try {
            float c = d.chance(s);
            chance = c > 0.0F && c < 1.0F;
         } catch (Throwable var11) {
            chance = false;
         }

         boolean mark = s.role() == TeiSlot.Role.CATALYST ? catalystMark(d, s) && couldBeConsumed(d, s) && Reuse.catalyst(d, s) == Reuse.Catalyst.KEPT : s.role() == TeiSlot.Role.INPUT && notConsumed(d, s);
         info = new DisplayRenderer.SlotInfo(s.stacks(), stacks, gen, tag, list, rem, chance, mark, s.role() != TeiSlot.Role.OUTPUT && dev.lorp.tei.client.SlotVariety.several(stacks));
         SLOT_INFO.put(s, info);
         return info;
      }
   }

   private static boolean catalystMark(TeiDisplay d, TeiSlot s) {
      try {
         return d.catalystMark(s);
      } catch (Throwable e) {
         return true;
      }
   }

   private static boolean couldBeConsumed(TeiDisplay d, TeiSlot s) {
      boolean makes = false;
      for (TeiSlot o : d.slots()) {
         makes |= o.role() == TeiSlot.Role.OUTPUT && !o.stacks().isEmpty();
      }

      if (!makes) {
         return false;
      }

      List<ItemStack> stations = d.category().workstations();
      return s.stacks().isEmpty() || !s.stacks().stream().allMatch(st -> stations.stream().anyMatch(w -> w.is(st.getItem())));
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
      } catch (Throwable ignored) {
      }

      return false;
   }

   private static DisplayRenderer.Hover slotHover(
      Minecraft mc, TeiDisplay d, TeiSlot s, ItemStack st, @Nullable TagKey<Item> tag, @Nullable List<TagTooltip.Entry> list
   ) {
      if (tag != null) {
         TagTooltip.Entry entry = new TagTooltip.Entry(tag, info(d, s).shown(), List.of());
         List<ClientTooltipComponent> parts = new ArrayList<>(entry.tooltip());
         parts.removeFirst();
         extras(parts, d, s);
         return new DisplayRenderer.Hover(st, s, List.of(TagTooltip.name(tag)), Optional.of(new WidgetTooltipImage(parts)));
      } else if (list != null) {
         List<ClientTooltipComponent> parts = new ArrayList<>(TagTooltip.listTooltip(list));
         extras(parts, d, s);
         Component head = s.role() == TeiSlot.Role.OUTPUT ? Component.translatable("tei.tooltip.one_of") : TagTooltip.accepts();
         return new DisplayRenderer.Hover(st, s, List.of(head), Optional.of(new WidgetTooltipImage(parts)));
      } else {
         List<Component> lines = slotTooltip(mc, d, s, st);
         LeftoverTooltip leftovers = leftovers(d, s, List.of(st));
         boolean group = dev.lorp.tei.client.SlotVariety.several(info(d, s).shown());
         if (leftovers == null && !group) {
            return new DisplayRenderer.Hover(st, s, lines);
         }

         List<ClientTooltipComponent> parts = new ArrayList<>();
         lines.subList(1, lines.size()).forEach(l -> parts.add(TagTooltip.text(l)));
         if (group) {
            parts.add(new TagTooltip.Client(new TagTooltip(info(d, s).shown())));
         }

         if (leftovers != null) {
            parts.add(leftovers);
         }

         return new DisplayRenderer.Hover(st, s, List.of(lines.getFirst()), Optional.of(new WidgetTooltipImage(parts)));
      }
   }

   private static void extras(List<ClientTooltipComponent> parts, TeiDisplay d, TeiSlot s) {
      for (Component c : d.slotTooltip(s)) {
         parts.add(TagTooltip.text(c));
      }

      for (Component c : chanceLines(d, s)) {
         parts.add(TagTooltip.text(c));
      }

      if (s.note() != null) {
         parts.add(TagTooltip.text(s.note().copy().withStyle(ChatFormatting.DARK_GREEN)));
      }

      LeftoverTooltip leftovers = leftovers(d, s, info(d, s).shown());
      if (leftovers != null) {
         parts.add(leftovers);
      }
   }

   @Nullable
   private static LeftoverTooltip leftovers(TeiDisplay d, TeiSlot s, List<ItemStack> stacks) {
      if (s.role() != TeiSlot.Role.INPUT) {
         return null;
      }

      try {
         DisplayRenderer.SlotInfo info = info(d, s);
         return info.remainderU() >= 0 && !info.notConsumed() ? LeftoverTooltip.of(d, s, stacks) : null;
      } catch (Throwable ignored) {
         return null;
      }
   }

   private static List<Component> slotTooltip(Minecraft mc, TeiDisplay d, TeiSlot s, ItemStack st) {
      List<Component> lines = new ArrayList<>(
         s.role() == TeiSlot.Role.OUTPUT && mc.screen instanceof RecipeScreen
            ? TooltipHandler.outputTooltip(d, () -> Screen.getTooltipFromItem(mc, st))
            : Screen.getTooltipFromItem(mc, st)
      );
      lines.addAll(d.slotTooltip(s));
      lines.addAll(chanceLines(d, s));
      if (s.note() != null) {
         lines.add(s.note().copy().withStyle(ChatFormatting.DARK_GREEN));
      }

      int options = info(d, s).shown().size();
      if (options > 1) {
         lines.add(Component.translatable("tei.recipes.alternatives", options).withStyle(ChatFormatting.DARK_GRAY));
      }

      if (s.role() == TeiSlot.Role.OUTPUT && d.id() != null && (TeiConfig.SHOW_RECIPE_IDS.get() || TeiConfig.DEV_MODE.get() || mc.options.advancedItemTooltips)) {
         lines.add(Component.translatable("tei.recipes.id", d.id().toString()).withStyle(ChatFormatting.DARK_GRAY));
      }

      return lines;
   }

   private static List<Component> chanceLines(TeiDisplay d, TeiSlot s) {
      List<Component> out = new ArrayList<>(1);
      try {
         DisplayRenderer.SlotInfo info = info(d, s);
         if (info.chance() && s.role() != TeiSlot.Role.CATALYST && !saysPercent(d, s)) {
            float c = d.chance(s);
            String pct = String.format(java.util.Locale.ROOT, "%.1f", c * 100.0F);
            if (pct.endsWith(".0")) {
               pct = pct.substring(0, pct.length() - 2);
            }

            String key = s.role() == TeiSlot.Role.OUTPUT ? "tei.tooltip.chance.produce" : "tei.tooltip.chance.consume";
            out.add(Component.translatable(key, pct + "%").withStyle(ChatFormatting.GOLD));
         }
      } catch (Throwable ignored) {
      }

      return out;
   }

   private static boolean saysPercent(TeiDisplay d, TeiSlot s) {
      for (Component line : d.slotTooltip(s)) {
         if (TeiDisplay.PERCENT.matcher(line.getString()).find()) {
            return true;
         }
      }

      return false;
   }

   public record Hover(@Nullable ItemStack stack, @Nullable TeiSlot slot, List<Component> tooltip, Optional<TooltipComponent> extraImage) {
      Hover(@Nullable ItemStack stack, @Nullable TeiSlot slot, List<Component> tooltip) {
         this(stack, slot, tooltip, Optional.empty());
      }
   }

   private record SlotInfo(
      List<ItemStack> stacks, List<ItemStack> shown, int generation, @Nullable TagKey<Item> tag, @Nullable List<TagTooltip.Entry> list, int remainderU, boolean chance, boolean notConsumed,
      boolean several
   ) {
   }
}
