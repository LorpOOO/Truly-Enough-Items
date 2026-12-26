package dev.lorp.tei.plugin.vanilla;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ScrollingDisplay;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.Biomes;
import dev.lorp.tei.client.CycleClock;
import dev.lorp.tei.client.TagTooltip;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.TeiDraw;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;

public final class BiomeTagDisplay extends ScrollingDisplay {
   private static final int COLUMNS = 8;
   private static final int TOP = 24;
   private static final int WIDTH = 150;
   private static final int NAME_X = 22;
   private static final List<TeiSlot> GRID = grid();
   @Nullable
   private final TagKey<Biome> tag;
   private final List<ResourceLocation> biomes;

   private BiomeTagDisplay(@Nullable TagKey<Biome> tag, List<ResourceLocation> biomes) {
      super(layout(tag, biomes), TOP, rows(biomes) * STEP, (g, font, x, y, from, to) -> {
         for (int i = 0; i < biomes.size(); i++) {
            int rowY = TOP + i / COLUMNS * STEP;
            if (rowY + STEP > from && rowY < to) {
               Biomes.renderIcon(g, biomes.get(i), x + i % COLUMNS * STEP + 1, y + rowY + 1);
            }
         }
      });
      this.tag = tag;
      this.biomes = biomes;
   }

   static BiomeTagDisplay of(Biomes.Tag tag) {
      return new BiomeTagDisplay(tag.key(), tag.biomes());
   }

   public static BiomeTagDisplay untagged(List<ResourceLocation> biomes) {
      return new BiomeTagDisplay(null, List.copyOf(biomes));
   }

   private static int rows(List<ResourceLocation> biomes) {
      return (biomes.size() - 1) / COLUMNS + 1;
   }

   private static SimpleDisplay.Builder layout(@Nullable TagKey<Biome> tag, List<ResourceLocation> biomes) {
      ResourceLocation id = tag == null ? null : TrulyEnoughItems.id("tag_biome/" + tag.location().getNamespace() + "/" + tag.location().getPath());
      return SimpleDisplay.builder(VanillaPlugin.TAGS, id).size(WIDTH, height(TOP, rows(biomes) * STEP, VanillaPlugin.TAG_ROWS * STEP));
   }

   private static List<TeiSlot> grid() {
      List<TeiSlot> out = new ArrayList<>();
      out.add(TeiSlot.input(0, 0, List.of()));
      for (int i = 0; i < VanillaPlugin.TAG_ROWS * COLUMNS; i++) {
         out.add(TeiSlot.output(i % COLUMNS * STEP, i / COLUMNS * STEP + TOP, List.of()));
      }

      return List.copyOf(out);
   }

   @Override
   public List<TeiSlot> renderSlots() {
      int shown = this.biomes.size() - this.scroll() / STEP * COLUMNS;
      return GRID.subList(0, 1 + Math.min(shown, VanillaPlugin.TAG_ROWS * COLUMNS));
   }

   public List<ResourceLocation> biomes() {
      return this.biomes;
   }

   private Component title() {
      return this.tag != null ? TeiTags.name(this.tag) : Component.translatable("tei.ores.biome_count", this.biomes.size());
   }

   @Override
   public void render(GuiGraphics g, Font font, int x, int y, int mouseX, int mouseY, long tick) {
      super.render(g, font, x, y, mouseX, mouseY, tick);
      if (this.tag == null || !TeiTags.renderModel(g, this.tag, x + 1, y + 1)) {
         Biomes.renderIcon(g, this.biomes.get((int)(CycleClock.seconds() % this.biomes.size())), x + 1, y + 1);
      }

      if (this.tag != null) {
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 200.0F);
         TeiDraw.tex(g, TeiDraw.WIDGETS, x + 1, y + 13, 0, 252, 4, 4);
         g.pose().popPose();
      }

      TeiDraw.fit(g, font, this.title(), x + NAME_X, y + 5, WIDTH - NAME_X);
   }

   @Nullable
   ResourceLocation biomeAt(int relX, int relY) {
      if (relX < 0 || relX >= COLUMNS * STEP || relY < TOP || relY >= this.height()) {
         return null;
      }

      int i = (relY - TOP + this.scroll()) / STEP * COLUMNS + relX / STEP;
      return i < this.biomes.size() ? this.biomes.get(i) : null;
   }

   @Override
   public List<Component> tooltip(int relX, int relY) {
      if (relY >= 0 && relY < STEP && relX >= 0 && relX < WIDTH) {
         List<Component> lines = new ArrayList<>();
         lines.add(this.title());
         if (this.tag != null) {
            if (Minecraft.getInstance().options.advancedItemTooltips) {
               lines.add(Component.literal("#" + this.tag.location()).withStyle(ChatFormatting.DARK_GRAY));
            }

            lines.add(Component.translatable("tei.ores.biome_count", this.biomes.size()).withStyle(ChatFormatting.GRAY));
            Component mod = TagTooltip.modLine(this.tag.location().getNamespace());
            if (mod != null) {
               lines.add(mod);
            }
         }

         return lines;
      }

      ResourceLocation biome = this.biomeAt(relX, relY);
      if (biome == null) {
         return List.of();
      }

      List<Component> lines = Biomes.tooltip(biome);
      lines.add(Component.translatable("tei.biome.click_tags").withStyle(ChatFormatting.DARK_GRAY));
      return lines;
   }

   @Override
   public boolean mouseClicked(double relX, double relY, int button) {
      ResourceLocation biome = button == 0 || button == 1 ? this.biomeAt((int)Math.floor(relX), (int)Math.floor(relY)) : null;
      return biome != null && RecipeScreen.openBiome(biome);
   }
}
