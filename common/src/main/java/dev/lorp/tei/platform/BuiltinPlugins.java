package dev.lorp.tei.platform;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class BuiltinPlugins {
   private static final List<String> TEI = List.of(
      "dev.lorp.tei.plugin.vanilla.VanillaPlugin",
      "dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin",
      "dev.lorp.tei.plugin.vanilla.FluidListPlugin",
      "dev.lorp.tei.plugin.vanilla.VillagerTradesPlugin",
      "dev.lorp.tei.plugin.effect.EffectPlugin",
      "dev.lorp.tei.plugin.multiblock.MultiblockPlugin",
      "dev.lorp.tei.plugin.structure.StructurePlugin",
      "dev.lorp.tei.plugin.worldgen.OreGenPlugin",
      "dev.lorp.tei.plugin.generic.GenericRecipePlugin",
      "dev.lorp.tei.plugin.data.DataMenuPlugin",
      "dev.lorp.tei.plugin.external.ExternalViewerPlugin",
      "dev.lorp.tei.compat.ftbquests.FtbQuestsPlugin"
   );
   private static final List<String> JEI = List.of("dev.lorp.tei.compat.ae2.integration.modules.jei.JEIPlugin");
   private static final String REPLACED_AE2 = "tamaized.ae2jeiintegration.";
   private static final List<String> EMI = List.of("dev.lorp.tei.lootview.display.LootRecipePlugin");

   private BuiltinPlugins() {
   }

   public static List<Platform.PluginCandidate> with(Platform.PluginKind kind, List<Platform.PluginCandidate> found) {
      List<String> builtin = switch (kind) {
         case TEI -> TEI;
         case JEI -> JEI;
         case EMI -> EMI;
      };
      Set<String> seen = new LinkedHashSet<>();
      List<Platform.PluginCandidate> out = new ArrayList<>();

      for (Platform.PluginCandidate c : found) {
         if (!c.className().startsWith(REPLACED_AE2) && seen.add(c.className())) {
            out.add(c);
         }
      }

      for (String name : builtin) {
         if (!seen.contains(name) && BuiltinPlugins.class.getClassLoader().getResource(name.replace('.', '/') + ".class") != null) {
            seen.add(name);
            out.add(new Platform.PluginCandidate(name, "tei"));
         }
      }

      return out;
   }
}
