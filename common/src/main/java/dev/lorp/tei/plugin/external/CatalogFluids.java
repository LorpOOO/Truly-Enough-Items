package dev.lorp.tei.plugin.external;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import dev.lorp.tei.client.FluidAmounts;
import dev.lorp.tei.client.TagTooltip;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientServices;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.external.WidgetTooltipImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public final class CatalogFluids {
   private static final int TEX = 16;
   private static final int MIN_FLUID_HEIGHT = 1;

   @Nullable
   static TeiFluidStack asFluid(@Nullable Object o) {
      return o == null ? null : Services.PLATFORM.toTeiFluid(o).orElse(null);
   }

   static ITypedIngredient<?> typed(TeiFluidStack f) {
      return CatalogTransfer.typed((IIngredientType)Services.PLATFORM.jeiFluidType(), Services.PLATFORM.toJeiFluid(f));
   }

   private CatalogFluids() {
   }

   static TeiFluidStack displayed(CatalogLayout.Slot s) {
      TagKey<Fluid> tag = TagTooltip.findFluid(s.fluids);
      if (tag != null) {
         return TagTooltip.rotating(tag, TagTooltip.gridFluids(s.fluids), dev.lorp.tei.client.CycleClock.seconds());
      } else {
         List<TagTooltip.Entry> list = TagTooltip.fluidList(s.fluids);
         if (list != null) {
            TagTooltip.Entry cur = TagTooltip.current(list);
            if (!cur.fluids().isEmpty()) {
               return TagTooltip.rotating(cur.tag(), cur.fluids(), TagTooltip.turn(list));
            }
         }

         long tick = dev.lorp.tei.client.CycleClock.tick();
         return s.fluids.get((int)(tick / 20L % (long)s.fluids.size()));
      }
   }

   static void draw(GuiGraphics g, CatalogLayout.Slot s, int x, int y) {
      TeiFluidStack fluid = displayed(s);
      if (!fluid.isEmpty()) {
         TagKey<Fluid> tag = TagTooltip.findFluid(s.fluids);
         List<TagTooltip.Entry> list = tag == null ? TagTooltip.fluidList(s.fluids) : null;
         TagTooltip.Entry current = list != null ? TagTooltip.current(list) : null;
         TagKey<? extends Object> shownTag = tag != null ? tag : (current != null ? current.tag() : null);
         int sh = s.fluidRenderer ? s.look.fluidH() : 16;
         if (!s.fluidRenderer && shownTag != null && TeiTags.renderModel(g, shownTag, x, y)) {
            markers(g, x, y, sh, shownTag != null, list != null && s.role != mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT);
         } else {
            drawFluid(g, s, fluid, x, y);
            markers(g, x, y, sh, shownTag != null, list != null && s.role != mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT);
         }
      }
   }

   private static void markers(GuiGraphics g, int x, int y, int sh, boolean tag, boolean list) {
      if (tag || list) {
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 250.0F);
         if (tag) {
            TeiDraw.tex(g, TeiDraw.WIDGETS, x, y + sh - 4, 0, 252, 4, 4);
         }

         if (list) {
            TeiDraw.tex(g, TeiDraw.WIDGETS, x, y, 8, 252, 4, 4);
         }

         g.pose().popPose();
      }
   }

   private static void drawFluid(GuiGraphics g, CatalogLayout.Slot s, TeiFluidStack fluid, int x, int y) {
      int width = s.fluidRenderer ? s.look.fluidW() : 16;
      int height = s.fluidRenderer ? s.look.fluidH() : 16;
      long capacity = s.fluidRenderer ? s.look.capacity() : (long)fluid.getAmount();
      long scaled = capacity <= 0L ? (long)height : (long)fluid.getAmount() * height / capacity;
      if (fluid.getAmount() > 0 && scaled < 1L) {
         scaled = 1L;
      }

      if (scaled > (long)height) {
         scaled = (long)height;
      }

      TextureAtlasSprite sprite = ClientServices.CLIENT.fluidSprite(fluid);
      if (sprite != null) {
         int color = ClientServices.CLIENT.fluidTint(fluid);
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 150.0F);
         drawTiled(g, x, y, width, height, color, (int)scaled, sprite);
         g.pose().popPose();
      }
   }

   public static void drawArea(GuiGraphics g, TeiFluidStack fluid, int x, int y, int width, int height, long capacity) {
      long scaled = capacity <= 0L ? (long)height : (long)fluid.getAmount() * height / capacity;
      if (fluid.getAmount() > 0 && scaled < 1L) {
         scaled = 1L;
      }

      if (scaled > (long)height) {
         scaled = (long)height;
      }

      TextureAtlasSprite sprite = ClientServices.CLIENT.fluidSprite(fluid);
      if (sprite != null) {
         drawTiled(g, x, y, width, height, ClientServices.CLIENT.fluidTint(fluid), (int)scaled, sprite);
      }
   }

   private static void drawTiled(GuiGraphics g, int x, int y, int width, int height, int color, int scaled, TextureAtlasSprite sprite) {
      RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
      RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
      RenderSystem.enableBlend();
      Matrix4f m = g.pose().last().pose();
      int xTiles = width / 16;
      int xRem = width - xTiles * 16;
      int yTiles = scaled / 16;
      int yRem = scaled - yTiles * 16;
      int yStart = y + height;
      float a = (float)(color >> 24 & 0xFF) / 255.0F;
      float r = (float)(color >> 16 & 0xFF) / 255.0F;
      float gr = (float)(color >> 8 & 0xFF) / 255.0F;
      float b = (float)(color & 0xFF) / 255.0F;
      if (a == 0.0F) {
         a = 1.0F;
      }

      BufferBuilder buf = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
      boolean any = false;

      for (int xt = 0; xt <= xTiles; xt++) {
         for (int yt = 0; yt <= yTiles; yt++) {
            int w = xt == xTiles ? xRem : 16;
            int h = yt == yTiles ? yRem : 16;
            if (w > 0 && h > 0) {
               int px = x + xt * 16;
               int py = yStart - (yt + 1) * 16;
               int maskTop = 16 - h;
               int maskRight = 16 - w;
               float u0 = sprite.getU0();
               float u1 = sprite.getU1();
               float v0 = sprite.getV0();
               float v1 = sprite.getV1();
               float uMax = u1 - (float)maskRight / 16.0F * (u1 - u0);
               float vMin = v0 + (float)maskTop / 16.0F * (v1 - v0);
               buf.addVertex(m, (float)px, (float)(py + 16), 0.0F).setUv(u0, v1).setColor(r, gr, b, a);
               buf.addVertex(m, (float)(px + 16 - maskRight), (float)(py + 16), 0.0F).setUv(uMax, v1).setColor(r, gr, b, a);
               buf.addVertex(m, (float)(px + 16 - maskRight), (float)(py + maskTop), 0.0F).setUv(uMax, vMin).setColor(r, gr, b, a);
               buf.addVertex(m, (float)px, (float)(py + maskTop), 0.0F).setUv(u0, vMin).setColor(r, gr, b, a);
               any = true;
            }
         }
      }

      if (any) {
         BufferUploader.drawWithShader(buf.buildOrThrow());
      } else {
         buf.build();
      }

      RenderSystem.disableBlend();
   }

   static List<Component> tooltip(CatalogLayout.Slot s) {
      TagKey lines = TagTooltip.findFluid(s.fluids);
      if (lines instanceof TagKey) {
         return List.of(TagTooltip.name(lines, "fluid"));
      } else if (TagTooltip.fluidList(s.fluids) != null) {
         return List.of(TagTooltip.accepts());
      } else {
         TeiFluidStack f = displayed(s);
         List<Component> linesx = new ArrayList<>();
         linesx.add(f.getHoverName());
         linesx.add(FluidAmounts.text((long)f.getAmount()).copy().withStyle(ChatFormatting.GRAY));
         String ns = BuiltInRegistries.FLUID.getKey(f.getFluid()).getNamespace();
         linesx.add(Component.literal(Services.PLATFORM.modName(ns).orElse(ns)).withStyle(ChatFormatting.BLUE));
         return linesx;
      }
   }

   static Optional<TooltipComponent> image(CatalogLayout.Slot s) {
      long amount = (long)displayed(s).getAmount();
      TagKey<Fluid> tag = TagTooltip.findFluid(s.fluids);
      List<ClientTooltipComponent> parts;
      if (tag != null) {
         parts = new ArrayList<>(new TagTooltip.Entry(tag, List.of(), TagTooltip.gridFluids(s.fluids)).tooltip(amount));
         parts.removeFirst();
      } else {
         List<TagTooltip.Entry> list = TagTooltip.fluidList(s.fluids);
         if (list == null) {
            return Optional.empty();
         }

         parts = TagTooltip.listTooltip(list, amount);
      }

      return Optional.of(new WidgetTooltipImage(parts));
   }
}
