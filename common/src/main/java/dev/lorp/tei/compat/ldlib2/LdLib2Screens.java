package dev.lorp.tei.compat.ldlib2;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.ExclusionAreas;
import dev.lorp.tei.platform.Services;
import java.lang.invoke.MethodHandle;
import java.lang.ref.WeakReference;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.MethodHandles.Lookup;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;

public final class LdLib2Screens {
   private static final boolean LOADED = Services.PLATFORM.isModLoaded("ldlib2");
   private static final long REFRESH_NS = 100000000L;
   private static final int MAX_ELEMENTS = 4096;
   private static boolean ready;
   private static boolean failed;
   private static Class<?> holderClass;
   private static Class<?> elementClass;
   private static MethodHandle holderUi;
   private static MethodHandle menuUi;
   private static MethodHandle uiField;
   private static MethodHandle rootField;
   private static MethodHandle posX;
   private static MethodHandle posY;
   private static MethodHandle sizeW;
   private static MethodHandle sizeH;
   private static MethodHandle displayed;
   private static MethodHandle visible;
   private static MethodHandle children;
   /** UIElement.localToWorld / localToWorldNormal; null on an LDLib2 without them (raw layout values then). */
   @Nullable
   private static MethodHandle toWorld;
   @Nullable
   private static MethodHandle toWorldNormal;
   /** ModularUI.hitTestAtScreen and UIElement.getParent: used to tell which coordinate space the layout values are in. */
   @Nullable
   private static MethodHandle hitTest;
   @Nullable
   private static MethodHandle parentOf;
   /** Whether this refresh maps layout values through localToWorld (older LDLib2) or uses them raw (2.2.46+). */
   private static boolean mapped;
   /** Weak: an identity check only, it must not keep a closed screen alive. */
   private static WeakReference<Screen> cachedFor = new WeakReference<>(null);
   private static long cachedAt;
   @Nullable
   private static ExclusionAreas.Rect cachedBounds;
   private static List<ExclusionAreas.Rect> cachedAreas = List.of();
   @Nullable
   private static Object lastUi;

   private LdLib2Screens() {
   }

   @Nullable
   public static ExclusionAreas.Rect bounds(Screen screen) {
      if (!LOADED) {
         return null;
      } else {
         refresh(screen);
         return cachedBounds;
      }
   }

   /** Whether {@code screen} shows an LDLib2 ModularUI (TEI then works out its window itself). */
   public static boolean handles(Screen screen) {
      if (!LOADED || !init()) {
         return false;
      }

      try {
         return root(screen) != null;
      } catch (Throwable e) {
         return false;
      }
   }

   private static final java.util.Set<Class<?>> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

   /** One line per LDLib2 screen class with the boxes TEI considered, so a misplaced layout can be read from the log. */
   public static void logOnce(Screen screen, @Nullable ExclusionAreas.Rect container, @Nullable ExclusionAreas.Rect chosen) {
      if (LOGGED.add(screen.getClass())) {
         TrulyEnoughItems.LOGGER.info(
            "[TEI] LDLib2 screen {} ({}x{}): container box {}, LDLib2 layout {} ({}), using {}",
            screen.getClass().getName(), screen.width, screen.height, container, cachedBounds, mapped ? "mapped" : "raw", chosen
         );
      }
   }

   public static List<ExclusionAreas.Rect> extraAreas(Screen screen) {
      if (!LOADED) {
         return List.of();
      } else {
         refresh(screen);
         return cachedAreas;
      }
   }

   private static void refresh(Screen screen) {
      long now = System.nanoTime();
      if (screen != cachedFor.get() || now - cachedAt >= 100000000L) {
         cachedFor = new WeakReference<>(screen);
         cachedAt = now;
         cachedBounds = null;
         cachedAreas = List.of();
         if (init()) {
            try {
               Object root = root(screen);
               if (root == null) {
                  return;
               }

               mapped = chooseMapping(root);
               ExclusionAreas.Rect r = rect(root);

               for (int depth = 0; depth < 8 && !r.empty() && r.w() >= screen.width && r.h() >= screen.height; depth++) {
                  Object only = null;
                  ExclusionAreas.Rect union = null;
                  int count = 0;

                  for (Object child : (List)children.invoke((Object)root)) {
                     if ((boolean)displayed.invoke((Object)child) && (boolean)visible.invoke((Object)child)) {
                        ExclusionAreas.Rect c = rect(child);
                        if (!c.empty()) {
                           count++;
                           only = child;
                           union = union == null
                              ? c
                              : new ExclusionAreas.Rect(
                                 Math.min(union.x(), c.x()),
                                 Math.min(union.y(), c.y()),
                                 Math.max(union.right(), c.right()) - Math.min(union.x(), c.x()),
                                 Math.max(union.bottom(), c.bottom()) - Math.min(union.y(), c.y())
                              );
                        }
                     }
                  }

                  if (union == null) {
                     return;
                  }

                  r = union;
                  if (count != 1) {
                     break;
                  }

                  root = only;
               }

               if (r.empty()) {
                  return;
               }

               cachedBounds = r;
               List<ExclusionAreas.Rect> areas = new ArrayList<>();
               int[] budget = new int[]{4096};

               for (Object childx : (List)children.invoke((Object)root)) {
                  collect(childx, r, areas, budget);
               }

               cachedAreas = areas;
            } catch (Throwable var12) {
               TrulyEnoughItems.LOGGER.debug("[TEI] LDLib2 screen bounds failed", var12);
            }
         }
      }
   }

   private static void collect(Object element, ExclusionAreas.Rect root, List<ExclusionAreas.Rect> out, int[] budget) throws Throwable {
      if (--budget[0] >= 0 && (boolean)displayed.invoke((Object)element) && (boolean)visible.invoke((Object)element)) {
         ExclusionAreas.Rect r = rect(element);
         if (!r.empty() && (r.x() < root.x() || r.y() < root.y() || r.right() > root.right() || r.bottom() > root.bottom())) {
            boolean inside = false;

            for (ExclusionAreas.Rect o : out) {
               if (r.x() >= o.x() && r.y() >= o.y() && r.right() <= o.right() && r.bottom() <= o.bottom()) {
                  inside = true;
                  break;
               }
            }

            if (!inside) {
               out.add(r);
            }
         }

         for (Object child : (List)children.invoke((Object)element)) {
            collect(child, root, out, budget);
         }
      }
   }

   /**
    * The element's box in screen (GUI) coordinates. Layout position and size are in the element's local space, which
    * a parent may translate or scale (MBD2 machine UIs do), so map them the way LDLib2's own EMI/JEI bridge does;
    * reading them raw put the bounds beside the real panel and TEI laid its sidebars over the machine.
    */
   private static ExclusionAreas.Rect rect(Object element) throws Throwable {
      float x = (float)posX.invoke((Object)element);
      float y = (float)posY.invoke((Object)element);
      float w = (float)sizeW.invoke((Object)element);
      float h = (float)sizeH.invoke((Object)element);
      MethodHandle pos = toWorld;
      MethodHandle size = toWorldNormal;
      if (mapped && pos != null && size != null) {
         Vector2f p = (Vector2f)pos.invoke((Object)element, new Vector2f(x, y));
         Vector2f s = (Vector2f)size.invoke((Object)element, new Vector2f(w, h));
         x = p.x;
         y = p.y;
         w = s.x;
         h = s.y;
      }

      return new ExclusionAreas.Rect(Math.round(x), Math.round(y), Math.round(w), Math.round(h));
   }

   /**
    * LDLib2 2.2.46+ keeps positions in screen space already (and hands JEI exactly those), while older versions needed
    * the element's local-to-world pose. Mapping them twice shifted the bounds onto the machine (roll_mod's crop
    * manager), so test both against LDLib2's own hit test and take the one that lands on the UI.
    */
   private static boolean chooseMapping(Object root) throws Throwable {
      if (toWorld == null || toWorldNormal == null) {
         return false;
      }

      Object panel = panel(root);
      mapped = false;
      ExclusionAreas.Rect raw = rect(panel);
      mapped = true;
      ExclusionAreas.Rect world = rect(panel);
      if (raw.equals(world)) {
         return false;
      }

      boolean rawHits = hits(raw, panel);
      boolean worldHits = hits(world, panel);
      // Raw is what current LDLib2 reports to JEI, so it wins when the test cannot decide.
      return worldHits && !rawHits;
   }

   /** The first visible, non-empty child of the root (the root itself is often the whole screen), else the root. */
   private static Object panel(Object root) throws Throwable {
      for (Object child : (List)children.invoke((Object)root)) {
         if ((boolean)displayed.invoke((Object)child) && (boolean)visible.invoke((Object)child) && !rect(child).empty()) {
            return child;
         }
      }

      return root;
   }

   /** Whether LDLib2's own hit test at the box centre lands on the element or one of its descendants. */
   private static boolean hits(ExclusionAreas.Rect r, Object element) {
      Object ui = lastUi;
      if (hitTest == null || parentOf == null || ui == null || r.empty()) {
         return false;
      }

      try {
         Object hit = (Object)hitTest.invoke((Object)ui, (float)(r.x() + r.w() / 2.0), (float)(r.y() + r.h() / 2.0));

         for (int i = 0; hit != null && i < 64; i++) {
            if (hit == element) {
               return true;
            }

            hit = (Object)parentOf.invoke((Object)hit);
         }

         return false;
      } catch (Throwable e) {
         return false;
      }
   }

   @Nullable
   private static Object root(Screen screen) throws Throwable {
      Object ui = null;
      if (screen instanceof AbstractContainerScreen<?> acs && menuUi != null && menuUi.type().parameterType(0).isInstance(acs.getMenu())) {
         ui = (Object)menuUi.invoke((AbstractContainerMenu)acs.getMenu());
      }

      if (ui == null && holderClass.isInstance(screen)) {
         ui = (Object)holderUi.invoke((Screen)screen);
      }

      if (ui == null) {
         for (Object child : screen.children()) {
            if (holderClass.isInstance(child)) {
               ui = (Object)holderUi.invoke((Object)child);
               if (ui != null) {
                  break;
               }
            }
         }
      }

      lastUi = ui;
      if (ui == null) {
         return null;
      } else {
         Object u = (Object)uiField.invoke((Object)ui);
         return u == null ? null : (Object)rootField.invoke((Object)u);
      }
   }

   private static boolean init() {
      if (!ready && !failed) {
         try {
            Lookup l = MethodHandles.publicLookup();
            ClassLoader cl = LdLib2Screens.class.getClassLoader();
            holderClass = Class.forName("com.lowdragmc.lowdraglib2.gui.holder.IModularUIHolder", false, cl);
            Class<?> modularUi = Class.forName("com.lowdragmc.lowdraglib2.gui.ui.ModularUI", false, cl);
            Class<?> uiClass = Class.forName("com.lowdragmc.lowdraglib2.gui.ui.UI", false, cl);
            elementClass = Class.forName("com.lowdragmc.lowdraglib2.gui.ui.UIElement", false, cl);
            holderUi = l.findVirtual(holderClass, "getModularUI", MethodType.methodType(modularUi));

            try {
               Class<?> menu = Class.forName("com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu", false, cl);
               menuUi = l.findVirtual(menu, "getModularUI", MethodType.methodType(modularUi));
            } catch (ReflectiveOperationException var5) {
               menuUi = null;
            }

            uiField = l.findGetter(modularUi, "ui", uiClass);
            rootField = l.findGetter(uiClass, "rootElement", elementClass);
            posX = l.findVirtual(elementClass, "getPositionX", MethodType.methodType(float.class));
            posY = l.findVirtual(elementClass, "getPositionY", MethodType.methodType(float.class));
            sizeW = l.findVirtual(elementClass, "getSizeWidth", MethodType.methodType(float.class));
            sizeH = l.findVirtual(elementClass, "getSizeHeight", MethodType.methodType(float.class));
            displayed = l.findVirtual(elementClass, "isDisplayed", MethodType.methodType(boolean.class));
            visible = l.findVirtual(elementClass, "isVisible", MethodType.methodType(boolean.class));
            children = l.findVirtual(elementClass, "getChildren", MethodType.methodType(List.class));

            try {
               toWorld = l.findVirtual(elementClass, "localToWorld", MethodType.methodType(Vector2f.class, Vector2f.class));
               toWorldNormal = l.findVirtual(elementClass, "localToWorldNormal", MethodType.methodType(Vector2f.class, Vector2f.class));
            } catch (ReflectiveOperationException var7) {
               toWorld = null;
               toWorldNormal = null;
            }

            try {
               hitTest = l.findVirtual(modularUi, "hitTestAtScreen", MethodType.methodType(elementClass, float.class, float.class));
               parentOf = l.findVirtual(elementClass, "getParent", MethodType.methodType(elementClass));
            } catch (ReflectiveOperationException e) {
               hitTest = null;
               parentOf = null;
            }

            ready = true;
         } catch (Throwable var6) {
            failed = true;
            TrulyEnoughItems.LOGGER.warn("[TEI] LDLib2 found but its ModularUI layout could not be read; TEI may overlap its screens", var6);
         }

         return ready;
      } else {
         return ready;
      }
   }
}
