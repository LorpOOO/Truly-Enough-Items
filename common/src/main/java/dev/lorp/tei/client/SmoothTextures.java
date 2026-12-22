package dev.lorp.tei.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.lorp.tei.TrulyEnoughItems;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.PngInfo;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public final class SmoothTextures {
   private static final int MAX_SOURCE = 1024 * 1024;
   private static final int MAX_TARGET = 512 * 512;
   private static final int KEPT_SOURCE = 128 * 128;
   private static final long MAX_CACHED = 4L * 1024L * 1024L;
   private static final long IN_USE_MS = 1000L;
   private static final float EPSILON = 0.02F;
   private static final Map<ResourceLocation, Source> SOURCES = new HashMap<>();
   private static final LinkedHashMap<Key, Scaled> SCALED = new LinkedHashMap<>(64, 0.75F, true);
   private static long cached;
   private static int nextId;
   private static int active;

   private SmoothTextures() {
   }

   public static void draw(Runnable body) {
      active++;

      try {
         body.run();
      } finally {
         active--;
      }
   }

   public static void clear() {
      SCALED.values().forEach(SmoothTextures::release);
      SCALED.clear();
      SOURCES.clear();
      cached = 0L;
   }

   @Nullable
   public static ResourceLocation replacement(Matrix4f pose, ResourceLocation texture, int x1, int x2, int y1, int y2, float u1, float u2, float v1, float v2) {
      if (active == 0 || x1 == x2 || y1 == y2 || u1 == u2 || v1 == v2) {
         return null;
      }

      Matrix4f view = RenderSystem.getModelViewMatrix();
      if (pose.m01() != 0.0F || pose.m10() != 0.0F || view.m01() != 0.0F || view.m10() != 0.0F) {
         return null;
      }

      Source source = SOURCES.get(texture);
      if (source == null) {
         source = Source.of(texture);
         SOURCES.put(texture, source);
      }

      if (source.width == 0) {
         return null;
      }

      double gui = Minecraft.getInstance().getWindow().getGuiScale();
      double rx = Math.abs((x2 - x1) * (double)pose.m00() * view.m00() * gui / ((u2 - u1) * source.width));
      double ry = Math.abs((y2 - y1) * (double)pose.m11() * view.m11() * gui / ((v2 - v1) * source.height));
      if (even(rx) && even(ry) || source.blur && rx >= 1.0 && ry >= 1.0) {
         return null;
      }

      double exactW = source.width * rx;
      double exactH = source.height * ry;
      if (!(exactW >= 1.0) || !(exactH >= 1.0) || exactW * exactH > MAX_TARGET) {
         return null;
      }

      int w = (int)Math.round(exactW);
      int h = (int)Math.round(exactH);
      if (!onEdge(u1, w) || !onEdge(u2, w) || !onEdge(v1, h) || !onEdge(v2, h)) {
         return null;
      }

      Key key = new Key(texture, w, h);
      long now = System.currentTimeMillis();
      Scaled scaled = SCALED.get(key);
      if (scaled == null) {
         if (!makeRoom((long)w * h * 4L, now)) {
            return null;
         }

         scaled = create(texture, source, w, h);
         if (scaled == null) {
            return null;
         }

         SCALED.put(key, scaled);
         cached += scaled.size();
      }

      scaled.usedAt = now;

      return scaled.location;
   }

   private static boolean even(double ratio) {
      return ratio > 0.9 && Math.abs(ratio - Math.rint(ratio)) < EPSILON;
   }

   private static boolean onEdge(float at, int size) {
      return at >= 0.0F && at <= 1.0F && Math.abs(at * size - Math.rint(at * size)) < EPSILON;
   }

   private static boolean makeRoom(long size, long now) {
      Iterator<Scaled> it = SCALED.values().iterator();
      while (cached + size > MAX_CACHED && it.hasNext()) {
         Scaled old = it.next();
         if (now - old.usedAt < IN_USE_MS) {
            return false;
         }

         it.remove();
         cached -= old.size();
         release(old);
      }

      return cached + size <= MAX_CACHED;
   }

   private static void release(Scaled s) {
      Minecraft.getInstance().getTextureManager().release(s.location);
   }

   @Nullable
   private static Scaled create(ResourceLocation texture, Source source, int w, int h) {
      try {
         int[] pixels = source.pixels;
         if (pixels == null) {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture); NativeImage image = NativeImage.read(in)) {
               if (image.getWidth() != source.width || image.getHeight() != source.height) {
                  source.width = 0;
                  return null;
               }

               pixels = image.getPixelsRGBA();
            }

            if (pixels.length <= KEPT_SOURCE) {
               source.pixels = pixels;
            }
         }

         int[] out = resample(pixels, source.width, source.height, w, h);
         NativeImage image = new NativeImage(w, h, false);
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               image.setPixelRGBA(x, y, out[y * w + x]);
            }
         }

         ResourceLocation location = TrulyEnoughItems.id("smooth/" + nextId++);
         Minecraft.getInstance().getTextureManager().register(location, new ScaledTexture(image));
         return new Scaled(location, w, h);
      } catch (IOException | RuntimeException e) {
         source.width = 0;
         TrulyEnoughItems.LOGGER.debug("[TEI] Could not smooth texture {}", texture, e);
         return null;
      }
   }

   static int[] resample(int[] src, int sw, int sh, int w, int h) {
      int[] out = new int[w * h];
      double stepX = (double)sw / w;
      double stepY = (double)sh / h;

      for (int y = 0; y < h; y++) {
         double top = y * stepY;
         double bottom = Math.min(sh, top + stepY);

         for (int x = 0; x < w; x++) {
            double left = x * stepX;
            double right = Math.min(sw, left + stepX);
            double area = 0.0;
            double alpha = 0.0;
            double c0 = 0.0;
            double c1 = 0.0;
            double c2 = 0.0;

            for (int sy = (int)top; sy < sh && sy < bottom; sy++) {
               double wy = Math.min(bottom, sy + 1) - Math.max(top, sy);

               for (int sx = (int)left; sx < sw && sx < right; sx++) {
                  double weight = wy * (Math.min(right, sx + 1) - Math.max(left, sx));
                  int p = src[sy * sw + sx];
                  double a = weight * (p >>> 24);
                  area += weight;
                  alpha += a;
                  c0 += a * (p & 0xFF);
                  c1 += a * (p >> 8 & 0xFF);
                  c2 += a * (p >> 16 & 0xFF);
               }
            }

            if (alpha > 0.0) {
               out[y * w + x] = (int)Math.round(alpha / area) << 24
                  | (int)Math.round(c2 / alpha) << 16
                  | (int)Math.round(c1 / alpha) << 8
                  | (int)Math.round(c0 / alpha);
            }
         }
      }

      return bleedEdges(out, w, h);
   }

   private static int[] bleedEdges(int[] px, int w, int h) {
      int[] out = px.clone();
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            if (px[y * w + x] >>> 24 == 0) {
               int n = 0;
               int c0 = 0;
               int c1 = 0;
               int c2 = 0;
               for (int ny = Math.max(0, y - 1); ny <= Math.min(h - 1, y + 1); ny++) {
                  for (int nx = Math.max(0, x - 1); nx <= Math.min(w - 1, x + 1); nx++) {
                     int p = px[ny * w + nx];
                     if (p >>> 24 != 0) {
                        n++;
                        c0 += p & 0xFF;
                        c1 += p >> 8 & 0xFF;
                        c2 += p >> 16 & 0xFF;
                     }
                  }
               }

               out[y * w + x] = n == 0 ? 0 : c2 / n << 16 | c1 / n << 8 | c0 / n;
            }
         }
      }

      return out;
   }

   private record Key(ResourceLocation texture, int width, int height) {
   }

   private static final class Scaled {
      final ResourceLocation location;
      final int width;
      final int height;
      long usedAt;

      Scaled(ResourceLocation location, int width, int height) {
         this.location = location;
         this.width = width;
         this.height = height;
      }

      long size() {
         return (long)this.width * this.height * 4L;
      }
   }

   private static final class Source {
      int width;
      int height;
      boolean blur;
      @Nullable
      int[] pixels;

      static Source of(ResourceLocation texture) {
         Source s = new Source();
         AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(texture);
         if (t.getClass() != SimpleTexture.class) {
            return s;
         }

         try {
            Resource resource = Minecraft.getInstance().getResourceManager().getResourceOrThrow(texture);
            PngInfo info;
            try (InputStream in = resource.open()) {
               info = PngInfo.fromStream(in);
            }

            s.blur = resource.metadata().getSection(TextureMetadataSection.SERIALIZER).map(TextureMetadataSection::isBlur).orElse(false);
            if ((long)info.width() * info.height() <= MAX_SOURCE) {
               s.width = info.width();
               s.height = info.height();
            }
         } catch (IOException | RuntimeException e) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Could not read the size of texture {}", texture, e);
         }

         return s;
      }
   }

   private static final class ScaledTexture extends AbstractTexture {
      ScaledTexture(NativeImage image) {
         TextureUtil.prepareImage(this.getId(), 0, image.getWidth(), image.getHeight());
         image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, true, false, true);
      }

      @Override
      public void load(ResourceManager manager) {
      }
   }
}
