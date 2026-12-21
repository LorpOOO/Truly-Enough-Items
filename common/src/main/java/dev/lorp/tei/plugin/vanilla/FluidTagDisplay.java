package dev.lorp.tei.plugin.vanilla;

import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.TagTooltip;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

final class FluidTagDisplay implements TeiDisplay {
   private static final int AMOUNT = 1000;
   private final TeiCategory category;
   private final ResourceLocation id;
   private final TagKey<Fluid> tag;
   private final List<TeiFluidStack> all;
   private final List<TeiSlot> slots = new ArrayList<>();
   private final int rows;
   private final int height;
   private int scroll;
   private List<TeiSlot> drawn;
   private int drawnScroll = -1;

   FluidTagDisplay(TeiCategory category, ResourceLocation id, TagKey<Fluid> tag, List<Fluid> all) {
      this.category = category;
      this.id = id;
      this.tag = tag;
      this.all = all.stream().map(f -> new TeiFluidStack(f, 1000L)).toList();
      Component note = Component.literal("#" + tag.location());
      this.slots.add(TeiSlot.input(63, 0, all.stream().map(FluidTagDisplay::bucket).filter(s -> !s.isEmpty()).toList()).withNote(note));

      for (int i = 0; i < all.size(); i++) {
         ItemStack b = bucket(all.get(i));
         this.slots.add(TeiSlot.output(i % 8 * 18, i / 8 * 18 + 24, b.isEmpty() ? List.of() : List.of(b)).withNote(note));
      }

      this.rows = (all.size() - 1) / 8 + 1;
      this.height = 24 + Math.min(this.rows, VanillaPlugin.TAG_ROWS) * 18;
   }

   private int maxScroll() {
      return Math.max(0, this.rows - VanillaPlugin.TAG_ROWS);
   }

   private static ItemStack bucket(Fluid f) {
      return FluidIngredients.stack(f);
   }

   @Nullable
   @Override
   public ResourceLocation id() {
      return this.id;
   }

   @Override
   public TeiCategory category() {
      return this.category;
   }

   @Override
   public List<TeiSlot> slots() {
      return this.slots;
   }

   @Override
   public List<TeiSlot> renderSlots() {
      if (this.drawn == null || this.drawnScroll != this.scroll) {
         List<TeiSlot> out = new ArrayList<>();
         out.add(TeiSlot.input(63, 0, List.of()));
         int first = this.scroll * 8;

         for (int i = first; i < this.all.size() && i < first + VanillaPlugin.TAG_ROWS * 8; i++) {
            int k = i - first;
            out.add(TeiSlot.output(k % 8 * 18, k / 8 * 18 + 24, List.of()));
         }

         this.drawn = out;
         this.drawnScroll = this.scroll;
      }

      return this.drawn;
   }

   @Override
   public boolean mouseScrolled(double relX, double relY, double delta) {
      int max = this.maxScroll();
      if (relY >= 24.0 && max != 0) {
         int next = net.minecraft.util.Mth.clamp(this.scroll + (delta < 0.0 ? 1 : -1), 0, max);
         if (next != this.scroll) {
            this.scroll = next;
            return true;
         }
      }

      return false;
   }

   @Override
   public int width() {
      return 150;
   }

   @Override
   public int height() {
      return this.height;
   }

   @Override
   public boolean usableForRecipeTree() {
      return false;
   }

   @Override
   public void render(GuiGraphics g, Font font, int x, int y, int mouseX, int mouseY, long tick) {
      TeiTags.renderIcon(g, this.tag, x + 64, y + 1);
      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 200.0F);
      TeiDraw.tex(g, TeiDraw.WIDGETS, x + 64, y + 13, 0, 252, 4, 4);
      g.pose().popPose();

      int first = this.scroll * 8;

      for (int i = first; i < this.all.size() && i < first + VanillaPlugin.TAG_ROWS * 8; i++) {
         int k = i - first;
         TagTooltip.Client.drawFluid(g, this.all.get(i), x + k % 8 * 18 + 1, y + k / 8 * 18 + 25);
      }

      int max = this.maxScroll();
      if (max != 0) {
         int track = this.height - 1 - 24;
         int thumb = Math.max(8, track * VanillaPlugin.TAG_ROWS / this.rows);
         int ty = y + 24 + (track - thumb) * this.scroll / max;
         g.fill(x + 146, y + 24, x + 148, y + this.height - 1, 1426063360);
         g.fill(x + 146, ty, x + 148, ty + thumb, -1);
      }
   }

   private int at(int relX, int relY) {
      if (relX >= 63 && relX < 81 && relY >= 0 && relY < 18) {
         return -1;
      } else if (relY >= 24 && relX >= 0 && relX < 144) {
         int i = (relY - 24) / 18 * 8 + relX / 18 + this.scroll * 8;
         return relY < this.height && i < this.all.size() ? i : -2;
      } else {
         return -2;
      }
   }

   @Override
   public List<Component> tooltip(int relX, int relY) {
      int i = this.at(relX, relY);
      Minecraft mc = Minecraft.getInstance();
      List<Component> lines = new ArrayList<>();
      if (i == -1) {
         lines.add(TeiTags.name(this.tag));
         if (mc.options.advancedItemTooltips) {
            lines.add(Component.literal("#" + this.tag.location()).withStyle(ChatFormatting.DARK_GRAY));
         }

         Component mod = TagTooltip.modLine(this.tag.location().getNamespace());
         if (mod != null) {
            lines.add(mod);
         }
      } else if (i >= 0) {
         TeiFluidStack f = this.all.get(i);
         lines.add(f.getHoverName());
         ResourceLocation fid = BuiltInRegistries.FLUID.getKey(f.getFluid());
         if (mc.options.advancedItemTooltips) {
            lines.add(Component.literal(fid.toString()).withStyle(ChatFormatting.DARK_GRAY));
         }

         lines.add(Component.literal(Services.PLATFORM.modName(fid.getNamespace()).orElse(fid.getNamespace())).withStyle(ChatFormatting.BLUE));
      }

      return lines;
   }

   @Override
   public Optional<TooltipComponent> tooltipImage(int relX, int relY) {
      return this.at(relX, relY) == -1 ? Optional.of(TagTooltip.ofFluids(this.all)) : Optional.empty();
   }

   @Nullable
   @Override
   public List<TeiFluidStack> fluidsAt(int relX, int relY) {
      int i = this.at(relX, relY);
      if (i == -1) {
         return this.all;
      } else {
         return i >= 0 ? List.of(this.all.get(i)) : null;
      }
   }

   @Override
   public boolean mouseClicked(double relX, double relY, int button) {
      int i = this.at((int)Math.floor(relX), (int)Math.floor(relY));
      if (i >= 0 && (button == 0 || button == 1)) {
         ItemStack b = bucket(this.all.get(i).getFluid());
         return !b.isEmpty() && RecipeScreen.open(b, button == 1);
      } else {
         return false;
      }
   }
}
