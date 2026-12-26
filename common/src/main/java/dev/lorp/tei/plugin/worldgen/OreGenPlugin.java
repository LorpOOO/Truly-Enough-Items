package dev.lorp.tei.plugin.worldgen;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.Biomes;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.worldgen.OreData;
import dev.lorp.tei.worldgen.OreInfo;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

@TeiPlugin
public final class OreGenPlugin implements ITeiPlugin {
   private static final int W = 160;
   public static final TeiCategory OREGEN = new TeiCategory(
      TrulyEnoughItems.id("ore_generation"),
      Component.translatable("tei.category.tei.ore_generation"),
      new ItemStack(Items.DEEPSLATE_DIAMOND_ORE),
      160,
      54,
      List.of(),
      110
   );
   public static final TeiCategory GEODE = new TeiCategory(
      TrulyEnoughItems.id("geode_generation"),
      Component.translatable("tei.category.tei.geode_generation"),
      new ItemStack(Items.BUDDING_AMETHYST),
      160,
      90,
      List.of(),
      111
   );
   private static final int INFO_X = 70;
   private static final int LINE = 10;
   private static final int LINES_Y = 21;
   private static final int CHART_H = 62;
   private static final int GAP = 4;
   private static final int GEODE_ROWS = 4;
   private static final int MAX_BIOME_LINES = 12;

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("ore_generation");
   }

   @Override
   public void register(TeiRegistry r) {
      List<OreInfo> features = OreData.features();
      if (!features.isEmpty()) {
         r.addCategory(OREGEN);
         r.addCategory(GEODE);
         List<SimpleDisplay> out = new ArrayList<>();

         for (int i = 0; i < features.size(); i++) {
            OreInfo info = features.get(i);

            try {
               out.add(info.geode() ? geode(info, i) : ore(info, i));
            } catch (Throwable var7) {
               TrulyEnoughItems.LOGGER.debug("[TEI] ore display {} failed", info.feature(), var7);
            }
         }

         r.addDisplays(out);
      }
   }

   private static ResourceLocation displayId(String kind, OreInfo info, int index) {
      ResourceLocation f = info.feature();
      return TrulyEnoughItems.id(kind + "/" + f.getNamespace() + "/" + f.getPath() + "/" + index);
   }

   private static SimpleDisplay ore(OreInfo info, int index) {
      List<OreInfo.Target> targets = info.targets();
      int top = LINES_Y + 3 * LINE + GAP;
      SimpleDisplay.Builder b = SimpleDisplay.builder(OREGEN, displayId("ore", info, index)).size(W, top + chartHeight(info));

      for (OreInfo.Target t : targets) {
         TeiSlot in = TeiSlot.input(0, 0, stacks(t.replaces()));
         if (t.chance() < 1.0F) {
            in = in.withNote(Component.translatable("tei.ores.replace_chance", new Object[]{pct(t.chance())}));
         }

         b.slot(in);
         b.slot(
            new TeiSlot(
               46,
               0,
               stacks(List.of(t.ore())),
               TeiSlot.Role.OUTPUT,
               false,
               0,
               Component.translatable("tei.ores.vein_size", info.size()),
               true
            )
         );
      }

      b.decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 20, y));
      return new OreGenPlugin.OreDisplay(b, info, top);
   }

   private static SimpleDisplay geode(OreInfo info, int index) {
      int top = GEODE_ROWS * 18 + GAP;
      SimpleDisplay.Builder b = SimpleDisplay.builder(GEODE, displayId("geode", info, index)).size(W, top + chartHeight(info));
      List<OreInfo.Layer> l = info.layers();
      String[] names = new String[]{"filling", "inner", "alternate_inner", "middle", "outer", "placements"};
      int[][] pos = new int[][]{{0, 0}, {0, 18}, {46, 18}, {0, 36}, {0, 54}, {46, 0}};

      for (int i = 0; i < Math.min(l.size(), names.length); i++) {
         OreInfo.Layer layer = l.get(i);
         MutableComponent note = Component.translatable("tei.ores.geode." + names[i]);
         if (layer.chance() < 1.0F) {
            note.append(" · ").append(Component.translatable("tei.ores.chance", new Object[]{pct(layer.chance())}));
         }

         b.slot(new TeiSlot(pos[i][0], pos[i][1], stacks(layer.blocks()), TeiSlot.Role.OUTPUT, false, layer.amount(), note, true));
      }

      b.decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 20, y + 18));
      return new OreGenPlugin.OreDisplay(b, info, top);
   }

   private static int chartHeight(OreInfo info) {
      return info.height().type() == OreInfo.Height.NONE ? 0 : CHART_H;
   }

   private static List<ItemStack> stacks(List<ResourceLocation> blocks) {
      Set<Item> items = new LinkedHashSet<>();

      for (ResourceLocation id : blocks) {
         Item item = ((Block)BuiltInRegistries.BLOCK.get(id)).asItem();
         if (item != Items.AIR) {
            items.add(item);
         }
      }

      List<ItemStack> out = new ArrayList<>(items.size());

      for (Item i : items) {
         out.add(new ItemStack(i));
      }

      return out;
   }

   private static String pct(float chance) {
      return TeiDraw.number((double)(chance * 100.0F));
   }

   static Component dimensionName(ResourceLocation id) {
      return Component.translatableWithFallback(id.toLanguageKey("dimension"), Biomes.pretty(id.getPath()));
   }

   private static final class OreDisplay extends SimpleDisplay {
      private static final ResourceLocation STONE = ResourceLocation.withDefaultNamespace("stone");
      private static final ResourceLocation DEEPSLATE = ResourceLocation.withDefaultNamespace("deepslate");
      private static final int DEEPSLATE_BELOW = 0;
      private static final int STONE_ABOVE = 8;
      private static final int SWITCH_Y = 22;
      private static final int BUTTON = 12;
      private static final int OUTPUT_END = 64;
      private static final int SURFACE = 70;
      private static final int DEFAULT_BOTTOM = -64;
      private static final int DEFAULT_TOP = 319;
      private static final int BAR = 17;
      private static final int BAR_GAP = 2;
      private static final int TALLEST = 36;
      private static final int SHORTEST = 4;
      private static final int PLOT_Y = 12;
      private static final int BLACK = 0xFF000000;
      private static final int GRAY = 0xFF404040;
      private static final int[] PLAIN = {0xFFC6C6C6, 0xFFFFFFFF, 0xFF555555};
      private static final int[] MOUNTAIN = {0xFF6B6B6B, 0xFF9A9A9A, 0xFF373737};
      private static final int[] BEST = {0xFF6FB83F, 0xFFB5E68F, 0xFF3A6B1C};
      private final OreInfo info;
      private final int chartY;
      private volatile int biomeOffset;
      private volatile int shownBiome;
      @Nullable
      private HeightChart chart;
      @Nullable
      private List<Component> facts;
      private volatile int selected = -1;
      private int chartFor = -1;
      private int chartBottom;
      private int chartTop = Integer.MIN_VALUE;

      OreDisplay(SimpleDisplay.Builder b, OreInfo info, int chartY) {
         super(b);
         this.info = info;
         this.chartY = chartY;
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }

      private List<ResourceLocation> biomes() {
         return this.info.biomes();
      }

      private int currentBiome(long tick) {
         return Math.floorMod((int)(tick / 20L) + this.biomeOffset, this.biomes().size());
      }

      @Nullable
      private HeightChart chart() {
         int bottom = this.info.dimMinY();
         int top = this.info.dimTopY();
         if (bottom == OreInfo.NO_DIM) {
            Minecraft mc = Minecraft.getInstance();
            bottom = mc.level != null ? mc.level.getMinBuildHeight() : DEFAULT_BOTTOM;
            top = mc.level != null ? mc.level.getMaxBuildHeight() - 1 : DEFAULT_TOP;
         }

         if (this.selected < 0) {
            this.selected = this.mostCommon(bottom, top);
         }

         if (this.chartTop != top || this.chartBottom != bottom || this.chartFor != this.selected) {
            this.chart = this.chart(this.selected, bottom, top);
            this.chartFor = this.selected;
            this.chartBottom = bottom;
            this.chartTop = top;
         }

         return this.chart;
      }

      @Nullable
      private HeightChart chart(int target, int bottom, int top) {
         return HeightChart.of(this.info.height(), bottom, top, this.highOre() ? top : SURFACE, y -> this.present(target, y));
      }

      private int mostCommon(int bottom, int top) {
         int best = 0;
         double most = 0.0;
         for (int i = 0; i < this.info.targets().size(); i++) {
            HeightChart c = this.chart(i, bottom, top);
            if (c != null && c.part() > most + 0.001) {
               most = c.part();
               best = i;
            }
         }

         return best;
      }

      private boolean replaces(int target, ResourceLocation rock) {
         return target < this.info.targets().size() && this.info.targets().get(target).replaces().contains(rock);
      }

      private double present(int target, int y) {
         boolean deep = this.replaces(target, DEEPSLATE);
         boolean shallow = this.replaces(target, STONE);
         boolean split = deep != shallow
            && java.util.stream.IntStream.range(0, this.info.targets().size()).anyMatch(i -> this.replaces(i, deep ? STONE : DEEPSLATE));
         if (!split) {
            return 1.0;
         }

         double stone = Math.max(0.0, Math.min(1.0, (double)(y - DEEPSLATE_BELOW) / (STONE_ABOVE - DEEPSLATE_BELOW)));
         return deep ? 1.0 - stone : stone;
      }

      private boolean switchable() {
         return !this.info.geode() && this.info.targets().size() > 1;
      }

      private void choose(int step) {
         this.chart();
         this.selected = Math.floorMod(this.selected + step, this.info.targets().size());
      }

      private int switchArrow(int rx, int ry) {
         if (!this.switchable()) {
            return 0;
         }

         return inside(rx, ry, 0, SWITCH_Y, BUTTON, BUTTON) ? -1 : inside(rx, ry, OUTPUT_END - BUTTON, SWITCH_Y, BUTTON, BUTTON) ? 1 : 0;
      }

      @Override
      public List<TeiSlot> renderSlots() {
         List<TeiSlot> all = this.slots();
         int targets = this.info.targets().size();
         if (!this.switchable() || all.size() < targets * 2) {
            return all;
         }

         this.chart();
         List<TeiSlot> out = new ArrayList<>(all.subList(this.selected * 2, this.selected * 2 + 2));
         out.addAll(all.subList(targets * 2, all.size()));
         return out;
      }

      @Override
      public TeiDisplay forLookup(ItemStack stack, boolean uses) {
         if (this.switchable()) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            for (int i = 0; i < this.info.targets().size(); i++) {
               OreInfo.Target t = this.info.targets().get(i);
               if (t.ore().equals(id) || t.replaces().contains(id)) {
                  this.selected = i;
                  break;
               }
            }
         }

         return this;
      }

      @Override
      public boolean mouseClicked(double relX, double relY, int button) {
         int rx = (int)Math.floor(relX);
         int ry = (int)Math.floor(relY);
         if ((button == 0 || button == 1) && !this.biomes().isEmpty() && inside(rx, ry, INFO_X, 0, W - INFO_X, 18)) {
            return this.onBiomeIcon(rx)
               ? RecipeScreen.openBiome(this.biomes().get(Math.min(this.shownBiome, this.biomes().size() - 1)))
               : RecipeScreen.openBiomes(this.biomes());
         }

         int arrow = button == 0 ? this.switchArrow(rx, ry) : 0;
         if (arrow == 0) {
            return false;
         }

         this.choose(arrow);
         Minecraft.getInstance()
            .getSoundManager()
            .play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
         return true;
      }

      private boolean onBiomeIcon(int rx) {
         return this.biomes().size() == 1 || rx < INFO_X + 18;
      }

      private boolean highOre() {
         return this.info.geode()
            || this.info.feature().getPath().contains("emerald")
            || this.info.targets().stream().anyMatch(t -> t.ore().getPath().contains("emerald"));
      }

      @Override
      public void render(GuiGraphics g, Font font, int x, int y, int mouseX, int mouseY, long tick) {
         super.render(g, font, x, y, mouseX, mouseY, tick);
         int rx = mouseX - x;
         int ry = mouseY - y;
         if (!this.biomes().isEmpty()) {
            TeiDraw.slot(g, x + INFO_X, y, 18);
            this.shownBiome = this.currentBiome(tick);
            ResourceLocation biome = this.biomes().get(this.shownBiome);
            Biomes.renderIcon(g, biome, x + INFO_X + 1, y + 1);
            if (inside(rx, ry, INFO_X, 0, 18, 18)) {
               TeiDraw.slotHighlight(g, x + INFO_X + 1, y + 1, 16, 16);
            }

            Component where = this.biomes().size() == 1 ? Biomes.name(biome) : Component.translatable("tei.ores.biome_count", this.biomes().size());
            if (inside(rx, ry, INFO_X + 18, 0, W - INFO_X - 18, 18)) {
               where = where.copy().withStyle(ChatFormatting.UNDERLINE);
            }

            TeiDraw.fit(g, font, where, x + INFO_X + 21, y + 5, W - INFO_X - 21, BLACK, true);
         }

         List<Component> facts = this.facts();
         for (int i = 0; i < facts.size(); i++) {
            TeiDraw.fit(g, font, facts.get(i), x + INFO_X, y + LINES_Y + i * LINE, W - INFO_X, BLACK, true);
         }

         if (this.switchable()) {
            this.chart();
            int arrow = this.switchArrow(rx, ry);
            TeiDraw.button(g, x, y + SWITCH_Y, BUTTON, BUTTON, TeiDraw.ARROW_U, TeiDraw.ARROW_V, arrow < 0, true);
            TeiDraw.button(g, x + OUTPUT_END - BUTTON, y + SWITCH_Y, BUTTON, BUTTON, TeiDraw.ARROW_U + BUTTON, TeiDraw.ARROW_V, arrow > 0, true);
            String at = this.selected + 1 + "/" + this.info.targets().size();
            g.drawString(font, at, x + (OUTPUT_END - font.width(at)) / 2, y + SWITCH_Y + 2, BLACK, false);
         }

         HeightChart c = this.chart();
         if (c == null && this.info.height().type() != OreInfo.Height.NONE) {
            TeiDraw.fit(g, font, Component.translatable("tei.ores.nowhere"), x, y + this.chartY + 1, W, GRAY, true);
         } else if (c != null) {
            this.drawChart(g, font, c, x, y + this.chartY, rx, ry);
         }
      }

      private void drawChart(GuiGraphics g, Font font, HeightChart c, int x, int y, int rx, int ry) {
         TeiDraw.fit(g, font, best(c), x, y + 1, W, GRAY, true);
         int top = y + PLOT_Y;
         int bottom = y + CHART_H;
         g.fill(x, top, x + W, bottom, 0xFF373737);
         g.fill(x + 1, top + 1, x + W, bottom, -1);
         g.fill(x + 1, top + 1, x + W - 1, bottom - 1, 0xFF8B8B8B);
         int hovered = this.barAt(c, rx, ry);

         for (int i = 0; i < c.bars().size(); i++) {
            HeightChart.Bar b = c.bars().get(i);
            int left = x + barX(c, i);
            int height = b.height() <= 0.0 ? 0 : Math.max(SHORTEST, (int)Math.round(TALLEST * b.height()));
            int barTop = bottom - 2 - height;
            if (i == hovered) {
               g.fill(left - 1, top + 1, left + BAR + 1, bottom - 1, 0x60FFFFFF);
            }

            if (height > 0) {
               bar(g, left, barTop, height, b.best() ? BEST : b.mountain() ? MOUNTAIN : PLAIN);
            }

            String label = String.valueOf(b.middle());
            g.pose().pushPose();
            g.pose().translate(left + BAR / 2.0F, barTop - 9.0F, 0.0F);
            float scale = Math.min(1.0F, (BAR + 1.0F) / font.width(label));
            g.pose().scale(scale, scale, 1.0F);
            g.drawString(font, label, -font.width(label) / 2, 0, -1, true);
            g.pose().popPose();
         }
      }

      private static void bar(GuiGraphics g, int x, int y, int height, int[] colors) {
         g.fill(x, y, x + BAR, y + height, BLACK);
         g.fill(x + 1, y + 1, x + BAR - 1, y + height - 1, colors[1]);
         g.fill(x + 2, y + 2, x + BAR - 1, y + height - 1, colors[2]);
         g.fill(x + 2, y + 2, x + BAR - 2, y + height - 2, colors[0]);
      }

      private static int barX(HeightChart c, int index) {
         int width = c.bars().size() * (BAR + BAR_GAP) - BAR_GAP;
         return (W - width) / 2 + index * (BAR + BAR_GAP);
      }

      private int barAt(HeightChart c, int rx, int ry) {
         if (ry >= this.chartY + PLOT_Y && ry < this.chartY + CHART_H) {
            for (int i = 0; i < c.bars().size(); i++) {
               if (rx >= barX(c, i) - 1 && rx < barX(c, i) + BAR + 1) {
                  return i;
               }
            }
         }

         return -1;
      }

      private static boolean inside(int rx, int ry, int x, int y, int width, int height) {
         return rx >= x && rx < x + width && ry >= y && ry < y + height;
      }

      private static Component best(HeightChart c) {
         if (c.from() == c.to()) {
            return Component.translatable("tei.ores.only", c.from());
         } else if (c.bars().stream().allMatch(HeightChart.Bar::best)) {
            return Component.translatable("tei.ores.even", c.from(), c.to());
         } else {
            return c.bestFrom() == c.bestTo()
               ? Component.translatable("tei.ores.best", c.bestFrom())
               : Component.translatable("tei.ores.best_range", c.bestFrom(), c.bestTo());
         }
      }

      private List<Component> facts() {
         if (this.facts == null) {
            this.facts = this.describe();
         }

         return this.facts;
      }

      private List<Component> describe() {
         List<Component> out = new ArrayList<>(3);
         if (this.info.countMin() != -1 && this.info.countMax() != -1) {
            out.add(
               this.info.countMin() == this.info.countMax()
                  ? Component.translatable("tei.ores.veins", this.info.countMin())
                  : Component.translatable("tei.ores.veins_range", this.info.countMin(), this.info.countMax())
            );
         } else if (this.info.rarity() != -1) {
            out.add(Component.translatable("tei.ores.rarity_chance", this.info.rarity()));
         }

         if (!this.info.geode()) {
            out.add(Component.translatable("tei.ores.vein_size", this.info.size()));
            if (this.info.discard() >= 1.0F) {
               out.add(Component.translatable("tei.ores.air_never"));
            } else if (this.info.discard() > 0.0F) {
               out.add(Component.translatable("tei.ores.air", OreGenPlugin.pct(this.info.discard())));
            }
         }

         return out;
      }

      private boolean onAirLine(int rx, int ry) {
         int line = this.facts().size() - 1;
         return !this.info.geode() && this.info.discard() > 0.0F && inside(rx, ry, INFO_X, LINES_Y + line * LINE - 1, W - INFO_X, LINE);
      }

      @Override
      public boolean mouseScrolled(double relX, double relY, double delta) {
         if (this.switchable() && inside((int)Math.floor(relX), (int)Math.floor(relY), 0, 0, OUTPUT_END, SWITCH_Y + BUTTON)) {
            this.choose(delta > 0.0 ? -1 : 1);
            return true;
         }

         if (this.biomes().size() > 1 && inside((int)Math.floor(relX), (int)Math.floor(relY), INFO_X, 0, W - INFO_X, 18)) {
            this.biomeOffset = this.biomeOffset - (int)Math.signum(delta);
            this.shownBiome = Math.floorMod(this.shownBiome - (int)Math.signum(delta), this.biomes().size());
            return true;
         } else {
            return false;
         }
      }

      @Override
      public List<Component> tooltip(int relX, int relY) {
         if (!this.biomes().isEmpty() && inside(relX, relY, INFO_X, 0, W - INFO_X, 18)) {
            return this.biomeTooltip(this.onBiomeIcon(relX));
         } else if (this.switchable() && inside(relX, relY, 0, SWITCH_Y, OUTPUT_END, BUTTON)) {
            return List.of(
               Component.translatable("tei.ores.switch"), Component.translatable("tei.ores.switch.hint").withStyle(ChatFormatting.GRAY)
            );
         } else if (this.onAirLine(relX, relY)) {
            return List.of(
               Component.translatable("tei.ores.air_tip", OreGenPlugin.pct(this.info.discard())),
               Component.translatable("tei.ores.air_tip.advice").withStyle(ChatFormatting.GRAY)
            );
         }

         HeightChart c = this.chart();
         return c != null && relY >= this.chartY ? this.chartTooltip(c, this.barAt(c, relX, relY)) : super.tooltip(relX, relY);
      }

      private double blocks(HeightChart.Bar b) {
         double veins = this.info.countMin() != -1 && this.info.countMax() != -1 ? (this.info.countMin() + this.info.countMax()) / 2.0 : 1.0;
         if (this.info.rarity() > 0) {
            veins /= this.info.rarity();
         }

         float chance = this.info.targets().get(Math.max(0, this.selected)).chance();
         return veins * b.odds() * chance * VeinBlocks.average(this.info.size(), this.info.scattered());
      }

      private static String amount(double blocks) {
         if (blocks < 0.01) {
            return "<0.01";
         }

         return TeiDraw.number(blocks >= 10.0 ? Math.round(blocks) : blocks >= 1.0 ? Math.round(blocks * 10.0) / 10.0 : blocks);
      }

      private List<Component> chartTooltip(HeightChart c, int index) {
         List<Component> lines = new ArrayList<>();
         if (index >= 0) {
            HeightChart.Bar b = c.bars().get(index);
            lines.add(b.from() == b.to() ? Component.translatable("tei.ores.bar.at", b.from()) : Component.translatable("tei.ores.bar.range", b.from(), b.to()));
            long percent = Math.round(b.share() * 100.0);
            String share = percent == 0L ? "<1" : String.valueOf(percent);
            lines.add(
               (this.info.geode() ? Component.translatable("tei.ores.bar.share", share) : Component.translatable("tei.ores.bar.blocks", amount(this.blocks(b)), share))
                  .withStyle(b.best() ? ChatFormatting.GREEN : ChatFormatting.GRAY)
            );
            if (b.mountain()) {
               lines.add(Component.translatable("tei.ores.bar.mountain").withStyle(ChatFormatting.GRAY));
            }
         } else {
            lines.add(best(c));
            lines.add(Component.translatable("tei.ores.chart_tip").withStyle(ChatFormatting.GRAY));
         }

         if (c.from() != c.to()) {
            lines.add(Component.translatable("tei.ores.range", c.from(), c.to()).withStyle(ChatFormatting.DARK_GRAY));
         }

         return lines;
      }

      private List<Component> biomeTooltip(boolean icon) {
         List<ResourceLocation> list = this.biomes();
         List<Component> lines = Biomes.tooltip(list.get(Math.min(this.shownBiome, list.size() - 1)));
         if (list.size() > 1) {
            lines.add(Component.translatable("tei.ores.biomes", list.size()).withStyle(ChatFormatting.GRAY));

            List<Component> names = new ArrayList<>(list.size());
            for (var b : list) {
               names.add(Biomes.name(b));
            }

            dev.lorp.tei.client.LongList.append(lines, names, MAX_BIOME_LINES, ChatFormatting.DARK_GRAY);
         }

         if (!this.info.dimensions().isEmpty()) {
            lines.add(Component.translatable("tei.ores.dimensions", this.dimensions()).withStyle(ChatFormatting.GRAY));
         }

         lines.add(Component.translatable(icon ? "tei.biome.click_tags" : "tei.biome.click_all").withStyle(ChatFormatting.DARK_GRAY));
         if (list.size() > 1) {
            lines.add(Component.translatable("tei.ores.scroll_biomes").withStyle(ChatFormatting.DARK_GRAY));
         }

         return lines;
      }

      private Component dimensions() {
         MutableComponent c = Component.empty();
         List<ResourceLocation> dims = this.info.dimensions();

         for (int i = 0; i < dims.size(); i++) {
            if (i > 0) {
               c.append(", ");
            }

            c.append(OreGenPlugin.dimensionName(dims.get(i)).copy().withStyle(ChatFormatting.WHITE));
         }

         return c;
      }
   }
}
