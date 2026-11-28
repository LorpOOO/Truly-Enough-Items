package dev.lorp.tei.client;

import dev.lorp.tei.TrulyEnoughItems;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import org.jetbrains.annotations.Nullable;

public final class ExclusionAreas {
   private static final List<ExclusionAreas.Provider> PROVIDERS = new ArrayList<>();
   private static final List<ExclusionAreas.BoundsProvider> BOUNDS = new ArrayList<>();

   private ExclusionAreas() {
   }

   public static synchronized void clearSource(String source) {
      PROVIDERS.removeIf(p -> p.source.equals(source));
      BOUNDS.removeIf(p -> p.source.equals(source));
   }

   public static synchronized void add(String source, @Nullable Class<?> screenClass, boolean exact, BiConsumer<Screen, List<ExclusionAreas.Rect>> provider) {
      PROVIDERS.add(new ExclusionAreas.Provider(source, screenClass, exact, provider));
   }

   public static synchronized void addBounds(String source, @Nullable Class<?> screenClass, Function<Screen, ExclusionAreas.Rect> provider) {
      BOUNDS.add(new ExclusionAreas.BoundsProvider(source, screenClass, provider));
   }

   @Nullable
   public static synchronized ExclusionAreas.Rect screenBounds(Screen screen) {
      for (ExclusionAreas.BoundsProvider p : BOUNDS) {
         if (p.screenClass == null || p.screenClass == screen.getClass()) {
            try {
               ExclusionAreas.Rect r = p.provider.apply(screen);
               if (r != null && !r.empty()) {
                  return r;
               }
            } catch (Throwable var4) {
               TrulyEnoughItems.LOGGER.debug("[TEI] Screen bounds provider failed", var4);
            }
         }
      }

      return null;
   }

   public static synchronized List<ExclusionAreas.Rect> of(Screen screen) {
      List<ExclusionAreas.Rect> out = new ArrayList<>();

      for (ExclusionAreas.Provider p : PROVIDERS) {
         if (p.applies(screen)) {
            List<ExclusionAreas.Rect> found = new ArrayList<>();

            try {
               p.provider.accept(screen, found);
            } catch (Throwable var7) {
               TrulyEnoughItems.LOGGER.debug("[TEI] Exclusion area provider failed", var7);
            }

            for (ExclusionAreas.Rect r : found) {
               if (r != null && !r.empty() && r.right() > r.x() && r.bottom() > r.y()) {
                  out.add(r);
               }
            }
         }
      }

      return out;
   }

   public static ExclusionAreas.Rect of(Rect2i r) {
      return new ExclusionAreas.Rect(r.getX(), r.getY(), r.getWidth(), r.getHeight());
   }

   private static record BoundsProvider(String source, @Nullable Class<?> screenClass, Function<Screen, ExclusionAreas.Rect> provider) {
   }

   private static record Provider(String source, @Nullable Class<?> screenClass, boolean exact, BiConsumer<Screen, List<ExclusionAreas.Rect>> provider) {
      boolean applies(Screen s) {
         if (this.screenClass == null) {
            return true;
         } else {
            return this.exact ? s.getClass() == this.screenClass : this.screenClass.isInstance(s);
         }
      }
   }

   public static record Rect(int x, int y, int w, int h) {
      public int right() {
         return this.x + this.w;
      }

      public int bottom() {
         return this.y + this.h;
      }

      public boolean empty() {
         return this.w <= 0 || this.h <= 0;
      }

      public boolean contains(int px, int py) {
         return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
      }

      public ExclusionAreas.Rect overlap(ExclusionAreas.Rect o) {
         int l = Math.max(this.x, o.x);
         int t = Math.max(this.y, o.y);
         int r = Math.min(this.right(), o.right());
         int b = Math.min(this.bottom(), o.bottom());
         return r > l && b > t ? new ExclusionAreas.Rect(l, t, r - l, b - t) : new ExclusionAreas.Rect(0, 0, 0, 0);
      }
   }
}
