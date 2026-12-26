package dev.lorp.tei.plugin.multiblock;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lorp.tei.TrulyEnoughItems;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;

public final class MultiblockData {
   private static volatile Map<ResourceLocation, String> files = Map.of();

   private MultiblockData() {
   }

   public static void receive(Map<ResourceLocation, String> received) {
      files = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(received));
   }

   static void apply(Map<ResourceLocation, List<MultiblockShape>> found) {
      for (Entry<ResourceLocation, String> e : files.entrySet()) {
         ResourceLocation id = e.getKey();
         try {
            JsonObject o = JsonParser.parseString(e.getValue()).getAsJsonObject();
            if (GsonHelper.getAsBoolean(o, "hide", false)) {
               found.remove(id);
            } else if (!o.has("pattern") && !o.has("sparse_pattern") && !o.has("variants")) {
               restyle(id, o, found);
            } else {
               found.put(id, MultiblockFormat.shapes(id, o, null, ItemStack.EMPTY));
            }
         } catch (RuntimeException ex) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Multiblock {} skipped: {}", id, ex.getMessage() == null ? ex.toString() : ex.getMessage());
         }
      }
   }

   private static void restyle(ResourceLocation id, JsonObject o, Map<ResourceLocation, List<MultiblockShape>> found) {
      List<MultiblockShape> old = found.get(id);
      if (old == null) {
         return;
      }

      List<MultiblockShape> out = new ArrayList<>();
      for (MultiblockShape s : old) {
         out.add(
            new MultiblockShape(
               s.id(),
               o.has("title") ? dev.lorp.tei.api.TeiMenus.text(o.get("title")) : s.title(),
               o.has("controller") ? dev.lorp.tei.api.TeiMenus.stacks(o.get("controller")).stream().findFirst().orElse(s.controller()) : s.controller(),
               s.cells(),
               s.label(),
               o.has("text") ? MultiblockFormat.texts(o.get("text")) : s.description(),
               o.has("view") ? MultiblockFormat.view(o) : s.view(),
               s.alternative()
            )
         );
      }

      found.put(id, out);
   }
}
