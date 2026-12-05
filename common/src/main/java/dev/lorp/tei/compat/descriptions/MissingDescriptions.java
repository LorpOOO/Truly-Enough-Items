package dev.lorp.tei.compat.descriptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;

public final class MissingDescriptions {
   private MissingDescriptions() {
   }

   public static int run() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return 0;
      } else {
         Map<String, List<ResourceLocation>> byMod = new TreeMap<>();

         for (MobEffect effect : BuiltInRegistries.MOB_EFFECT) {
            ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
            if (id != null) {
               byMod.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(id);
            }
         }

         Language lang = Language.getInstance();
         List<String> lines = new ArrayList<>();

         for (Entry<String, List<ResourceLocation>> e : byMod.entrySet()) {
            List<ResourceLocation> missing = e.getValue()
               .stream()
               .filter(idx -> !lang.has("effect." + idx.getNamespace() + "." + idx.getPath() + ".description"))
               .toList();
            if (!missing.isEmpty()) {
               if (missing.size() == e.getValue().size()) {
                  lines.add(e.getKey() + ": all " + missing.size() + " effect(s)");
               } else {
                  lines.add(
                     e.getKey()
                        + ": "
                        + missing.size()
                        + "/"
                        + e.getValue().size()
                        + " missing descriptions - "
                        + missing.stream().<CharSequence>map(ResourceLocation::toString).collect(Collectors.joining(", "))
                  );
               }
            }
         }

         if (lines.isEmpty()) {
            player.displayClientMessage(Component.literal("[TEI] Every registered effect has a description"), false);
            return 1;
         } else {
            player.displayClientMessage(Component.literal("[TEI] " + lines.size() + " mods missing effect descriptions"), false);

            for (String l : lines) {
               player.displayClientMessage(Component.literal("[TEI] " + l), false);
            }

            return 1;
         }
      }
   }
}
