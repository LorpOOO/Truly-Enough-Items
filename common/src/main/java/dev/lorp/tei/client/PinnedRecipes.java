package dev.lorp.tei.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Services;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

public final class PinnedRecipes {
   private static final List<PinnedRecipes.Pin> PINS = new ArrayList<>();
   private static boolean loaded;
   private static boolean readOnly;

   private PinnedRecipes() {
   }

   private static Path file() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("pinned.json");
   }

   public static List<PinnedRecipes.Pin> pins() {
      load();
      return PINS;
   }

   public static void add(ResourceLocation recipe, int x, int y) {
      load();
      PINS.removeIf(p -> p.recipe.equals(recipe));
      PINS.add(new PinnedRecipes.Pin(recipe, x, y));
      save();
   }

   public static void reset() {
      PINS.clear();
      loaded = false;
      readOnly = false;
   }

   public static void clear() {
      load();
      if (!PINS.isEmpty() && !readOnly) {
         Favorites.backupBeforeClear(file());
      }

      PINS.clear();
      save();
   }

   public static void remove(PinnedRecipes.Pin pin) {
      PINS.remove(pin);
      save();
   }

   public static void raise(PinnedRecipes.Pin pin) {
      if (PINS.remove(pin)) {
         PINS.add(pin);
      }
   }

   private static void load() {
      if (!loaded) {
         loaded = true;

         try {
            if (!Files.exists(file())) {
               return;
            }

            for (JsonElement e : JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonArray()) {
               JsonObject o = e.getAsJsonObject();
               ResourceLocation id = ResourceLocation.tryParse(o.get("recipe").getAsString());
               if (id != null) {
                  PINS.add(new PinnedRecipes.Pin(id, o.get("x").getAsInt(), o.get("y").getAsInt()));
               }
            }
         } catch (Exception var5) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not read pinned recipes", var5);
            readOnly = !ConfigIO.backupCorrupt(file());
         }
      }
   }

   public static void save() {
      if (!readOnly) {
         try {
            JsonArray arr = new JsonArray();

            for (PinnedRecipes.Pin p : PINS) {
               JsonObject o = new JsonObject();
               o.addProperty("recipe", p.recipe.toString());
               o.addProperty("x", p.x);
               o.addProperty("y", p.y);
               arr.add(o);
            }

            ConfigIO.writeAtomic(file(), new GsonBuilder().setPrettyPrinting().create().toJson(arr));
         } catch (Exception var4) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not save pinned recipes", var4);
         }
      }
   }

   public static final class Pin {
      public final ResourceLocation recipe;
      public int x;
      public int y;

      Pin(ResourceLocation recipe, int x, int y) {
         this.recipe = recipe;
         this.x = x;
         this.y = y;
      }
   }
}
