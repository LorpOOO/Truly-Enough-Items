package dev.lorp.tei.plugin.external;

import java.util.List;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.Screen;

final class ScreenHandlers {
   private ScreenHandlers() {
   }

   static <H> boolean any(List<Entry<Class<?>, H>> handlers, Screen screen, Predicate<H> action) {
      for (Entry<Class<?>, H> e : handlers) {
         if (e.getKey().isInstance(screen)) {
            try {
               if (action.test(e.getValue())) {
                  return true;
               }
            } catch (Throwable var6) {
            }
         }
      }

      return false;
   }
}
