package dev.lorp.tei.plugin.worldgen;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.worldgen.OreData;
import dev.lorp.tei.worldgen.OreInfo;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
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
   private static final ResourceLocation DISTRIBUTION = TrulyEnoughItems.id("textures/gui/widgets.png");
   private static final ResourceLocation MISSING_BIOME = TrulyEnoughItems.id("textures/gui/biome/missing.png");
   private static final Map<ResourceLocation, ResourceLocation> BIOME_ICONS = new ConcurrentHashMap<>();
   private static final int LABEL = -16777216;
   private static final int GRAPH_X = 64;
   private static final int BIOME_X = 96;
   private static final int BIOME_Y = 18;
   private static final int BARRIER_X = 142;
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
      int h = Math.max(64, 18 + 18 * targets.size());
      SimpleDisplay.Builder b = SimpleDisplay.builder(OREGEN, displayId("ore", info, index)).size(160, h);

      for (int i = 0; i < targets.size(); i++) {
         OreInfo.Target t = targets.get(i);
         int y = 18 + i * 18;
         TeiSlot in = TeiSlot.input(0, y, stacks(t.replaces()));
         if (t.chance() < 1.0F) {
            in = in.withNote(Component.translatable("tei.ores.replace_chance", new Object[]{pct(t.chance())}));
         }

         b.slot(in);
         b.slot(
            new TeiSlot(
               46,
               y,
               stacks(List.of(t.ore())),
               TeiSlot.Role.OUTPUT,
               false,
               info.size(),
               Component.translatable("tei.ores.vein_size", new Object[]{info.size()}),
               true
            )
         );
      }

      int rows = targets.size();
      b.decorate((g, font, x, yx, mx, my, tick) -> {
         for (int i = 0; i < rows; i++) {
            TeiDraw.emptyArrow(g, x + 20, yx + 18 + i * 18);
         }
      });
      return new OreGenPlugin.OreDisplay(b, info);
   }

   private static SimpleDisplay geode(OreInfo info, int index) {
      SimpleDisplay.Builder b = SimpleDisplay.builder(GEODE, displayId("geode", info, index)).size(160, 90);
      List<OreInfo.Layer> l = info.layers();
      String[] names = new String[]{"filling", "inner", "alternate_inner", "middle", "outer", "placements"};
      int[][] pos = new int[][]{{0, 18}, {0, 36}, {46, 36}, {0, 54}, {0, 72}, {46, 18}};

      for (int i = 0; i < Math.min(l.size(), names.length); i++) {
         OreInfo.Layer layer = l.get(i);
         MutableComponent note = Component.translatable("tei.ores.geode." + names[i]);
         if (layer.chance() < 1.0F) {
            note.append(" · ").append(Component.translatable("tei.ores.chance", new Object[]{pct(layer.chance())}));
         }

         b.slot(new TeiSlot(pos[i][0], pos[i][1], stacks(layer.blocks()), TeiSlot.Role.OUTPUT, false, layer.amount(), note, true));
      }

      b.decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 20, y + 36));
      return new OreGenPlugin.OreDisplay(b, info);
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

   private static String pretty(String path) {
      String[] parts = path.substring(path.lastIndexOf(47) + 1).split("_");
      StringBuilder sb = new StringBuilder();

      for (String p : parts) {
         if (!p.isEmpty()) {
            if (!sb.isEmpty()) {
               sb.append(' ');
            }

            sb.append(p.substring(0, 1).toUpperCase(Locale.ROOT)).append(p.substring(1));
         }
      }

      return sb.toString();
   }

   static Component biomeName(ResourceLocation id) {
      return Component.translatableWithFallback(id.toLanguageKey("biome"), pretty(id.getPath()));
   }

   static Component dimensionName(ResourceLocation id) {
      return Component.translatableWithFallback(id.toLanguageKey("dimension"), pretty(id.getPath()));
   }

   static ResourceLocation biomeIcon(ResourceLocation biome) {
      return BIOME_ICONS.computeIfAbsent(
         biome,
         b -> {
            ResourceManager rm = Minecraft.getInstance().getResourceManager();

            for (ResourceLocation c : List.of(
               TrulyEnoughItems.id("textures/gui/biome/" + b.getNamespace() + "/" + b.getPath() + ".png"),
               ResourceLocation.fromNamespaceAndPath(b.getNamespace(), "textures/biome/" + b.getPath() + ".png")
            )) {
               if (rm.getResource(c).isPresent()) {
                  return c;
               }
            }

            return MISSING_BIOME;
         }
      );
   }

   private static final class OreDisplay extends SimpleDisplay {
      private final OreInfo info;
      private volatile int biomeOffset;
      private volatile int shownBiome;
      private static final int BEST_CAP = 70;

      OreDisplay(SimpleDisplay.Builder b, OreInfo info) {
         super(b);
         this.info = info;
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }

      private List<ResourceLocation> biomes() {
         return this.info.biomes();
      }

      private int currentBiome(long tick) {
         int n = this.biomes().size();
         return Math.floorMod((int)(tick / 20L) + this.biomeOffset, n);
      }

      @Override
      public void render(GuiGraphics g, Font font, int x, int y, int mouseX, int mouseY, long tick) {
         super.render(g, font, x, y, mouseX, mouseY, tick);
         this.drawGraph(g, font, x, y);
         if (!this.biomes().isEmpty()) {
            TeiDraw.slot(g, x + 96, y + 18, 18);
            this.shownBiome = this.currentBiome(tick);
            ResourceLocation biome = this.biomes().get(this.shownBiome);
            g.blit(OreGenPlugin.biomeIcon(biome), x + 96 + 1, y + 18 + 1, 0.0F, 0.0F, 16, 16, 16, 16);
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            if (this.biomes().size() > 1) {
               TeiDraw.tex(g, TeiDraw.WIDGETS, x + 96 + 1, y + 18 + 1, 8, 252, 4, 4);
            }

            g.pose().popPose();
            if (inside(mouseX - x, mouseY - y, 96, 18)) {
               TeiDraw.slotHighlight(g, x + 96 + 1, y + 18 + 1, 16, 16);
            }
         }

         if (!this.info.geode() && this.info.discard() > 0.0F) {
            TeiDraw.slot(g, x + 142, y + 18, 18);
            g.renderItem(new ItemStack(Items.BARRIER), x + 142 + 1, y + 18 + 1);
            if (inside(mouseX - x, mouseY - y, 142, 18)) {
               TeiDraw.slotHighlight(g, x + 142 + 1, y + 18 + 1, 16, 16);
            }
         }

         Component freq = this.frequency();
         if (freq != null) {
            g.drawString(font, freq, x + 160 - font.width(freq), y + 45 - 9 / 2, -16777216, false);
         }

         Component best = this.info.geode() ? null : this.bestHeight();
         if (best != null) {
            TeiDraw.fit(g, font, best, x + 160 - Math.min(font.width(best), 64), y + 56 - 9 / 2, 64);
         }
      }

      private static boolean inside(int rx, int ry, int sx, int sy) {
         return rx >= sx && rx < sx + 18 && ry >= sy && ry < sy + 18;
      }

      @Override
      public boolean mouseScrolled(double relX, double relY, double delta) {
         if (this.biomes().size() > 1 && inside((int)Math.floor(relX), (int)Math.floor(relY), 96, 18)) {
            this.biomeOffset = this.biomeOffset - (int)Math.signum(delta);
            this.shownBiome = Math.floorMod(this.shownBiome - (int)Math.signum(delta), this.biomes().size());
            return true;
         } else {
            return false;
         }
      }

      @Override
      public List<Component> tooltip(int relX, int relY) {
         if (!this.biomes().isEmpty() && inside(relX, relY, 96, 18)) {
            return this.biomeTooltip();
         } else if (!this.info.geode() && this.info.discard() > 0.0F && inside(relX, relY, 142, 18)) {
            return List.of(
               Component.translatable("tei.ores.discard_on_air"),
               Component.translatable("tei.ores.chance", new Object[]{OreGenPlugin.pct(this.info.discard())}).withStyle(ChatFormatting.GOLD)
            );
         } else {
            return this.info.height().type() != 0 && relX >= 64 && relX < 96 && relY >= 0 && relY < 16 ? this.graphTooltip() : super.tooltip(relX, relY);
         }
      }

      @Nullable
      private Component frequency() {
         if (this.info.countMin() != -1 && this.info.countMax() != -1) {
            return this.info.countMin() == this.info.countMax()
               ? Component.translatable("tei.ores.veins_per_chunk", new Object[]{this.info.countMin()})
               : Component.translatable("tei.ores.veins_per_chunk_range", new Object[]{this.info.countMin(), this.info.countMax()});
         } else {
            return this.info.rarity() != -1 ? Component.translatable("tei.ores.rarity_chance", new Object[]{this.info.rarity()}) : null;
         }
      }

      private List<Component> biomeTooltip() {
         Minecraft mc = Minecraft.getInstance();
         List<ResourceLocation> list = this.biomes();
         ResourceLocation current = list.get(Math.min(this.shownBiome, list.size() - 1));
         List<Component> lines = new ArrayList<>();
         lines.add(OreGenPlugin.biomeName(current));
         if (mc.options.advancedItemTooltips) {
            lines.add(Component.literal(current.toString()).withStyle(ChatFormatting.DARK_GRAY));
         }

         String mod = Services.PLATFORM.modName(current.getNamespace()).orElse(current.getNamespace());
         lines.add(Component.literal(mod).withStyle(ChatFormatting.BLUE));
         if (list.size() > 1) {
            lines.add(Component.translatable("tei.ores.biomes", new Object[]{list.size()}).withStyle(ChatFormatting.GRAY));

            for (int i = 0; i < Math.min(list.size(), 12); i++) {
               lines.add(Component.literal(" ").append(OreGenPlugin.biomeName(list.get(i))).withStyle(ChatFormatting.DARK_GRAY));
            }

            if (list.size() > 12) {
               lines.add(Component.translatable("tei.ores.more", new Object[]{list.size() - 12}).withStyle(ChatFormatting.DARK_GRAY));
            }
         }

         if (!this.info.dimensions().isEmpty()) {
            lines.add(Component.translatable("tei.ores.dimensions", new Object[]{this.dimensions()}).withStyle(ChatFormatting.GRAY));
         }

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

      @Nullable
      private int[] range() {
         boolean shift = Screen.hasShiftDown();
         if (this.info.dimMinY() != Integer.MIN_VALUE) {
            return shift ? null : new int[]{this.info.dimMinY(), this.info.dimTopY()};
         } else {
            Minecraft mc = Minecraft.getInstance();
            return shift && mc.level != null ? new int[]{mc.level.getMinBuildHeight(), mc.level.getMaxBuildHeight() - 1} : null;
         }
      }

      private static String anchorShort(OreInfo.Anchor a, @Nullable int[] range) {
         if (!a.relative()) {
            return String.valueOf(a.value());
         } else if (range != null) {
            return String.valueOf(a.resolve(range[0], range[1]));
         } else {
            int off = a.kind() == 1 ? a.value() : -a.value();
            String base = a.kind() == 1 ? "bot" : "top";
            return off == 0 ? base : (off > 0 ? base + "+" + off : base + off);
         }
      }

      private static Component anchorLong(OreInfo.Anchor a, @Nullable int[] range) {
         MutableComponent c;
         if (!a.relative()) {
            c = Component.literal(String.valueOf(a.value()));
         } else if (range != null) {
            c = Component.literal(String.valueOf(a.resolve(range[0], range[1])));
         } else {
            int off = a.kind() == 1 ? a.value() : -a.value();
            String base = a.kind() == 1 ? "bottom" : "top";
            c = off == 0
               ? Component.translatable("tei.ores.anchor." + base)
               : (
                  off > 0
                     ? Component.translatable("tei.ores.anchor.above_" + base, new Object[]{off})
                     : Component.translatable("tei.ores.anchor.below_" + base, new Object[]{-off})
               );
         }

         return c.withStyle(ChatFormatting.WHITE);
      }

      @Nullable
      private Component bestHeight() {
         OreInfo.Height h = this.info.height();
         if (h.type() == 0) {
            return null;
         } else {
            int[] range = this.range();
            OreInfo.Anchor[] band;
            if (h.type() == 6) {
               band = new OreInfo.Anchor[]{h.min(), h.min()};
            } else {
               band = this.middle(range);
               if (band == null) {
                  band = new OreInfo.Anchor[]{h.min(), h.max()};
               }
            }

            if (!this.emerald()) {
               Integer lo = absolute(band[0], range);
               Integer hi = absolute(band[1], range);
               if (lo != null && hi != null) {
                  if (Math.min(lo, hi) > 70) {
                     return null;
                  }

                  band = new OreInfo.Anchor[]{new OreInfo.Anchor(0, Math.min(Math.min(lo, hi), 70)), new OreInfo.Anchor(0, Math.min(Math.max(lo, hi), 70))};
               }
            }

            String lo = anchorShort(band[0], range);
            String hi = anchorShort(band[1], range);
            return lo.equals(hi)
               ? Component.translatable("tei.ores.best", new Object[]{lo})
               : Component.translatable("tei.ores.best_range", new Object[]{lo, hi});
         }
      }

      @Nullable
      private static Integer absolute(OreInfo.Anchor a, @Nullable int[] range) {
         if (!a.relative()) {
            return a.value();
         } else {
            return range != null ? a.resolve(range[0], range[1]) : null;
         }
      }

      private boolean emerald() {
         if (this.info.feature().getPath().contains("emerald")) {
            return true;
         } else {
            for (OreInfo.Target t : this.info.targets()) {
               if (t.ore().getPath().contains("emerald")) {
                  return true;
               }
            }

            return false;
         }
      }

      @Nullable
      private OreInfo.Anchor[] middle(@Nullable int[] range) {
         OreInfo.Height h = this.info.height();
         OreInfo.Anchor min = h.min();
         OreInfo.Anchor max = h.max();
         int p = h.plateau();
         if (h.type() == 4 || h.type() == 5) {
            return new OreInfo.Anchor[]{min, min};
         } else if (h.type() != 2 && h.type() != 3) {
            return null;
         } else if (range != null) {
            int lo = min.resolve(range[0], range[1]);
            int hi = max.resolve(range[0], range[1]);
            return new OreInfo.Anchor[]{new OreInfo.Anchor(0, (lo + hi - p) / 2), new OreInfo.Anchor(0, (lo + hi + p) / 2)};
         } else if (min.kind() != max.kind()) {
            return null;
         } else {
            return min.kind() == 2
               ? new OreInfo.Anchor[]{
                  new OreInfo.Anchor(min.kind(), (min.value() + max.value() + p) / 2), new OreInfo.Anchor(min.kind(), (min.value() + max.value() - p) / 2)
               }
               : new OreInfo.Anchor[]{
                  new OreInfo.Anchor(min.kind(), (min.value() + max.value() - p) / 2), new OreInfo.Anchor(min.kind(), (min.value() + max.value() + p) / 2)
               };
         }
      }

      private void drawGraph(GuiGraphics g, Font font, int x, int y) {
         OreInfo.Height h = this.info.height();
         if (h.type() != 0) {
            int gx = x + 64;
            switch (h.type()) {
               case 2:
                  g.blit(OreGenPlugin.DISTRIBUTION, gx, y, 0.0F, 88.0F, 32, 16, 256, 256);
                  break;
               case 3:
                  g.blit(OreGenPlugin.DISTRIBUTION, gx, y, 0.0F, 104.0F, 32, 16, 256, 256);
                  break;
               case 4:
                  curve(g, gx, y, 2, -22016);
                  break;
               case 5:
                  curve(g, gx, y, 4, -22016);
                  break;
               case 6:
                  g.fill(gx + 15, y + 1, gx + 17, y + 15, -5635926);
                  break;
               default:
                  g.blit(OreGenPlugin.DISTRIBUTION, gx, y, 0.0F, 72.0F, 32, 16, 256, 256);
            }

            int[] range = this.range();
            String min = anchorShort(h.min(), range);
            String max = anchorShort(h.max(), range);
            int ty = y + 8 - 9 / 2;
            g.drawString(font, min, gx - font.width(min), ty, -16777216, false);
            g.drawString(font, max, gx + 32, ty, -16777216, false);
            if (h.type() == 2) {
               OreInfo.Anchor[] mid = this.middle(range);
               if (mid != null) {
                  String m = anchorShort(mid[0], range);
                  g.drawString(font, m, gx + 16 - font.width(m) / 2, ty + 4, -16777216, false);
               }
            }
         }
      }

      private static void curve(GuiGraphics g, int gx, int y, int power, int color) {
         int prev = -1;

         for (int cx = 0; cx < 32; cx++) {
            double t = (double)cx / 31.0;
            int py = y + 15 - (int)Math.round(13.0 * Math.pow(1.0 - t, (double)power));
            int top = prev < 0 ? py : Math.min(prev, py);
            int bottom = prev < 0 ? py : Math.max(prev, py);
            g.fill(gx + cx, top, gx + cx + 1, bottom + 1, color);
            prev = py;
         }
      }

      private List<Component> graphTooltip() {
         OreInfo.Height h = this.info.height();
         int[] range = this.range();
         List<Component> lines = new ArrayList<>();

         String type = switch (h.type()) {
            case 2 -> "triangle";
            case 3 -> "trapezoid";
            case 4 -> "biased";
            case 5 -> "very_biased";
            case 6 -> "constant";
            default -> "uniform";
         };

         ChatFormatting color = switch (h.type()) {
            case 2 -> ChatFormatting.GREEN;
            case 3 -> ChatFormatting.RED;
            case 4, 5 -> ChatFormatting.GOLD;
            case 6 -> ChatFormatting.LIGHT_PURPLE;
            default -> ChatFormatting.BLUE;
         };
         lines.add(Component.translatable("tei.ores.distribution." + type).withStyle(color));
         if (h.type() == 6) {
            lines.add(Component.translatable("tei.ores.distribution.at", new Object[]{anchorLong(h.min(), range)}).withStyle(ChatFormatting.GRAY));
         } else {
            lines.add(
               Component.translatable("tei.ores.distribution.range", new Object[]{anchorLong(h.min(), range), anchorLong(h.max(), range)})
                  .withStyle(ChatFormatting.GRAY)
            );
         }

         OreInfo.Anchor[] mid = this.middle(range);
         if (mid != null) {
            if (mid[0].equals(mid[1])) {
               lines.add(Component.translatable("tei.ores.distribution.middle", new Object[]{anchorLong(mid[0], range)}).withStyle(ChatFormatting.GRAY));
            } else {
               lines.add(
                  Component.translatable("tei.ores.distribution.middle_range", new Object[]{anchorLong(mid[0], range), anchorLong(mid[1], range)})
                     .withStyle(ChatFormatting.GRAY)
               );
            }
         }

         if (h.min().relative() || h.max().relative()) {
            boolean shift = Screen.hasShiftDown();
            if (this.info.dimMinY() != Integer.MIN_VALUE) {
               if (!shift) {
                  lines.add(Component.translatable("tei.ores.distribution.dimension", new Object[]{this.dimensions()}).withStyle(ChatFormatting.GRAY));
                  lines.add(Component.translatable("tei.ores.distribution.shift.relative").withStyle(ChatFormatting.DARK_GRAY));
               }
            } else if (shift) {
               Minecraft mc = Minecraft.getInstance();
               if (mc.level != null) {
                  lines.add(
                     Component.translatable(
                           "tei.ores.distribution.current_dimension", new Object[]{OreGenPlugin.dimensionName(mc.level.dimension().location())}
                        )
                        .withStyle(ChatFormatting.GRAY)
                  );
               }
            } else {
               lines.add(Component.translatable("tei.ores.distribution.shift.dimension").withStyle(ChatFormatting.DARK_GRAY));
            }
         }

         return lines;
      }
   }
}
