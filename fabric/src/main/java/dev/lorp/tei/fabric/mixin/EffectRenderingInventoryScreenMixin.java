package dev.lorp.tei.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.lorp.tei.client.effect.EffectScreens;
import dev.lorp.tei.client.gui.ItemListOverlay;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NeoForge's ScreenEvent.RenderInventoryMobEffects (the item list moves or hides the effect column) and
 * GatherEffectScreenTooltipsEvent (effect descriptions in the compact tooltip). Optional: a mismatch only loses them.
 */
@Mixin(EffectRenderingInventoryScreen.class)
public abstract class EffectRenderingInventoryScreenMixin {
   @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true, require = 0)
   private void tei$hideEffects(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
      ItemListOverlay.EffectPlacement p = ItemListOverlay.INSTANCE.mobEffects((EffectRenderingInventoryScreen<?>)(Object)this);
      if (p != null && p.hidden()) {
         ci.cancel();
      }
   }

   // Locals: this, graphics, mouseX, mouseY, then i (the column's x) at 4 and flag (wide layout) at 7.
   @ModifyVariable(method = "renderEffects", at = @At(value = "STORE", ordinal = 0), index = 4, require = 0)
   private int tei$effectsX(int x) {
      ItemListOverlay.EffectPlacement p = ItemListOverlay.INSTANCE.mobEffects((EffectRenderingInventoryScreen<?>)(Object)this);
      return p != null && p.horizontalOffset() != null ? p.horizontalOffset() : x;
   }

   @ModifyVariable(method = "renderEffects", at = @At(value = "STORE", ordinal = 0), index = 7, require = 0)
   private boolean tei$effectsWide(boolean wide) {
      ItemListOverlay.EffectPlacement p = ItemListOverlay.INSTANCE.mobEffects((EffectRenderingInventoryScreen<?>)(Object)this);
      return p != null && p.compact() != null ? !p.compact() : wide;
   }

   @ModifyArg(
      method = "renderEffects",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/GuiGraphics;renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;II)V"
      ),
      index = 1,
      require = 0
   )
   private List<Component> tei$effectTooltip(List<Component> lines, @Local MobEffectInstance effect) {
      List<Component> out = new ArrayList<>(lines);
      EffectScreens.onGatherTooltips(effect, out);
      return out;
   }
}
