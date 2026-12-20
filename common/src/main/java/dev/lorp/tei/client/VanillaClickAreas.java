package dev.lorp.tei.client;

import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin;
import dev.lorp.tei.plugin.vanilla.VanillaPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.CrafterScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.network.chat.Component;

public final class VanillaClickAreas {
   private static final List<VanillaClickAreas.Area> AREAS = List.of(
      new VanillaClickAreas.Area(CraftingScreen.class, 88, 32, 28, 23, () -> List.of(VanillaPlugin.CRAFTING)),
      new VanillaClickAreas.Area(CrafterScreen.class, 88, 32, 28, 23, () -> List.of(VanillaPlugin.CRAFTING)),
      new VanillaClickAreas.Area(InventoryScreen.class, 137, 29, 10, 13, () -> List.of(VanillaPlugin.CRAFTING)),
      new VanillaClickAreas.Area(BrewingStandScreen.class, 97, 16, 14, 30, () -> List.of(ExtraVanillaPlugin.BREWING)),
      new VanillaClickAreas.Area(FurnaceScreen.class, 78, 32, 28, 23, () -> List.of(VanillaPlugin.SMELTING, VanillaPlugin.FUEL)),
      new VanillaClickAreas.Area(SmokerScreen.class, 78, 32, 28, 23, () -> List.of(VanillaPlugin.SMOKING, VanillaPlugin.FUEL)),
      new VanillaClickAreas.Area(BlastFurnaceScreen.class, 78, 32, 28, 23, () -> List.of(VanillaPlugin.BLASTING, VanillaPlugin.FUEL)),
      new VanillaClickAreas.Area(AnvilScreen.class, 102, 48, 22, 15, () -> List.of(ExtraVanillaPlugin.ANVIL)),
      new VanillaClickAreas.Area(GrindstoneScreen.class, 92, 31, 28, 21, () -> List.of(ExtraVanillaPlugin.GRINDSTONE)),
      new VanillaClickAreas.Area(SmithingScreen.class, 68, 49, 22, 15, () -> List.of(VanillaPlugin.SMITHING))
   );

   private VanillaClickAreas() {
   }

   private static String screenId(AbstractContainerScreen<?> acs) {
      if (acs instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) {
         return "inventory";
      }

      try {
         net.minecraft.resources.ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(acs.getMenu().getType());
         return id != null ? id.toString() : null;
      } catch (Throwable t) {
         return null;
      }
   }

   private static VanillaClickAreas.Area at(Screen screen, double mx, double my) {
      if (screen instanceof AbstractContainerScreen<?> acs) {
         double gx = mx - (double)acs.leftPos;
         double gy = my - (double)acs.topPos;
         String sid = screenId(acs);
         if (sid != null) {
            for (dev.lorp.tei.api.TeiMenus.Menu m : dev.lorp.tei.api.TeiMenus.all()) {
               for (dev.lorp.tei.api.TeiMenus.ClickArea a : m.clickAreas()) {
                  if ((a.screen().equals(sid) || a.screen().equals(acs.getClass().getName()))
                     && gx >= (double)a.x()
                     && gy >= (double)a.y()
                     && gx < (double)(a.x() + a.w())
                     && gy < (double)(a.y() + a.h())) {
                     net.minecraft.resources.ResourceLocation cid = m.id();
                     return new VanillaClickAreas.Area(acs.getClass(), a.x(), a.y(), a.w(), a.h(), () -> {
                        for (TeiCategory c : IndexManager.get().categories()) {
                           if (c.id().equals(cid)) {
                              return List.of(c);
                           }
                        }

                        return List.of();
                     });
                  }
               }
            }
         }

         for (VanillaClickAreas.Area a : AREAS) {
            if (a.screen == screen.getClass() && gx >= (double)a.x && gy >= (double)a.y && gx < (double)(a.x + a.w) && gy < (double)(a.y + a.h)) {
               return a;
            }
         }
      }

      return null;
   }

   public static boolean click(Screen screen, double mx, double my) {
      VanillaClickAreas.Area a = at(screen, mx, my);
      if (a == null) {
         return false;
      } else {
         List<TeiDisplay> displays = new ArrayList<>();

         for (TeiCategory c : a.categories.get()) {
            if (c != null) {
               displays.addAll(IndexManager.get().inCategory(c));
            }
         }

         return !displays.isEmpty() && RecipeScreen.openDisplays(displays);
      }
   }

   public static List<Component> tooltip(Screen screen, double mx, double my) {
      return at(screen, mx, my) == null ? List.of() : List.of(Component.translatable("tei.tooltip.show_recipes"));
   }

   private record Area(Class<?> screen, int x, int y, int w, int h, Supplier<List<TeiCategory>> categories) {
   }
}
