package dev.lorp.tei.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

final class MobImages {
   private static final int SIZE = 16;
   private static final int COLUMNS = 16;
   private static final int CELLS = COLUMNS * COLUMNS;
   private static final int DRAWS = 2;
   private static final long REDRAW_NS = 1000000000L;
   private static final long BUDGET_NS = 6000000L;
   private static final Map<EntityType<?>, MobImages.Cell> IMAGES = new IdentityHashMap<>();
   private static final Map<EntityType<?>, MobImages.Cell> WAITING = new IdentityHashMap<>();
   @Nullable
   private static TextureTarget target;
   private static int pixels;
   private static boolean broken;

   private MobImages() {
   }

   static boolean usable() {
      return !broken;
   }

   static void forget() {
      IMAGES.clear();
      WAITING.clear();
      TextureTarget old = target;
      target = null;
      if (old != null) {
         if (RenderSystem.isOnRenderThread()) {
            old.destroyBuffers();
         } else {
            RenderSystem.recordRenderCall(old::destroyBuffers);
         }
      }
   }

   static void draw(GuiGraphics g, EntityType<?> type) {
      long now = System.nanoTime();
      MobImages.Cell cell = IMAGES.get(type);
      if (cell == null) {
         cell = claim(type, now);
         if (cell == null) {
            return;
         }
      }

      cell.usedAt = now;
      if (cell.draws < DRAWS && now - cell.drawnAt > REDRAW_NS) {
         WAITING.put(type, cell);
      }

      if (cell.draws > 0 && target != null) {
         g.flush();
         float u0 = (float)(cell.index % COLUMNS) / COLUMNS;
         float v0 = (float)(cell.index / COLUMNS) / COLUMNS;
         float step = 1.0F / COLUMNS;
         Matrix4f m = g.pose().last().pose();
         RenderSystem.setShaderTexture(0, target.getColorTextureId());
         RenderSystem.setShader(GameRenderer::getPositionTexShader);
         RenderSystem.enableBlend();
         RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
         BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
         b.addVertex(m, 0.0F, 0.0F, 0.0F).setUv(u0, v0 + step);
         b.addVertex(m, 0.0F, SIZE, 0.0F).setUv(u0, v0);
         b.addVertex(m, SIZE, SIZE, 0.0F).setUv(u0 + step, v0);
         b.addVertex(m, SIZE, 0.0F, 0.0F).setUv(u0 + step, v0 + step);
         BufferUploader.drawWithShader(b.buildOrThrow());
         RenderSystem.defaultBlendFunc();
         RenderSystem.disableBlend();
      }
   }

   @Nullable
   private static MobImages.Cell claim(EntityType<?> type, long now) {
      int index = IMAGES.size();
      if (index >= CELLS) {
         EntityType<?> oldest = null;
         long at = now - REDRAW_NS;

         for (Map.Entry<EntityType<?>, MobImages.Cell> e : IMAGES.entrySet()) {
            if (e.getValue().usedAt - at < 0L) {
               at = e.getValue().usedAt;
               oldest = e.getKey();
            }
         }

         if (oldest == null) {
            return null;
         }

         index = IMAGES.remove(oldest).index;
         WAITING.remove(oldest);
      }

      MobImages.Cell cell = new MobImages.Cell(index, now - REDRAW_NS - 1L);
      IMAGES.put(type, cell);
      return cell;
   }

   static void prepare(GuiGraphics g) {
      if (broken || IMAGES.isEmpty()) {
         return;
      }

      int wanted = Math.max(SIZE, (int)Math.round(SIZE * Minecraft.getInstance().getWindow().getGuiScale()));
      if (target != null && wanted != pixels) {
         forget();
         return;
      }

      if (WAITING.isEmpty()) {
         return;
      }

      g.flush();
      int framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
      int[] viewport = new int[4];
      GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
      Matrix4fStack view = RenderSystem.getModelViewStack();
      Matrix4f projection = RenderSystem.getProjectionMatrix();
      VertexSorting sorting = RenderSystem.getVertexSorting();
      view.pushMatrix();

      try {
         if (target == null) {
            pixels = wanted;
            target = new TextureTarget(pixels * COLUMNS, pixels * COLUMNS, true, Minecraft.ON_OSX);
         }

         target.bindWrite(false);
         view.identity();
         view.translate(-1.0F, 1.0F, 0.0F);
         view.scale(2.0F / SIZE, -2.0F / SIZE, -0.001F);
         RenderSystem.applyModelViewMatrix();
         RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
         drawWaiting();
      } catch (Throwable t) {
         broken = true;
         dev.lorp.tei.TrulyEnoughItems.LOGGER.warn("[TEI] Mob images are not available; mobs are drawn directly", t);
      } finally {
         RenderSystem.disableScissor();
         RenderSystem.setProjectionMatrix(projection, sorting);
         view.popMatrix();
         RenderSystem.applyModelViewMatrix();
         GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
         RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
      }
   }

   private static void drawWaiting() {
      Minecraft mc = Minecraft.getInstance();
      long start = System.nanoTime();
      List<EntityType<?>> done = new ArrayList<>();

      for (Map.Entry<EntityType<?>, MobImages.Cell> e : WAITING.entrySet()) {
         if (!done.isEmpty() && System.nanoTime() - start > BUDGET_NS) {
            break;
         }

         EntityType<?> type = e.getKey();
         MobImages.Cell cell = e.getValue();
         int x = cell.index % COLUMNS * pixels;
         int y = cell.index / COLUMNS * pixels;
         target.bindWrite(false);
         RenderSystem.viewport(x, y, pixels, pixels);
         RenderSystem.enableScissor(x, y, pixels, pixels);
         RenderSystem.colorMask(true, true, true, true);
         RenderSystem.depthMask(true);
         RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
         RenderSystem.clearDepth(1.0);
         RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
         MobIngredients.drawModel(new GuiGraphics(mc, mc.renderBuffers().bufferSource()), type);
         cell.draws++;
         cell.drawnAt = System.nanoTime();
         if (cell.draws >= DRAWS) {
            MobIngredients.release(type);
         }

         done.add(type);
      }

      done.forEach(WAITING::remove);
   }

   private static final class Cell {
      private final int index;
      private int draws;
      private long drawnAt;
      private long usedAt;

      private Cell(int index, long drawnAt) {
         this.index = index;
         this.drawnAt = drawnAt;
      }
   }
}
