package dev.lorp.tei.client;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.core.IdLists;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

public final class Biomes {
   private static final ResourceLocation MISSING = TrulyEnoughItems.id("textures/gui/biome/missing.png");
   private static final Map<ResourceLocation, ResourceLocation> ICONS = new ConcurrentHashMap<>();

   private Biomes() {
   }

   public static void clearIcons() {
      ICONS.clear();
   }

   public record Tag(TagKey<Biome> key, List<ResourceLocation> biomes) {
   }

   public static List<Biomes.Tag> tags(Registry<Biome> registry) {
      TagKey<Biome> hiddenTag = TagKey.create(Registries.BIOME, TeiTags.HIDDEN_FROM_RECIPE_VIEWERS);
      List<ResourceLocation> hidden = registry.getTag(hiddenTag).map(Biomes::ids).orElse(List.of());
      List<Biomes.Tag> out = new ArrayList<>();
      registry.getTags().forEach(e -> {
         List<ResourceLocation> biomes = ids(e.getSecond());
         if (!hidden.containsAll(biomes) && !TeiTags.excluded(e.getFirst())) {
            out.add(new Biomes.Tag(e.getFirst(), biomes));
         }
      });
      out.sort(Comparator.comparing(t -> t.key().location().toString()));
      return out;
   }

   private static List<ResourceLocation> ids(HolderSet<Biome> set) {
      return IdLists.share(set.stream().flatMap(h -> h.unwrapKey().stream()).map(ResourceKey::location).distinct().toList());
   }

   public static Component name(ResourceLocation id) {
      return Component.translatableWithFallback(id.toLanguageKey("biome"), pretty(id.getPath()));
   }

   public static String pretty(String path) {
      StringBuilder sb = new StringBuilder();

      for (String p : path.substring(path.lastIndexOf('/') + 1).split("_")) {
         if (!p.isEmpty()) {
            sb.append(sb.isEmpty() ? "" : " ").append(p.substring(0, 1).toUpperCase(Locale.ROOT)).append(p.substring(1));
         }
      }

      return sb.toString();
   }

   public static List<Component> tooltip(ResourceLocation id) {
      List<Component> lines = new ArrayList<>();
      lines.add(name(id));
      if (Minecraft.getInstance().options.advancedItemTooltips) {
         lines.add(Component.literal(id.toString()).withStyle(ChatFormatting.DARK_GRAY));
      }

      lines.add(Component.literal(Services.PLATFORM.modName(id.getNamespace()).orElse(id.getNamespace())).withStyle(ChatFormatting.BLUE));
      return lines;
   }

   public static void renderIcon(GuiGraphics g, ResourceLocation biome, int x, int y) {
      g.blit(icon(biome), x, y, 0.0F, 0.0F, 16, 16, 16, 16);
   }

   private static ResourceLocation icon(ResourceLocation biome) {
      return ICONS.computeIfAbsent(biome, b -> {
         ResourceManager rm = Minecraft.getInstance().getResourceManager();

         for (ResourceLocation c : List.of(
            TrulyEnoughItems.id("textures/gui/biome/" + b.getNamespace() + "/" + b.getPath() + ".png"),
            ResourceLocation.fromNamespaceAndPath(b.getNamespace(), "textures/biome/" + b.getPath() + ".png")
         )) {
            if (rm.getResource(c).isPresent()) {
               return c;
            }
         }

         return MISSING;
      });
   }
}
