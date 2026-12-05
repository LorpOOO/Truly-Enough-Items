package dev.lorp.tei.plugin.multiblock;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.math.Axis;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.TeiDraw;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class MultiblockDisplay implements TeiDisplay {
   private static final String MI_ACCEPTS_HATCHES = "text.modern_industrialization.AcceptsHatches";
   private static final int MI_GRAY = 11119017;
   private static final int MI_HIGHLIGHT = 16768637;
   private static final int HATCH_U = 96;
   private static final int HATCH_BTN = 12;
   private static final int W = 196;
   private static final int H = 176;
   private static final int TOP = 22;
   private static final int SCENE_W = 158;
   private static final int PARTS_X = 160;
   private final List<MultiblockDisplay.Structure> variants;
   private final List<Component> variantLabels;
   private final TeiCategory category;
   private final List<TeiSlot> allSlots = new ArrayList<>();
   private final List<TeiSlot> slots = new ArrayList<>();
   private final List<Integer> partCounts = new ArrayList<>();
   private MultiblockDisplay.Structure s;
   private int variant;
   private int minY;
   private int maxY;
   private float cx;
   private float cy;
   private float cz;
   private float size;
   private float yaw = 135.0F;
   private float pitch = 30.0F;
   private float zoom = 1.0F;
   private int layer = Integer.MAX_VALUE;
   @Nullable
   private BlockPos hovered;
   /** Shared by every multiblock page and on by default, like AMIMI's hatch toggle. */
   private static boolean showHatches = true;
   private final int top;
   private static final int VAR_X = 20;
   private static final int VAR_Y = 20;

   public MultiblockDisplay(List<MultiblockDisplay.Structure> variants, TeiCategory category) {
      this.variants = List.copyOf(variants);
      this.top = this.variants.size() > 1 ? 34 : 22;
      this.category = category;
      this.variantLabels = labels(this.variants);
      Set<Item> all = new LinkedHashSet<>();
      all.add(variants.getFirst().controller().getItem());

      for (MultiblockDisplay.Structure v : variants) {
         for (BlockState st : v.blocks().values()) {
            all.add(st.getBlock().asItem());
         }
      }

      this.allSlots.add(TeiSlot.output(0, 0, List.of(variants.getFirst().controller())));
      // Also a hidden catalyst, so the controller's uses (U / right click) open its structure as well as its recipes.
      this.allSlots.add(TeiSlot.catalyst(-1000, -1000, List.of(variants.getFirst().controller())));

      for (Item it : all) {
         if (it != Items.AIR && it != variants.getFirst().controller().getItem()) {
            this.allSlots.add(TeiSlot.input(-1000, -1000, List.of(new ItemStack(it))));
         }
      }

      this.select(0);
   }

   private static List<Component> labels(List<MultiblockDisplay.Structure> vs) {
      List<Component> out = new ArrayList<>();
      if (vs.size() < 2) {
         return List.of(Component.empty());
      } else {
         List<int[]> dims = new ArrayList<>();

         for (MultiblockDisplay.Structure v : vs) {
            dims.add(dims(v));
         }

         boolean sameXZ = dims.stream().allMatch(dx -> dx[0] == dims.getFirst()[0] && dx[2] == dims.getFirst()[2]);
         boolean sameAll = sameXZ && dims.stream().allMatch(dx -> dx[1] == dims.getFirst()[1]);

         for (int i = 0; i < vs.size(); i++) {
            int[] d = dims.get(i);
            if (!sameAll && sameXZ) {
               out.add(Component.translatable("tei.multiblock.height", new Object[]{d[1]}));
            } else if (!sameAll) {
               out.add(Component.translatable("tei.multiblock.size", new Object[]{d[0], d[1], d[2]}));
            } else {
               Set<Block> own = new LinkedHashSet<>();

               for (BlockState st : vs.get(i).blocks().values()) {
                  own.add(st.getBlock());
               }

               for (int j = 0; j < vs.size(); j++) {
                  if (j != i) {
                     for (BlockState st : vs.get(j).blocks().values()) {
                        own.remove(st.getBlock());
                     }
                  }
               }

               if (own.size() == 1) {
                  out.add(own.iterator().next().getName());
               } else {
                  String alt = vs.get(i).alternative();
                  out.add(alt != null && !alt.isEmpty() ? Component.literal(alt) : Component.literal("#" + (i + 1)));
               }
            }
         }

         return out;
      }
   }

   private static int[] dims(MultiblockDisplay.Structure v) {
      int x0 = Integer.MAX_VALUE;
      int y0 = Integer.MAX_VALUE;
      int z0 = Integer.MAX_VALUE;
      int x1 = Integer.MIN_VALUE;
      int y1 = Integer.MIN_VALUE;
      int z1 = Integer.MIN_VALUE;

      for (BlockPos p : v.blocks().keySet()) {
         x0 = Math.min(x0, p.getX());
         y0 = Math.min(y0, p.getY());
         z0 = Math.min(z0, p.getZ());
         x1 = Math.max(x1, p.getX());
         y1 = Math.max(y1, p.getY());
         z1 = Math.max(z1, p.getZ());
      }

      return v.blocks().isEmpty() ? new int[]{0, 0, 0, 0, 0, 0, 0, 0, 0} : new int[]{x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1, x0, y0, z0, x1, y1, z1};
   }

   private void select(int index) {
      this.variant = Math.floorMod(index, this.variants.size());
      this.s = this.variants.get(this.variant);
      int[] d = dims(this.s);
      this.minY = d[4];
      this.maxY = d[7];
      this.cx = (float)(d[3] + d[6] + 1) / 2.0F;
      this.cy = (float)(d[4] + d[7] + 1) / 2.0F;
      this.cz = (float)(d[5] + d[8] + 1) / 2.0F;
      this.size = (float)Math.sqrt((double)d[0] * (double)d[0] + (double)d[1] * (double)d[1] + (double)d[2] * (double)d[2]);
      this.layer = Integer.MAX_VALUE;
      this.slots.clear();
      this.partCounts.clear();
      this.slots.add(TeiSlot.output(0, 0, List.of(this.s.controller())));
      Map<Item, Integer> counts = new LinkedHashMap<>();

      for (BlockState st : this.s.blocks().values()) {
         ItemStack item = new ItemStack(st.getBlock());
         if (!item.isEmpty()) {
            counts.merge(item.getItem(), 1, Integer::sum);
         }
      }

      int i = 0;
      List<Entry<Item, Integer>> parts = new ArrayList<>(counts.entrySet());

      for (Entry<Item, Integer> e : parts) {
         if (i >= 16) {
            break;
         }

         boolean last = i == 15 && parts.size() > 16;
         List<ItemStack> stacks = last
            ? parts.subList(15, parts.size()).stream().map(p -> new ItemStack((ItemLike)p.getKey())).toList()
            : List.of(new ItemStack((ItemLike)e.getKey()));
         this.slots.add(new TeiSlot(160 + i % 2 * 18, 22 + i / 2 * 18, stacks, TeiSlot.Role.INPUT, false, 0, null, true));
         this.partCounts.add(last ? 0 : e.getValue());
         i++;
      }
   }

   @Override
   public ResourceLocation id() {
      return this.s.id();
   }

   @Override
   public TeiCategory category() {
      return this.category;
   }

   @Override
   public List<TeiSlot> slots() {
      return this.allSlots;
   }

   @Override
   public List<TeiSlot> renderSlots() {
      return this.slots;
   }

   @Override
   public int width() {
      return 196;
   }

   @Override
   public int height() {
      return 176;
   }

   @Override
   public boolean usableForRecipeTree() {
      return false;
   }

   @Override
   public void renderOverlay(GuiGraphics g, Font font, int x, int y) {
      for (int i = 0; i < this.partCounts.size(); i++) {
         int c = this.partCounts.get(i);
         if (c > 1) {
            String t = String.valueOf(c);
            int sx = x + 160 + i % 2 * 18;
            int sy = y + 22 + i / 2 * 18;
            g.pose().pushPose();
            g.pose().translate((float)(sx + 17), (float)(sy + 13), 300.0F);
            g.pose().scale(0.5F, 0.5F, 1.0F);
            g.drawString(font, t, -font.width(t), 0, -1, true);
            g.pose().popPose();
         }
      }
   }

   private boolean inScene(double rx, double ry) {
      return rx >= 0.0 && rx < 158.0 && ry >= (double)this.top && ry < 176.0;
   }

   private int onVarArrow(double rx, double ry) {
      if (this.variants.size() >= 2 && !(ry < 20.0) && !(ry >= 32.0)) {
         int aw = 138;
         if (rx >= 20.0 && rx < 32.0) {
            return -1;
         } else {
            return rx >= (double)(20 + aw - 12) && rx < (double)(20 + aw) ? 1 : 0;
         }
      } else {
         return 0;
      }
   }

   private boolean onLayerButton(double rx, double ry) {
      return rx >= 160.0 && rx < 196.0 && ry >= 2.0 && ry < 16.0;
   }

   private boolean hasHatchButton() {
      return !this.s.hatches().isEmpty();
   }

   private boolean onHatchButton(double rx, double ry) {
      return this.hasHatchButton() && rx >= 3.0 && rx < 15.0 && ry >= (double)(this.top + 3) && ry < (double)(this.top + 3 + 12);
   }

   @Override
   public void render(GuiGraphics g, Font font, int x, int y, int mx, int my, long tick) {
      TeiDraw.fit(g, font, this.s.title(), x + 22, y + 5, 134);
      if (this.variants.size() > 1) {
         int ax = x + 20;
         int aw = 138;
         TeiDraw.button(g, ax, y + 20, 12, 12, 0, 0, this.onVarArrow((double)(mx - x), (double)(my - y)) < 0, true);
         TeiDraw.button(g, ax + aw - 12, y + 20, 12, 12, 12, 0, this.onVarArrow((double)(mx - x), (double)(my - y)) > 0, true);
         TeiDraw.fitCentered(g, font, this.variantLabels.get(this.variant), ax + aw / 2, y + 20 + 2, aw - 28);
      }

      TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, x + 160, y + 2, 36, 14, 0, 16, 3, 6);
      Component layerText = Component.literal(this.layer == Integer.MAX_VALUE ? "A" : String.valueOf(this.layer - this.minY + 1));
      boolean overLayer = this.onLayerButton((double)(mx - x), (double)(my - y));
      TeiDraw.centered(g, font, layerText, x + 160 + 18, y + 5, overLayer ? -14483457 : -1);
      int sy = y + this.top;
      g.fill(x, sy, x + 158, sy + 176 - this.top, -13158601);
      g.fill(x + 1, sy + 1, x + 158, sy + 176 - this.top, -1);
      g.fill(x + 1, sy + 1, x + 158 - 1, sy + 176 - this.top - 1, -7631989);
      boolean overHatch = this.onHatchButton((double)(mx - x), (double)(my - y));
      this.renderScene(g, x + 1, sy + 1, 156, 176 - this.top - 2, mx, my, overHatch);
      if (this.hasHatchButton()) {
         int bx = x + 3;
         int by = y + this.top + 3;
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 300.0F);
         int v = (showHatches ? 36 : 0) + (overHatch ? 12 : 0);
         TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 96, v, 256, 256);
         g.pose().popPose();
      }
   }

   private static void box(BufferBuilder b, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
      int a = argb >>> 24;
      int r = argb >> 16 & 0xFF;
      int gg = argb >> 8 & 0xFF;
      int bl = argb & 0xFF;
      float[][] f = new float[][]{
         {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1},
         {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
         {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0},
         {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
         {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0},
         {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}
      };

      for (float[] q : f) {
         for (int i = 0; i < 12; i += 3) {
            b.addVertex(m, q[i], q[i + 1], q[i + 2]).setColor(r, gg, bl, a);
         }
      }
   }

   /** A cube's 12 edges as thin bars (AMIMI-style hatch frame). */
   private static void frame(BufferBuilder b, Matrix4f m, BlockPos p, float t, float e, int argb) {
      float x0 = (float)p.getX() - e;
      float y0 = (float)p.getY() - e;
      float z0 = (float)p.getZ() - e;
      float x1 = (float)(p.getX() + 1) + e;
      float y1 = (float)(p.getY() + 1) + e;
      float z1 = (float)(p.getZ() + 1) + e;

      for (int i = 0; i < 2; i++) {
         float ya = i == 0 ? y0 : y1 - t;

         for (int j = 0; j < 2; j++) {
            float za = j == 0 ? z0 : z1 - t;
            float xa = j == 0 ? x0 : x1 - t;
            box(b, m, x0, ya, za, x1, ya + t, za + t, argb);
            box(b, m, xa, ya, z0, xa + t, ya + t, z1, argb);
            float xb = i == 0 ? x0 : x1 - t;
            box(b, m, xb, y0, za, xb + t, y1, za + t, argb);
         }
      }
   }

   private void renderHatchBoxes(GuiGraphics g) {
      Matrix4f pm = g.pose().last().pose();
      List<BlockPos> shown = new ArrayList<>();

      for (BlockPos p : this.s.hatches().keySet()) {
         if (this.layer == Integer.MAX_VALUE || p.getY() <= this.layer) {
            shown.add(p);
         }
      }

      if (!shown.isEmpty()) {
         RenderSystem.enableBlend();
         RenderSystem.defaultBlendFunc();
         RenderSystem.disableCull();
         RenderSystem.setShader(GameRenderer::getPositionColorShader);
         BufferBuilder bb = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

         // Coloured frame per hatch kind, 1/16 block thick, 90% opaque; depth-tested so hidden edges stay hidden
         for (BlockPos px : shown) {
            int rgb = this.s.hatchColors().getOrDefault(px, MultiblockPlugin.MIXED_HATCH_COLOR);
            frame(bb, pm, px, 0.0625F, 0.003F, 0xE6000000 | rgb & 0xFFFFFF);
         }

         MeshData mesh = bb.build();
         if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
         }

         RenderSystem.enableCull();
         RenderSystem.disableBlend();
      }
   }

   private void renderScene(GuiGraphics g, int x, int y, int w, int h, int mx, int my, boolean overButton) {
      g.enableScissor(x, y, x + w, y + h);
      Minecraft mc = Minecraft.getInstance();
      BlockRenderDispatcher dispatcher = mc.getBlockRenderer();
      float scale = this.zoom * (float)Math.min(w, h) * 0.9F / Math.max(1.0F, this.size);
      Matrix4f outerInverse = new Matrix4f(g.pose().last().pose()).invert();
      g.pose().pushPose();
      float halfDepth = scale * Math.max(1.0F, this.size) / 2.0F;
      g.pose().translate((float)x + (float)w / 2.0F, (float)y + (float)h / 2.0F, 200.0F - halfDepth);
      g.pose().scale(scale, -scale, scale);
      g.pose().mulPose(Axis.XP.rotationDegrees(this.pitch));
      g.pose().mulPose(Axis.YP.rotationDegrees(this.yaw));
      g.pose().translate(-this.cx, -this.cy, -this.cz);
      Matrix4f m = outerInverse.mul(g.pose().last().pose(), new Matrix4f());
      g.flush();
      RenderSystem.clear(256, Minecraft.ON_OSX);
      RenderSystem.enableDepthTest();
      Lighting.setupFor3DItems();
      this.hovered = null;
      float best = -Float.MAX_VALUE;
      boolean mouseIn = !overButton && mx >= x && mx < x + w && my >= y && my < y + h;

      for (Entry<BlockPos, BlockState> e : this.s.blocks().entrySet()) {
         BlockPos p = e.getKey();
         if (this.layer == Integer.MAX_VALUE || p.getY() <= this.layer) {
            BlockState st = e.getValue();
            g.pose().pushPose();
            g.pose().translate((float)p.getX(), (float)p.getY(), (float)p.getZ());

            try {
               dispatcher.renderSingleBlock(st, g.pose(), g.bufferSource(), 15728880, OverlayTexture.NO_OVERLAY);
            } catch (Throwable var22) {
            }

            g.pose().popPose();
            if (mouseIn) {
               Vector4f c = new Vector4f((float)p.getX() + 0.5F, (float)p.getY() + 0.5F, (float)p.getZ() + 0.5F, 1.0F).mul(m);
               if (Math.abs(c.x - (float)mx) < scale * 0.5F && Math.abs(c.y - (float)my) < scale * 0.5F && c.z > best) {
                  best = c.z;
                  this.hovered = p;
               }
            }
         }
      }

      g.flush();
      if (showHatches) {
         this.renderHatchBoxes(g);
      }

      if (this.hovered != null) {
         // Hovered block: translucent white over the whole block, as in AMIMI
         RenderSystem.enableBlend();
         RenderSystem.defaultBlendFunc();
         RenderSystem.disableCull();
         RenderSystem.depthMask(false);
         RenderSystem.setShader(GameRenderer::getPositionColorShader);
         BufferBuilder hb = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
         BlockPos hp = this.hovered;
         box(hb, g.pose().last().pose(), (float)hp.getX() - 0.005F, (float)hp.getY() - 0.005F, (float)hp.getZ() - 0.005F,
            (float)(hp.getX() + 1) + 0.005F, (float)(hp.getY() + 1) + 0.005F, (float)(hp.getZ() + 1) + 0.005F, 0x33FFFFFF);
         MeshData hm = hb.build();
         if (hm != null) {
            BufferUploader.drawWithShader(hm);
         }

         RenderSystem.depthMask(true);
         RenderSystem.enableCull();
         RenderSystem.disableBlend();
      }

      g.pose().popPose();
      g.disableScissor();
   }

   @Override
   public List<Component> tooltip(int relX, int relY) {
      if (this.variants.size() > 1 && relY >= 20 && relY < 32 && relX >= 20 && relX < 158) {
         return List.of(
            this.s.title(),
            Component.translatable("tei.multiblock.variant", new Object[]{this.variant + 1, this.variants.size()}).withStyle(ChatFormatting.GRAY)
         );
      } else if (this.onLayerButton((double)relX, (double)relY)) {
         return List.of(Component.translatable("tei.multiblock.layer"), Component.translatable("tei.multiblock.layer_hint").withStyle(ChatFormatting.GRAY));
      } else if (this.onHatchButton((double)relX, (double)relY)) {
         return List.of(
            Component.translatable("tei.multiblock.show_hatches"),
            Component.translatable(showHatches ? "tei.multiblock.show_hatches.on" : "tei.multiblock.show_hatches.off")
               .withStyle(showHatches ? ChatFormatting.GREEN : ChatFormatting.GRAY)
         );
      } else if (this.hovered != null && this.inScene((double)relX, (double)relY)) {
         List<Component> lines = new ArrayList<>();
         BlockState st = this.s.blocks().get(this.hovered);
         if (st != null) {
            lines.add(st.getBlock().getName());
         }

         for (Component c : this.s.notes().getOrDefault(this.hovered, List.of())) {
            if (lines.stream().noneMatch(l -> l.getString().equals(c.getString()))) {
               lines.add(c);
            }
         }

         List<Component> hatchTypes = this.s.hatches().get(this.hovered);
         if (hatchTypes != null && !hatchTypes.isEmpty()) {
            if (showHatches) {
               lines.add(Component.translatable("text.modern_industrialization.AcceptsHatches").withColor(11119017));

               for (Component t : hatchTypes) {
                  lines.add(Component.literal("- ").withColor(11119017).append(t));
               }
            } else {
               lines.add(Component.translatable("tei.multiblock.hatch").withStyle(ChatFormatting.GOLD));
            }
         }

         lines.add(Component.translatable("tei.multiblock.view_hint").withStyle(ChatFormatting.DARK_GRAY));
         return lines;
      } else {
         return List.of();
      }
   }

   @Override
   public boolean mouseClicked(double rx, double ry, int button) {
      if (this.onHatchButton(rx, ry) && button == 0) {
         showHatches = !showHatches;
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
         return true;
      } else {
         int arrow = this.onVarArrow(rx, ry);
         if (arrow != 0) {
            this.select(this.variant + arrow);
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
         } else if (this.onLayerButton(rx, ry)) {
            if (button == 2) {
               this.layer = Integer.MAX_VALUE;
            } else if (button == 0) {
               this.layer = this.layer == Integer.MAX_VALUE ? this.minY : this.layer + 1;
               if (this.layer > this.maxY) {
                  this.layer = Integer.MAX_VALUE;
               }
            } else if (button == 1) {
               this.layer = this.layer == Integer.MAX_VALUE ? this.maxY : this.layer - 1;
               if (this.layer < this.minY) {
                  this.layer = Integer.MAX_VALUE;
               }
            }

            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
         } else {
            return this.inScene(rx, ry);
         }
      }
   }

   @Override
   public void mouseDragged(double rx, double ry, int button, double dx, double dy) {
      this.yaw += (float)dx * 2.5F;
      this.pitch = Mth.clamp(this.pitch + (float)dy * 2.5F, -90.0F, 90.0F);
   }

   @Override
   public boolean mouseScrolled(double rx, double ry, double delta) {
      if (!this.inScene(rx, ry)) {
         return false;
      } else {
         this.zoom = Mth.clamp(this.zoom * (float)Math.pow(1.15, delta), 0.3F, 6.0F);
         return true;
      }
   }

   public static record Structure(
      ResourceLocation id,
      Component title,
      ItemStack controller,
      Map<BlockPos, BlockState> blocks,
      Map<BlockPos, List<Component>> notes,
      Map<BlockPos, List<Component>> hatches,
      Map<BlockPos, Integer> hatchColors,
      @Nullable String alternative
   ) {
   }
}
