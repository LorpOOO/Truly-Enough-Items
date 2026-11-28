package dev.lorp.tei.client;

import com.google.common.collect.MapMaker;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.platform.Services;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class DefaultRecipes {
   private static final Map<Item, ResourceLocation> DEFAULTS = new LinkedHashMap<>();
   private static final Map<String, String> UNKNOWN = new LinkedHashMap<>();
   private static boolean loaded;
   private static boolean readOnly;
   private static final Map<TeiDisplay, Object[]> OUTPUTS = new MapMaker().weakKeys().makeMap();

   private DefaultRecipes() {
   }

   private static Path file() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("defaults.json");
   }

   public static ResourceLocation get(Item item) {
      load();
      return DEFAULTS.get(item);
   }

   public static Map<Item, ResourceLocation> all() {
      load();
      return DEFAULTS;
   }

   private static Set<Item> outputs(TeiDisplay d) {
      List<TeiSlot> slots = d.slots();
      Object[] c = OUTPUTS.get(d);
      if (c != null && c[0] == slots) {
         return (Set<Item>)c[1];
      }

      Set<Item> out = new LinkedHashSet<>();

      for (TeiSlot s : slots) {
         if (s.role() == TeiSlot.Role.OUTPUT) {
            for (ItemStack st : s.stacks()) {
               if (!st.isEmpty()) {
                  out.add(st.getItem());
               }
            }
         }
      }

      OUTPUTS.put(d, new Object[]{slots, out});
      return out;
   }

   private static boolean hasOutput(TeiDisplay d) {
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.OUTPUT) {
            for (ItemStack st : s.stacks()) {
               if (!st.isEmpty()) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   public static boolean supports(TeiDisplay d) {
      return d.category().id().getPath().contains("world_interaction") ? false : d.id() != null && d.usableForRecipeTree() && hasOutput(d);
   }

   public static DefaultRecipes.Status status(TeiDisplay d) {
      load();
      if (d.id() == null) {
         return DefaultRecipes.Status.EMPTY;
      } else {
         Set<Item> outs = outputs(d);
         int hits = 0;

         for (Item i : outs) {
            if (d.id().equals(DEFAULTS.get(i))) {
               hits++;
            }
         }

         if (hits == 0) {
            return DefaultRecipes.Status.EMPTY;
         } else {
            return hits == outs.size() ? DefaultRecipes.Status.FULL : DefaultRecipes.Status.PARTIAL;
         }
      }
   }

   public static boolean isDefaultFor(TeiDisplay d, Item item) {
      return d.id() != null && d.id().equals(get(item));
   }

   public static void toggle(TeiDisplay d) {
      load();
      if (d.id() != null) {
         if (status(d) == DefaultRecipes.Status.FULL) {
            for (Item i : outputs(d)) {
               DEFAULTS.remove(i, d.id());
            }
         } else {
            for (Item i : outputs(d)) {
               DEFAULTS.put(i, d.id());
            }
         }

         save();
         IndexManager.get().tree().invalidate();
      }
   }

   public static void toggleStack(TeiDisplay recipe, Item forItem) {
      load();
      if (recipe.id() != null) {
         if (recipe.id().equals(DEFAULTS.get(forItem))) {
            DEFAULTS.remove(forItem);
         } else {
            DEFAULTS.put(forItem, recipe.id());
         }

         save();
         IndexManager.get().tree().invalidate();
      }
   }

   private static void load() {
      if (!loaded) {
         loaded = true;
         Path f = file();
         if (Files.exists(f)) {
            try {
               JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();

               for (Entry<String, JsonElement> e : o.entrySet()) {
                  ResourceLocation itemId = ResourceLocation.tryParse(e.getKey());
                  ResourceLocation recipe = ResourceLocation.tryParse(e.getValue().getAsString());
                  if (itemId != null && recipe != null) {
                     Optional<Item> item = BuiltInRegistries.ITEM.getOptional(itemId);
                     if (item.isPresent()) {
                        DEFAULTS.put(item.get(), recipe);
                     } else {
                        UNKNOWN.put(e.getKey(), recipe.toString());
                     }
                  }
               }
            } catch (Exception var7) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Could not read default recipes", var7);
               readOnly = !ConfigIO.backupCorrupt(f);
            }
         }
      }
   }

   private static void save() {
      if (!readOnly) {
         try {
            JsonObject o = new JsonObject();
            UNKNOWN.forEach(o::addProperty);
            DEFAULTS.forEach((item, recipe) -> o.addProperty(BuiltInRegistries.ITEM.getKey(item).toString(), recipe.toString()));
            ConfigIO.writeAtomic(file(), new GsonBuilder().setPrettyPrinting().create().toJson(o));
         } catch (Exception var1) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not save default recipes", var1);
         }
      }
   }

   public static enum Status {
      EMPTY,
      PARTIAL,
      FULL;
   }
}
