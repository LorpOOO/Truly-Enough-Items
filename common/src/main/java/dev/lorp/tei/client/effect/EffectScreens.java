package dev.lorp.tei.client.effect;

import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.platform.ClientServices;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.mehvahdjukaar.jeed.api.IEffectScreenExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class EffectScreens {
   private static final Map<Class<?>, IEffectScreenExtension<?>> EXTENSIONS = new ConcurrentHashMap<>();

   private EffectScreens() {
   }

   public static void register(Class<?> screenClass, IEffectScreenExtension<?> extension) {
      EXTENSIONS.put(screenClass, extension);
   }

   public static void disable(Class<?> screenClass) {
      EXTENSIONS.put(screenClass, IEffectScreenExtension.NO_OP);
   }

   @Nullable
   private static EffectScreens.Hit hit(Screen screen, double mx, double my, IEffectScreenExtension.CallReason reason) {
      for (Class<?> c = screen.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
         IEffectScreenExtension ext = EXTENSIONS.get(c);
         if (ext != null) {
            if (ext == IEffectScreenExtension.NO_OP) {
               return null;
            }

            try {
               MobEffectInstance e = ext.getEffectAtPosition(screen, mx, my, reason);
               return e == null ? null : new EffectScreens.Hit(e, false, ext.showDurationOnTooltip());
            } catch (Throwable var9) {
               return null;
            }
         }
      }

      return screen instanceof EffectRenderingInventoryScreen<?> inv ? inventoryHit(inv, mx, my) : null;
   }

   @Nullable
   private static EffectScreens.Hit inventoryHit(EffectRenderingInventoryScreen<?> inv, double mx, double my) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         return null;
      } else {
         TeiConfig.EffectLocation location = TeiConfig.EFFECT_LOCATION.get();
         if (location == TeiConfig.EffectLocation.HIDDEN) {
            return null;
         } else if (location == TeiConfig.EffectLocation.TOP) {
            MobEffectInstance top = ItemListOverlay.INSTANCE.topHoveredEffect();
            return top == null ? null : new EffectScreens.Hit(top, true, true);
         } else {
            Collection<MobEffectInstance> all = mc.player.getActiveEffects();
            int x = inv.leftPos + inv.imageWidth + 2;
            int room = inv.width - x;
            if (!all.isEmpty() && room >= 32) {
               boolean compact = room < 120;
               switch (location) {
                  case LEFT:
                     compact = false;
                     x = inv.leftPos - 2 - 120;
                     break;
                  case LEFT_COMPRESSED:
                     compact = true;
                     x = inv.leftPos - 2 - 32;
                     break;
                  case RIGHT_COMPRESSED:
                     compact = true;
               }

               int step = all.size() > 5 ? 132 / (all.size() - 1) : 33;
               int w = compact ? 32 : 120;
               if (!(mx < (double)x) && !(mx >= (double)(x + w))) {
                  List<MobEffectInstance> shown = all.stream().filter(ClientServices.CLIENT::shouldRenderEffect).sorted().toList();
                  MobEffectInstance found = null;
                  int y = inv.topPos;

                  for (MobEffectInstance e : shown) {
                     if (my >= (double)y && my <= (double)(y + step)) {
                        found = e;
                     }

                     y += step;
                  }

                  return found == null ? null : new EffectScreens.Hit(found, compact, compact);
               } else {
                  return null;
               }
            } else {
               return null;
            }
         }
      }
   }

   public static void onGatherTooltips(MobEffectInstance effect, List<Component> tooltip) {
      List<Component> desc = EffectIngredients.wrappedDescription(effect.getEffect());
      if (!desc.isEmpty()) {
         tooltip.addAll(desc);
      }
   }

   public static void onRender(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
      if (screen instanceof AbstractContainerScreen) {
         EffectScreens.Hit h = hit(screen, (double)mouseX, (double)mouseY, IEffectScreenExtension.CallReason.TOOLTIP);
         if (h != null && !h.vanillaTooltip()) {
            List<Component> lines = new ArrayList<>(EffectIngredients.tooltip(h.effect(), h.showDuration()));
            dev.lorp.tei.client.TeiClient.inScreenSpace(graphics, () -> graphics.renderComponentTooltip(Minecraft.getInstance().font, lines, mouseX, mouseY));
         }
      }
   }

   public static boolean onClick(Screen screen, double mx, double my, int button) {
      if ((button == 0 || button == 1) && screen instanceof AbstractContainerScreen) {
         EffectScreens.Hit h = hit(screen, mx, my, IEffectScreenExtension.CallReason.MOUSE_CLICKED);
         return h != null && open(h.effect().getEffect(), button == 1);
      } else {
         return false;
      }
   }

   @Nullable
   public static MobEffectInstance effectAt(Screen screen, double mx, double my) {
      EffectScreens.Hit h = hit(screen, mx, my, IEffectScreenExtension.CallReason.TOOLTIP);
      return h == null ? null : h.effect();
   }

   @Nullable
   public static ItemStack hovered(Screen screen, double mx, double my) {
      if (!(screen instanceof AbstractContainerScreen)) {
         return null;
      } else {
         EffectScreens.Hit h = hit(screen, mx, my, IEffectScreenExtension.CallReason.RECIPE_KEY);
         return h == null ? null : EffectIngredients.stack(h.effect().getEffect());
      }
   }

   public static boolean open(Holder<MobEffect> effect, boolean uses) {
      return ItemListOverlay.openRecipes(EffectIngredients.stack(effect), uses);
   }

   private static record Hit(MobEffectInstance effect, boolean vanillaTooltip, boolean showDuration) {
   }
}
