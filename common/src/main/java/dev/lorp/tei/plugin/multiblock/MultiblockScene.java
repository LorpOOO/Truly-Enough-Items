package dev.lorp.tei.plugin.multiblock;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.math.Axis;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.CycleClock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class MultiblockScene {
   static final int ALL_LAYERS = Integer.MAX_VALUE;
   static final int MIXED_COLOR = 0x6FE16F;
   static final float MIN_ZOOM = 0.3F;
   static final float MAX_ZOOM = 8.0F;
   private static final int MAX_LIVE = 8;
   private static final long KEEP_MILLIS = 5000L;
   private static final double RAY_LENGTH = 4096.0;
   private static final Map<MultiblockScene, Boolean> LIVE = new LinkedHashMap<>(8, 0.75F, true);
   private static final Set<BlockEntity> BROKEN = Collections.newSetFromMap(new WeakHashMap<>());
   private static long lastDrawn;
   private final MultiblockShape shape;
   private final int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
   private final int[] max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
   private List<BlockPos> fixed = List.of();
   private List<BlockPos> changing = List.of();
   private List<BlockPos> entities = List.of();
   private float yaw;
   private float pitch;
   private float zoom;
   private float panX;
   private float panY;
   private int layer = ALL_LAYERS;
   @Nullable
   private SceneLevel level;
   @Nullable
   private ClientLevel levelFor;
   @Nullable
   private SceneMesh fixedMesh;
   @Nullable
   private SceneMesh changingMesh;
   private int meshLayer;
   private long meshSecond;
   private long second;

   MultiblockScene(MultiblockShape shape) {
      this.shape = shape;
      shape.bounds(this.min, this.max);
      this.resetView();
   }

   public static void releaseUnused() {
      if (!LIVE.isEmpty() && Util.getMillis() - lastDrawn > KEEP_MILLIS) {
         releaseAll();
      }
   }

   public static void releaseAll() {
      if (!RenderSystem.isOnRenderThread()) {
         RenderSystem.recordRenderCall(MultiblockScene::releaseAll);
         return;
      }

      List.copyOf(LIVE.keySet()).forEach(MultiblockScene::release);
      LIVE.clear();
   }

   private void release() {
      if (this.fixedMesh != null) {
         this.fixedMesh.close();
         this.fixedMesh = null;
      }

      if (this.changingMesh != null) {
         this.changingMesh.close();
         this.changingMesh = null;
      }

      this.level = null;
      this.levelFor = null;
      this.fixed = List.of();
      this.changing = List.of();
      this.entities = List.of();
   }

   private void sortBlocks() {
      this.fixed = new ArrayList<>();
      this.changing = new ArrayList<>();
      this.entities = new ArrayList<>();
      for (Entry<BlockPos, MultiblockShape.Cell> e : this.shape.cells().entrySet()) {
         List<BlockState> states = e.getValue().states();
         (states.size() > 1 ? this.changing : this.fixed).add(e.getKey());
         if (states.stream().anyMatch(st -> st.getBlock() instanceof EntityBlock)) {
            this.entities.add(e.getKey());
         }
      }
   }

   void resetView() {
      this.yaw = this.shape.view().yaw();
      this.pitch = this.shape.view().pitch();
      this.zoom = this.shape.view().zoom();
      this.panX = 0.0F;
      this.panY = 0.0F;
   }

   void rotate(double dx, double dy) {
      this.yaw += (float)dx * 2.5F;
      this.pitch = Mth.clamp(this.pitch + (float)dy * 2.5F, -90.0F, 90.0F);
   }

   void pan(double dx, double dy) {
      this.panX += (float)dx;
      this.panY += (float)dy;
   }

   void zoom(double steps) {
      this.zoom = Mth.clamp(this.zoom * (float)Math.pow(1.15, steps), MIN_ZOOM, MAX_ZOOM);
   }

   int layer() {
      return this.layer == ALL_LAYERS ? ALL_LAYERS : this.layer - this.min[1] + 1;
   }

   int layers() {
      return this.max[1] - this.min[1] + 1;
   }

   void showAllLayers() {
      this.layer = ALL_LAYERS;
   }

   void changeLayer(int step) {
      if (this.layer == ALL_LAYERS) {
         this.layer = step > 0 ? this.min[1] : this.max[1];
      } else {
         this.layer += step;
         if (this.layer < this.min[1] || this.layer > this.max[1]) {
            this.layer = ALL_LAYERS;
         }
      }
   }

   private boolean visible(BlockPos p) {
      return this.layer == ALL_LAYERS || p.getY() <= this.layer;
   }

   @Nullable
   BlockState stateAt(BlockPos p) {
      MultiblockShape.Cell c = this.shape.cells().get(p);
      return c == null || !this.visible(p) ? null : c.shown(this.second);
   }

   private void prepare(ClientLevel world, Vector3f view) {
      if (this.levelFor != world) {
         this.release();
         this.sortBlocks();
         this.levelFor = world;
         this.level = new SceneLevel(world, this::stateAt);
      }

      LIVE.put(this, Boolean.TRUE);
      while (LIVE.size() > MAX_LIVE) {
         MultiblockScene oldest = LIVE.keySet().iterator().next();
         LIVE.remove(oldest);
         oldest.release();
      }

      boolean layerChanged = this.meshLayer != this.layer;
      if (this.fixedMesh == null || layerChanged) {
         if (this.fixedMesh != null) {
            this.fixedMesh.close();
         }

         SceneLevel alone = new SceneLevel(world, p -> {
            MultiblockShape.Cell c = this.shape.cells().get(p);
            return c == null || c.states().size() > 1 ? null : this.stateAt(p);
         });
         this.fixedMesh = new SceneMesh(alone, this.fixed.stream().filter(this::visible).toList(), view);
      }

      if (!this.changing.isEmpty() && (this.changingMesh == null || layerChanged || this.meshSecond != this.second)) {
         if (this.changingMesh != null) {
            this.changingMesh.close();
         }

         this.changingMesh = new SceneMesh(this.level, this.changing.stream().filter(this::visible).toList(), view);
      }

      this.meshLayer = this.layer;
      this.meshSecond = this.second;
   }

   @Nullable
   BlockPos render(GuiGraphics g, int x, int y, int w, int h, int mx, int my, boolean pick, boolean outlines) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return null;
      }

      lastDrawn = Util.getMillis();
      this.second = CycleClock.seconds();
      float size = Math.max(1.0F, Mth.sqrt(this.span(0) * this.span(0) + this.span(1) * this.span(1) + this.span(2) * this.span(2)));
      float scale = this.zoom * Math.min(w, h) * 0.9F / size;
      g.enableScissor(x, y, x + w, y + h);
      Matrix4f outer = new Matrix4f(g.pose().last().pose()).invert();
      g.pose().pushPose();

      try {
         g.pose().translate(x + w / 2.0F + this.panX, y + h / 2.0F + this.panY, 200.0F - scale * size / 2.0F);
         g.pose().scale(scale, -scale, scale);
         g.pose().mulPose(Axis.XP.rotationDegrees(this.pitch));
         g.pose().mulPose(Axis.YP.rotationDegrees(this.yaw));
         g.pose().translate(-this.middle(0), -this.middle(1), -this.middle(2));
         Matrix4f toGui = outer.mul(g.pose().last().pose(), new Matrix4f());
         Matrix4f fromGui = new Matrix4f(toGui).invert();
         Vector3f view = fromGui.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).normalize();
         this.prepare(mc.level, view);
         g.flush();
         RenderSystem.clear(256, Minecraft.ON_OSX);
         RenderSystem.enableDepthTest();
         RenderSystem.enableCull();
         FogRenderer.setupNoFog();
         Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(g.pose().last().pose());
         this.fixedMesh.draw(modelView, false, view);
         if (this.changingMesh != null) {
            this.changingMesh.draw(modelView, false, view);
         }

         this.renderEntities(g, mc);
         this.fixedMesh.draw(modelView, true, view);
         if (this.changingMesh != null) {
            this.changingMesh.draw(modelView, true, view);
         }

         BlockPos hit = pick && mx >= x && mx < x + w && my >= y && my < y + h ? this.pick(fromGui, mx + 0.5F, my + 0.5F) : null;
         this.renderBoxes(g.pose().last().pose(), outlines, hit);
         return hit;
      } finally {
         g.pose().popPose();
         g.disableScissor();
         RenderSystem.enableDepthTest();
         Lighting.setupFor3DItems();
      }
   }

   private float span(int axis) {
      return this.max[axis] - this.min[axis] + 1;
   }

   private float middle(int axis) {
      return (this.min[axis] + this.max[axis] + 1) / 2.0F;
   }

   private void renderEntities(GuiGraphics g, Minecraft mc) {
      Lighting.setupFor3DItems();
      float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);

      for (BlockPos p : this.entities) {
         BlockState st = this.stateAt(p);
         if (st != null && st.getBlock() instanceof EntityBlock) {
            BlockEntity be = this.level.getBlockEntity(p);
            if (be != null && !BROKEN.contains(be)) {
               this.renderEntity(g, mc, be, p, partial);
            }
         }
      }

      g.flush();
   }

   private <T extends BlockEntity> void renderEntity(GuiGraphics g, Minecraft mc, T be, BlockPos p, float partial) {
      BlockEntityRenderer<T> renderer = mc.getBlockEntityRenderDispatcher().getRenderer(be);
      if (renderer == null) {
         return;
      }

      var depth = g.pose().last();
      g.pose().pushPose();
      g.pose().translate((float)p.getX(), (float)p.getY(), (float)p.getZ());

      try {
         renderer.render(be, partial, g.pose(), g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
      } catch (Throwable t) {
         BROKEN.add(be);
         TrulyEnoughItems.LOGGER.debug("[TEI] {} could not be drawn in a multiblock", be.getType(), t);
      }

      while (g.pose().last() != depth && !g.pose().clear()) {
         g.pose().popPose();
      }
   }

   @Nullable
   private BlockPos pick(Matrix4f fromGui, float mx, float my) {
      Vector3f near = fromGui.transformPosition(new Vector3f(mx, my, (float)RAY_LENGTH));
      Vector3f far = fromGui.transformPosition(new Vector3f(mx, my, (float)-RAY_LENGTH));
      return this.pick(new Vec3(near), new Vec3(far));
   }

   @Nullable
   BlockPos pick(Vec3 from, Vec3 to) {
      double[] o = {from.x, from.y, from.z};
      double[] d = {to.x - from.x, to.y - from.y, to.z - from.z};
      double best = Double.MAX_VALUE;
      BlockPos hit = null;

      for (BlockPos p : this.shape.cells().keySet()) {
         if (this.visible(p)) {
            double at = enters(o, d, p);
            if (at < best) {
               double exact = this.enters(p, from, to, at);
               if (exact < best) {
                  best = exact;
                  hit = p;
               }
            }
         }
      }

      return hit;
   }

   private double enters(BlockPos p, Vec3 from, Vec3 to, double cube) {
      if (this.level == null) {
         return cube;
      }

      VoxelShape outline;
      try {
         outline = this.level.getBlockState(p).getShape(this.level, p);
      } catch (Throwable unsupported) {
         return cube;
      }

      if (outline.isEmpty() || outline == Shapes.block()) {
         return cube;
      }

      var clip = outline.clip(from, to, p);
      return clip == null ? Double.MAX_VALUE : clip.getLocation().distanceTo(from) / to.distanceTo(from);
   }

   private static double enters(double[] o, double[] d, BlockPos p) {
      int[] low = {p.getX(), p.getY(), p.getZ()};
      double in = 0.0;
      double out = 1.0;

      for (int i = 0; i < 3; i++) {
         if (Math.abs(d[i]) < 1.0E-9) {
            if (o[i] < low[i] || o[i] > low[i] + 1) {
               return Double.MAX_VALUE;
            }
         } else {
            double a = (low[i] - o[i]) / d[i];
            double b = (low[i] + 1 - o[i]) / d[i];
            in = Math.max(in, Math.min(a, b));
            out = Math.min(out, Math.max(a, b));
         }
      }

      return in <= out ? in : Double.MAX_VALUE;
   }

   private void renderBoxes(Matrix4f m, boolean outlines, @Nullable BlockPos hit) {
      RenderSystem.enableDepthTest();
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableCull();
      RenderSystem.setShader(GameRenderer::getPositionColorShader);
      if (outlines) {
         BufferBuilder b = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
         this.shape.cells().forEach((p, c) -> {
            if (c.color() != MultiblockShape.Cell.NO_COLOR && this.visible(p)) {
               frame(b, m, p, 0.0625F, 0.003F, 0xE6000000 | c.color());
            }
         });
         draw(b);
      }

      if (hit != null) {
         RenderSystem.depthMask(false);
         BufferBuilder b = Tesselator.getInstance().begin(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
         float e = 0.005F;
         box(b, m, hit.getX() - e, hit.getY() - e, hit.getZ() - e, hit.getX() + 1 + e, hit.getY() + 1 + e, hit.getZ() + 1 + e, 0x33FFFFFF);
         draw(b);
         RenderSystem.depthMask(true);
      }

      RenderSystem.enableCull();
      RenderSystem.disableBlend();
   }

   private static void draw(BufferBuilder b) {
      MeshData mesh = b.build();
      if (mesh != null) {
         BufferUploader.drawWithShader(mesh);
      }
   }

   private static void box(BufferBuilder b, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
      float[][] f = {
         {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1},
         {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
         {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0},
         {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
         {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0},
         {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}
      };

      for (float[] q : f) {
         for (int i = 0; i < 12; i += 3) {
            b.addVertex(m, q[i], q[i + 1], q[i + 2]).setColor(argb);
         }
      }
   }

   private static void frame(BufferBuilder b, Matrix4f m, BlockPos p, float t, float e, int argb) {
      float x0 = p.getX() - e;
      float y0 = p.getY() - e;
      float z0 = p.getZ() - e;
      float x1 = p.getX() + 1 + e;
      float y1 = p.getY() + 1 + e;
      float z1 = p.getZ() + 1 + e;

      for (int i = 0; i < 2; i++) {
         float ya = i == 0 ? y0 : y1 - t;

         for (int j = 0; j < 2; j++) {
            float za = j == 0 ? z0 : z1 - t;
            float xa = j == 0 ? x0 : x1 - t;
            float xb = i == 0 ? x0 : x1 - t;
            box(b, m, x0, ya, za, x1, ya + t, za + t, argb);
            box(b, m, xa, ya, z0, xa + t, ya + t, z1, argb);
            box(b, m, xb, y0, za, xb + t, y1, za + t, argb);
         }
      }
   }
}
