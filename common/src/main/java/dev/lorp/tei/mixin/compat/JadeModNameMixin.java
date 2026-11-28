package dev.lorp.tei.mixin.compat;

import dev.lorp.tei.TrulyEnoughItems;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
   targets = {"snownee.jade.impl.config.WailaConfig$ConfigGeneral"},
   remap = false
)
public abstract class JadeModNameMixin {
   @Inject(
      method = {"init"},
      at = {@At("HEAD")},
      require = 0,
      remap = false
   )
   private static void tei$modNameByTei(CallbackInfo ci) {
      try {
         Class<?> owner = MethodHandles.lookup().lookupClass();
         Field field = owner.getDeclaredField("itemModNameTooltipDisabledByMods");
         field.setAccessible(true);
         List<String> list = (List<String>)field.get(null);
         if (list != null && !list.contains("tei")) {
            list.add("tei");
         }
      } catch (Throwable var4) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Jade mod name list not found: {}", var4.toString());
      }
   }
}
