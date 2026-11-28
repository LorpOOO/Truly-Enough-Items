package dev.lorp.tei.mixin;

import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.i18n.FMLTranslations;
import net.neoforged.neoforge.client.gui.ModListScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin({ModListScreen.class})
public abstract class ModListScreenMixin {
   @ModifyArg(
      method = {"updateCache"},
      require = 0,
      at = @At(
         value = "INVOKE",
         target = "Lnet/neoforged/neoforge/client/gui/ModListScreen$InfoPanel;setInfo(Ljava/util/List;Lnet/minecraft/resources/ResourceLocation;Lnet/neoforged/neoforge/common/util/Size2i;)V"
      ),
      index = 0
   )
   private List<String> tei$noChildMods(List<String> lines) {
      if (lines.isEmpty()) {
         return lines;
      } else {
         boolean tei = lines.contains(FMLTranslations.parseMessage("fml.menu.mods.info.idstate", new Object[]{"tei", "LOADED"}));

         if (!tei) {
            return lines;
         } else {
            String prefix = FMLTranslations.parseMessage("fml.menu.mods.info.childmods", new Object[]{"\u0000"});
            String head = prefix.substring(0, Math.max(0, prefix.indexOf(0)));
            List<String> out = new ArrayList<>(lines);
            out.removeIf(l -> l != null && !head.isEmpty() && l.startsWith(head));
            return out;
         }
      }
   }
}
