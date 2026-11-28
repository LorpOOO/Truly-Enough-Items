package dev.lorp.tei.mixin;

import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.gui.ItemListOverlay;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({RecipeBookComponent.class})
public abstract class RecipeBookComponentMixin {
   @Shadow
   public abstract boolean isVisible();

   @Shadow
   protected abstract void setVisible(boolean var1);

   @Inject(
      method = {"toggleVisibility"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void tei$toggleVisibility(CallbackInfo ci) {
      TeiConfig.RecipeBookAction action = TeiConfig.RECIPE_BOOK_ACTION.get();
      if (action != TeiConfig.RecipeBookAction.DEFAULT) {
         if (action == TeiConfig.RecipeBookAction.TOGGLE_CRAFTABLES) {
            ItemListOverlay.INSTANCE.toggleCraftables();
         } else {
            ItemListOverlay.INSTANCE.toggleHidden();
         }

         if (this.isVisible()) {
            this.setVisible(false);
         }

         ci.cancel();
      }
   }
}
