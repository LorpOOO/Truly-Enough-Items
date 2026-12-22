package dev.lorp.tei.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class CategoryIcons {
   private static final Map<ResourceLocation, CategoryIcons.Renderer> ICONS = new ConcurrentHashMap<>();

   private CategoryIcons() {
   }

   public static void clear() {
      ICONS.clear();
   }

   public static void register(ResourceLocation category, CategoryIcons.Renderer renderer) {
      ICONS.put(category, renderer);
   }

   public static volatile java.util.function.Function<ResourceLocation, CategoryIcons.Renderer> override = id -> null;

   public static void draw(GuiGraphics g, TeiCategory c, int x, int y) {
      CategoryIcons.Renderer o = override.apply(c.id());
      if (o != null) {
         o.draw(g, x, y);
         return;
      }

      TeiMenus.Menu m = TeiMenus.get(c.id());
      if (m != null && m.iconSprite() != null) {
         m.iconSprite().draw(g, x, y);
         return;
      }

      if (m != null && m.icon() != null) {
         g.renderItem(m.icon(), x, y);
         return;
      }

      CategoryIcons.Renderer r = ICONS.get(c.id());
      if (r != null) {
         try {
            r.draw(g, x, y);
            return;
         } catch (Throwable var6) {
            ICONS.remove(c.id());
         }
      }

      g.renderItem(c.icon(), x, y);
   }

   @FunctionalInterface
   public interface Renderer {
      void draw(GuiGraphics var1, int var2, int var3);
   }
}
