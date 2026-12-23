package dev.lorp.tei.compat.vectorlib;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Services;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

/**
 * VectorLib's {@code CanvasHandledScreen} (shops, lobbies, stake screens) is a container screen without visible slots that
 * fills the window. It asks item-list mods to stay away unless the screen turns {@code overlays(true)} on: EMI and JEI
 * respect that because they hook the vanilla container render, which such a screen skips. TEI draws from screen events
 * instead, so it reads the flag itself.
 *
 * <p>Read by reflection, so TEI needs no VectorLib dependency: a public no-argument {@code overlays()} getter if VectorLib
 * has one, else the private {@code overlays} field. If neither can be read, TEI shows on the screen as before and logs once.
 */
public final class VectorLibScreens {
   private static final String CANVAS_SCREEN = "net.ledok.vectorlib.client.presentation.CanvasHandledScreen";
   private static final boolean LOADED = Services.PLATFORM.isModLoaded("vectorlib");
   @Nullable
   private static Class<?> canvasClass;
   @Nullable
   private static Method getter;
   @Nullable
   private static Field field;
   private static boolean failed;

   private VectorLibScreens() {
   }

   /** True for a VectorLib canvas screen that has not turned item-list overlays on: TEI draws nothing and takes no input there. */
   public static boolean hidesItemList(Screen screen) {
      if (!LOADED || failed) {
         return false;
      }

      Class<?> canvas = canvasClassOf(screen.getClass());
      if (canvas == null) {
         return false;
      }

      try {
         if (getter == null && field == null) {
            resolve(canvas);
         }

         Object on = getter != null ? getter.invoke(screen) : field.get(screen);
         return !Boolean.TRUE.equals(on);
      } catch (ReflectiveOperationException | RuntimeException e) {
         failed = true;
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read VectorLib's overlays flag; TEI shows on its canvas screens", e);
         return false;
      }
   }

   @Nullable
   private static Class<?> canvasClassOf(Class<?> c) {
      Class<?> known = canvasClass;
      for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
         if (k == known || known == null && CANVAS_SCREEN.equals(k.getName())) {
            canvasClass = k;
            return k;
         }
      }

      return null;
   }

   private static void resolve(Class<?> canvas) throws ReflectiveOperationException {
      try {
         Method m = canvas.getMethod("overlays");
         if (m.getReturnType() == boolean.class) {
            getter = m;
            return;
         }
      } catch (NoSuchMethodException ignored) {
      }

      Field f = canvas.getDeclaredField("overlays");
      f.setAccessible(true);
      field = f;
   }
}
