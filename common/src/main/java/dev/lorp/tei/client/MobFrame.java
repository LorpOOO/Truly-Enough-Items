package dev.lorp.tei.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.jetbrains.annotations.Nullable;

public record MobFrame(float x, float y, float size) {
   private static final float MARGIN = 1.06F;
   private static final float WIDE = 4.0F;
   private static final float LONG = 2.2F;
   private static final float SHORT_PART = 0.56F;
   private static final float MOST_ZOOM = 1.7F;
   private static final int STEPS = 32;

   @Nullable
   public static MobFrame of(MobFrame.Shape shape) {
      if (shape.count < 4) {
         return null;
      }

      float w = shape.x1 - shape.x0;
      float h = shape.y1 - shape.y0;
      float longest = Math.max(w, h);
      if (!(longest > 0.0F) || Float.isInfinite(longest)) {
         return null;
      }

      float x = (shape.x0 + shape.x1) / 2.0F;
      float y = (shape.y0 + shape.y1) / 2.0F;
      if (w < WIDE || h * LONG >= w) {
         return new MobFrame(x, y, longest * MARGIN);
      }

      float size = Math.max(w / MOST_ZOOM, h / SHORT_PART);
      return new MobFrame(shape.fullest(size), y, size);
   }

   public MobFrame viewed(MobView view) {
      return new MobFrame(this.x + view.x() * this.size, this.y + view.y() * this.size, this.size / view.zoom());
   }

   public static final class Shape implements MultiBufferSource {
      private static final MobFrame.Sink NOTHING = new MobFrame.Sink(null);
      private final Map<RenderType, MobFrame.Sink> sinks = new IdentityHashMap<>();
      private float[] corners = new float[3072];
      private int count;
      private float x0 = Float.POSITIVE_INFINITY;
      private float y0 = Float.POSITIVE_INFINITY;
      private float x1 = Float.NEGATIVE_INFINITY;
      private float y1 = Float.NEGATIVE_INFINITY;

      @Override
      public VertexConsumer getBuffer(RenderType type) {
         return type.mode() == VertexFormat.Mode.QUADS ? this.sinks.computeIfAbsent(type, t -> new MobFrame.Sink(this)) : NOTHING;
      }

      private void quad(float[] q) {
         if (this.count * 2 + 8 > this.corners.length) {
            this.corners = java.util.Arrays.copyOf(this.corners, this.corners.length * 2);
         }

         for (int i = 0; i < 4; i++) {
            float x = q[i * 2];
            float y = q[i * 2 + 1];
            this.corners[this.count * 2] = x;
            this.corners[this.count * 2 + 1] = y;
            this.count++;
            this.x0 = Math.min(this.x0, x);
            this.y0 = Math.min(this.y0, y);
            this.x1 = Math.max(this.x1, x);
            this.y1 = Math.max(this.y1, y);
         }
      }

      private float fullest(float size) {
         float length = this.x1 - this.x0;
         float best = this.x0 + length / 2.0F;
         float most = -1.0F;

         for (int s = 0; s <= STEPS; s++) {
            float start = this.x0 + (length - size) * s / STEPS;
            float covered = 0.0F;

            for (int q = 0; q + 4 <= this.count; q += 4) {
               float area = 0.0F;
               float from = Float.POSITIVE_INFINITY;
               float to = Float.NEGATIVE_INFINITY;

               for (int i = 0; i < 4; i++) {
                  int a = (q + i) * 2;
                  int b = (q + (i + 1) % 4) * 2;
                  area += this.corners[a] * this.corners[b + 1] - this.corners[b] * this.corners[a + 1];
                  from = Math.min(from, this.corners[a]);
                  to = Math.max(to, this.corners[a]);
               }

               float seen = Math.min(to, start + size) - Math.max(from, start);
               if (seen > 0.0F) {
                  covered += Math.abs(area) * seen / (to - from);
               }
            }

            covered *= 1.0F - 0.05F * Math.abs(2.0F * s / STEPS - 1.0F);
            if (covered > most) {
               most = covered;
               best = start + size / 2.0F;
            }
         }

         return best;
      }
   }

   private static final class Sink implements VertexConsumer {
      @Nullable
      private final MobFrame.Shape shape;
      private final float[] quad = new float[8];
      private int at;

      private Sink(@Nullable MobFrame.Shape shape) {
         this.shape = shape;
      }

      @Override
      public VertexConsumer addVertex(float x, float y, float z) {
         if (this.shape != null) {
            this.quad[this.at * 2] = x;
            this.quad[this.at * 2 + 1] = y;
            if (++this.at == 4) {
               this.at = 0;
               this.shape.quad(this.quad);
            }
         }

         return this;
      }

      @Override
      public VertexConsumer setColor(int r, int g, int b, int a) {
         return this;
      }

      @Override
      public VertexConsumer setUv(float u, float v) {
         return this;
      }

      @Override
      public VertexConsumer setUv1(int u, int v) {
         return this;
      }

      @Override
      public VertexConsumer setUv2(int u, int v) {
         return this;
      }

      @Override
      public VertexConsumer setNormal(float x, float y, float z) {
         return this;
      }
   }
}
