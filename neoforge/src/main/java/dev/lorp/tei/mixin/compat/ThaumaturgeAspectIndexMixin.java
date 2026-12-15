package dev.lorp.tei.mixin.compat;

import dev.lorp.tei.plugin.external.CatalogRuntime;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(
   targets = {"com.leclowndu93150.thaumaturge.client.network.AspectIndexClientHandler"},
   remap = false
)
public abstract class ThaumaturgeAspectIndexMixin {
   @Redirect(
      method = {"lambda$handle$0"},
      require = 0,
      remap = false,
      at = @At(
         value = "INVOKE",
         target = "Lnet/neoforged/fml/ModList;isLoaded(Ljava/lang/String;)Z",
         remap = false
      )
   )
   private static boolean tei$jeiLoaded(ModList list, String modId) {
      return "jei".equals(modId) ? CatalogRuntime.get() != null : list.isLoaded(modId);
   }

   @Redirect(
      method = {"lambda$handle$0"},
      require = 0,
      remap = false,
      at = @At(
         value = "INVOKE",
         target = "Lcom/leclowndu93150/thaumaturge/compat/jei/AspectJeiSync;rebuildAspectStackPages()V",
         remap = false
      )
   )
   private static void tei$rebuildPages() {
      CatalogRuntime.callStatic("com.leclowndu93150.thaumaturge.compat.jei.AspectJeiSync", "rebuildAspectStackPages");
   }
}
