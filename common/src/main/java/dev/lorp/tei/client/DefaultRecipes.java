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
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.core.TreeKey;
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
   /** Keyed by {@link TreeKey}: an Item, or a Fluid (saved as "fluid@id"). */
   private static final Map<Object, ResourceLocation> DEFAULTS = new LinkedHashMap<>();
   private static final Map<String, String> UNKNOWN = new LinkedHashMap<>();
   private static boolean loaded;
   private static boolean readOnly;
   private static final Map<TeiDisplay, Object[]> OUTPUTS = new MapMaker().weakKeys().makeMap();
   /** Saved for a key whose pack default the player switched off: the player's choice wins over the pack's. */
   private static final ResourceLocation NONE = ResourceLocation.fromNamespaceAndPath("tei", "none");
   /** Defaults shipped by resource packs ({@link PackData}), baked against one index. */
   private static Map<Object, ResourceLocation> packDefaults = Map.of();
   private static RecipeIndex packIndex;
   private static int packVersion = -1;

   private DefaultRecipes() {
   }

   private static Path file() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("defaults.json");
   }

   public static ResourceLocation get(@org.jetbrains.annotations.Nullable Object key) {
      if (key == null) {
         return null;
      }

      load();
      ResourceLocation user = DEFAULTS.get(key);
      if (user != null) {
         return NONE.equals(user) ? null : user;
      } else {
         return pack().get(key);
      }
   }

   /** What a resource pack makes the default for {@code key}, ignoring the player's choices. */
   @org.jetbrains.annotations.Nullable
   public static ResourceLocation packDefault(Object key) {
      return key == null ? null : pack().get(key);
   }

   private static synchronized Map<Object, ResourceLocation> pack() {
      RecipeIndex index = IndexManager.get();
      int v = PackData.version();
      if (index == packIndex && v == packVersion) {
         return packDefaults;
      }

      Map<Object, ResourceLocation> out = new java.util.HashMap<>();
      if (!PackData.defaultRecipes().isEmpty() || !PackData.defaultResolutions().isEmpty()) {
         for (ResourceLocation id : PackData.defaultRecipes()) {
            TeiDisplay d = index.byRecipeId(id);
            if (d != null) {
               for (Object k : outputs(d)) {
                  out.put(k, id);
               }
            }
         }

         PackData.defaultResolutions().forEach((id, stacks) -> {
            if (index.byRecipeId(id) != null) {
               for (JsonElement el : stacks) {
                  for (Object k : PackData.keys(el)) {
                     out.put(k, id);
                  }
               }
            }
         });
      }

      packIndex = index;
      packVersion = v;
      packDefaults = out;
      return out;
   }

   /** Sets the player's default for {@code key}; when the pack already says the same, the player entry is dropped. */
   private static void setUser(Object key, @org.jetbrains.annotations.Nullable ResourceLocation recipe) {
      ResourceLocation packed = pack().get(key);
      if (recipe == null) {
         if (packed != null) {
            DEFAULTS.put(key, NONE);
         } else {
            DEFAULTS.remove(key);
         }
      } else if (recipe.equals(packed)) {
         DEFAULTS.remove(key);
      } else {
         DEFAULTS.put(key, recipe);
      }
   }

   public static ResourceLocation get(ItemStack stack) {
      return get(TreeKey.of(stack));
   }

   public static Map<Object, ResourceLocation> all() {
      load();
      return DEFAULTS;
   }

   private static Set<Object> outputs(TeiDisplay d) {
      List<TeiSlot> slots = d.slots();
      Object[] c = OUTPUTS.get(d);
      if (c != null && c[0] == slots) {
         return (Set<Object>)c[1];
      }

      Set<Object> out = new LinkedHashSet<>();

      for (TeiSlot s : slots) {
         if (s.role() == TeiSlot.Role.OUTPUT) {
            for (ItemStack st : s.stacks()) {
               Object k = TreeKey.of(st);
               if (k != null) {
                  out.add(k);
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
         Set<Object> outs = outputs(d);
         int hits = 0;

         for (Object i : outs) {
            if (d.id().equals(get(i))) {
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

   public static boolean isDefaultFor(TeiDisplay d, Object key) {
      return d.id() != null && key != null && d.id().equals(get(key));
   }

   public static void toggle(TeiDisplay d) {
      load();
      if (d.id() != null) {
         if (status(d) == DefaultRecipes.Status.FULL) {
            for (Object i : outputs(d)) {
               if (d.id().equals(get(i))) {
                  setUser(i, null);
               }
            }
         } else {
            for (Object i : outputs(d)) {
               setUser(i, d.id());
            }
         }

         save();
         IndexManager.get().tree().invalidate();
      }
   }

   public static void toggleStack(TeiDisplay recipe, @org.jetbrains.annotations.Nullable Object forItem) {
      load();
      if (recipe.id() != null && forItem != null) {
         setUser(forItem, recipe.id().equals(get(forItem)) ? null : recipe.id());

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
                  Object key = TreeKey.parse(e.getKey());
                  ResourceLocation recipe = ResourceLocation.tryParse(e.getValue().getAsString());
                  if (recipe != null) {
                     if (key != null) {
                        DEFAULTS.put(key, recipe);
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
            DEFAULTS.forEach((key, recipe) -> o.addProperty(TreeKey.save(key), recipe.toString()));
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
