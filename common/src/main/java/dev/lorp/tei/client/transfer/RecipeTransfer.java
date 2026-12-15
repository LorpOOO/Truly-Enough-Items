package dev.lorp.tei.client.transfer;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.History;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.RecipeTreeScreen;
import dev.lorp.tei.plugin.external.WidgetTransfer;
import dev.lorp.tei.plugin.external.CatalogTransfer;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class RecipeTransfer {
   private static final List<TransferHandler> HANDLERS = new CopyOnWriteArrayList<>();
   private static WeakReference<AbstractContainerScreen<?>> lastHandled = new WeakReference<>(null);
   private static final Map<TeiDisplay, RecipeTransfer.Cached> CACHE = new WeakHashMap<>();
   private static long cacheTick;
   private static long cacheSignature;
   private static long sigTime;
   /** Weak: only an identity check, it must not keep a closed screen (and its player/level) alive. */
   private static WeakReference<AbstractContainerScreen<?>> sigScreen = new WeakReference<>(null);
   static final Component FILL = Component.translatableWithFallback("tooltip.emi.fill_recipe", "Fill Recipe");
   static final Component INAPPLICABLE = Component.translatableWithFallback("emi.inapplicable", "Current workstation does not support recipe");

   private RecipeTransfer() {
   }

   public static void register(TransferHandler handler) {
      HANDLERS.add(HANDLERS.size() - 1, handler);
   }

   public static void onOpening(@Nullable Screen cur, @Nullable Screen next) {
      if (!(next instanceof AbstractContainerScreen<?>) && !(next instanceof RecipeScreen) && !(next instanceof RecipeTreeScreen)) {
         // Cached transfers hold their container screen (menu, player, level) and displays: let them go with it.
         CACHE.clear();
      }

      if (next instanceof AbstractContainerScreen<?> acs) {
         lastHandled = new WeakReference<>(acs);
      } else if (next instanceof RecipeScreen || next instanceof RecipeTreeScreen) {
         if (cur instanceof AbstractContainerScreen<?> acs) {
            lastHandled = new WeakReference<>(acs);
         } else if (!(cur instanceof RecipeScreen) && !(cur instanceof RecipeTreeScreen)) {
            lastHandled = new WeakReference<>(null);
         }
      }
   }

   @Nullable
   public static AbstractContainerScreen<?> handledScreen() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         return null;
      } else {
         Screen s = mc.screen;
         if (s instanceof AbstractContainerScreen) {
            return (AbstractContainerScreen<?>)s;
         } else {
            if (s instanceof RecipeScreen || s instanceof RecipeTreeScreen) {
               AbstractContainerScreen<?> h = lastHandled.get();
               if (h != null && h.getMenu() == mc.player.containerMenu) {
                  return h;
               }
            }

            return null;
         }
      }
   }

   @Nullable
   public static Transfer find(TeiDisplay display) {
      AbstractContainerScreen<?> screen = handledScreen();
      if (screen == null) {
         return null;
      } else {
         long now = System.nanoTime();
         if (screen != sigScreen.get() || now - sigTime > 1000000L) {
            long sig = contentsSignature(screen);
            sigTime = now;
            if (screen != sigScreen.get() || sig != cacheSignature || now - cacheTick > 2000000000L) {
               CACHE.clear();
               cacheSignature = sig;
               sigScreen = new WeakReference<>(screen);
               cacheTick = now;
            }
         }

         RecipeTransfer.Cached c = CACHE.get(display);
         if (c != null && c.screen().get() == screen) {
            return c.transfer();
         } else {
            Transfer t = compute(screen, display);
            CACHE.put(display, new RecipeTransfer.Cached(t, now, new WeakReference<>(screen)));
            return t;
         }
      }
   }

   private static long contentsSignature(AbstractContainerScreen<?> screen) {
      AbstractContainerMenu menu = screen.getMenu();
      long sig = (long)menu.containerId;

      for (Slot s : menu.slots) {
         ItemStack st = s.getItem();
         sig = sig * 31L + (st.isEmpty() ? 0L : (long)ItemStack.hashItemAndComponents(st) * 17L + (long)st.getCount());
      }

      ItemStack carried = menu.getCarried();
      return sig * 31L + (carried.isEmpty() ? 0L : (long)ItemStack.hashItemAndComponents(carried) * 17L + (long)carried.getCount());
   }

   /** Cached transfers point at displays of the index being replaced. */
   public static void clearCache() {
      CACHE.clear();
   }

   public static void invalidate() {
      CACHE.clear();
      sigScreen = new WeakReference<>(null);
      lastHandled = new WeakReference<>(null);
   }

   @Nullable
   private static Transfer compute(AbstractContainerScreen<?> screen, TeiDisplay display) {
      for (TransferHandler h : HANDLERS) {
         try {
            Transfer t = h.find(screen, display);
            if (t != null) {
               return t;
            }
         } catch (Throwable var5) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Recipe transfer handler {} failed: {}", h.getClass().getSimpleName(), var5.toString());
         }
      }

      return null;
   }

   public static boolean supported(TeiDisplay display) {
      if (!TeiConfig.RECIPE_FILL_BUTTON.get()) {
         return false;
      } else {
         for (TransferHandler h : HANDLERS) {
            try {
               if (h.alwaysShows(display)) {
                  return true;
               }
            } catch (Throwable var4) {
            }
         }

         return find(display) != null;
      }
   }

   public static boolean perform(TeiDisplay display, int amount, Transfer.Destination destination) {
      AbstractContainerScreen<?> screen = handledScreen();
      if (screen == null) {
         return false;
      } else {
         CACHE.remove(display);
         Transfer t = find(display);
         if (t != null && t.canCraft()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen != screen) {
               mc.setScreen(screen);
            }

            boolean ok;
            try {
               ok = t.craft(amount, destination);
            } catch (Throwable var8) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Recipe transfer failed: {}", var8.toString());
               ok = false;
            }

            invalidate();
            if (ok) {
               History.addCraft(GridTransfer.firstOutput(display));
            }

            return ok;
         } else {
            return false;
         }
      }
   }

   static {
      HANDLERS.add(new WidgetTransfer());
      HANDLERS.add(new CatalogTransfer());
      HANDLERS.add(new GridTransfer());
   }

   private static record Cached(@Nullable Transfer transfer, long time, WeakReference<AbstractContainerScreen<?>> screen) {
   }
}
