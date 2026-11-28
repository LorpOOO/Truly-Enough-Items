package dev.lorp.tei.mixin;

import com.google.gson.JsonElement;
import dev.lorp.tei.effect.EffectDataLoader;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({SimpleJsonResourceReloadListener.class})
public abstract class SimpleJsonRecipeDataMixin {
   @Inject(
      method = {"prepare(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/util/Map;"},
      at = {@At("RETURN")},
      require = 0
   )
   private void tei$takeEffectData(ResourceManager manager, ProfilerFiller profiler, CallbackInfoReturnable<Map<ResourceLocation, JsonElement>> cir) {
      if ((Object)this instanceof RecipeManager) {
         try {
            EffectDataLoader.takeFromRecipes(manager, (Map<ResourceLocation, JsonElement>)cir.getReturnValue());
         } catch (UnsupportedOperationException var5) {
         }
      }
   }
}
