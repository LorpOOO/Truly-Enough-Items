package dev.lorp.tei.effect.api;

import dev.lorp.tei.client.effect.EffectIngredients;
import dev.lorp.tei.client.effect.EffectScreens;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.TooltipFlag;

public class TeiEffectApi {
   public static <T extends AbstractContainerScreen<?>> void registerScreenExtension(Class<T> screenClass, IEffectScreenExtension<T> extension) {
      EffectScreens.register(screenClass, extension);
   }

   public static void disableVanillaInventoryScreenExtension() {
      disableExtension(CreativeModeInventoryScreen.class);
      disableExtension(InventoryScreen.class);
      disableExtension(EffectRenderingInventoryScreen.class);
   }

   public static <T extends AbstractContainerScreen> void disableExtension(Class<T> screenClass) {
      EffectScreens.disable(screenClass);
   }

   public static void invokeEffectClicked(MobEffectInstance effectInstance, double mouseX, double mouseY, int button) {
      EffectScreens.open(effectInstance.getEffect(), button == 1);
   }

   public static List<Component> getEffectTooltip(MobEffectInstance effectInstance, TooltipFlag tooltipFlag, boolean reactsToShift, boolean showDuration) {
      return EffectIngredients.tooltip(effectInstance, showDuration);
   }

   public static boolean isEffectHidden(Holder<MobEffect> effect) {
      return EffectIngredients.isHidden(effect);
   }
}
