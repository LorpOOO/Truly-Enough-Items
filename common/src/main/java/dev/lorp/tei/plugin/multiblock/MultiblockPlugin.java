package dev.lorp.tei.plugin.multiblock;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.client.TeiConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@TeiPlugin
public final class MultiblockPlugin implements ITeiPlugin {
   public static final TeiCategory CATEGORY = new TeiCategory(
      TrulyEnoughItems.id("multiblocks"), Component.translatable("tei.category.tei.multiblocks"), new ItemStack(Items.IRON_BLOCK), 196, 176, List.of(), 150
   );

   private static volatile Map<ResourceLocation, Component> known = Map.of();

   public static Map<ResourceLocation, Component> known() {
      return known;
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("multiblocks");
   }

   @Override
   public void register(TeiRegistry r) {
      Map<ResourceLocation, List<MultiblockShape>> found = new LinkedHashMap<>();
      ModernIndustrialization.collect(r.registryAccess(), found);
      int machines = found.size();
      Map<ResourceLocation, List<MultiblockShape>> books = new LinkedHashMap<>();
      try {
         PatchouliMultiblocks.collect(books);
      } catch (RuntimeException | LinkageError e) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read Patchouli multiblocks", e);
      }

      books.values().forEach(variants -> variants.removeIf(s -> !s.isMultiblock()));
      books.values().removeIf(List::isEmpty);
      books.forEach(found::putIfAbsent);
      MultiblockData.apply(found);
      found.values().removeIf(List::isEmpty);
      Map<ResourceLocation, Component> names = new LinkedHashMap<>();
      found.forEach((id, variants) -> names.put(id, variants.getFirst().title()));
      known = Collections.unmodifiableMap(names);
      found.keySet().removeIf(TeiConfig::isMultiblockHidden);
      if (found.isEmpty()) {
         return;
      }

      TeiCategory category = category();
      r.addCategory(category);
      List<MultiblockDisplay> displays = new ArrayList<>();
      found.values().forEach(variants -> displays.add(new MultiblockDisplay(variants, category)));
      r.addDisplays(displays);
      TrulyEnoughItems.LOGGER.info(
         "[TEI] {} multiblocks ({} from Modern Industrialization, {} from Patchouli books)", found.size(), machines, books.size()
      );
   }

   private static TeiCategory category() {
      ItemStack wrench = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("modern_industrialization", "wrench")));
      return wrench.isEmpty()
         ? CATEGORY
         : new TeiCategory(CATEGORY.id(), CATEGORY.title(), wrench, CATEGORY.width(), CATEGORY.height(), List.of(), CATEGORY.order());
   }

   @Override
   public void clear() {
      known = Map.of();
      MultiblockScene.releaseAll();
   }

   @Override
   public void releaseDisplays() {
      MultiblockScene.releaseAll();
   }
}
