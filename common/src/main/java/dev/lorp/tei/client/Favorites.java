package dev.lorp.tei.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Services;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

public final class Favorites {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final List<Favorites.Entry> ENTRIES = new ArrayList<>();
   private static final Map<Favorites.Entry, JsonObject> RAW = new IdentityHashMap<>();
   private static final List<JsonElement> UNDECODED = new ArrayList<>();
   private static Provider registries;
   private static boolean readOnly;
   private static int version;

   private Favorites() {
   }

   private static Path file() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("favorites.json");
   }

   public static int version() {
      return version;
   }

   public static List<Favorites.Entry> entries() {
      return Collections.unmodifiableList(ENTRIES);
   }

   public static void reset() {
      // save() is a no-op until ensureLoaded() runs again, so dropping the decoded stacks cannot touch the file.
      registries = null;
      version++;
      ENTRIES.clear();
      RAW.clear();
      UNDECODED.clear();
   }

   public static void ensureLoaded(Provider provider) {
      if (provider != registries) {
         registries = provider;
         version++;
         ENTRIES.clear();
         RAW.clear();
         UNDECODED.clear();
         readOnly = false;
         Path f = file();
         if (Files.exists(f)) {
            JsonArray arr;
            try {
               arr = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonArray();
            } catch (Exception var11) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Could not read favorites from {}", f, var11);
               readOnly = !ConfigIO.backupCorrupt(f);
               return;
            }

            RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, provider);

            for (JsonElement e : arr) {
               try {
                  JsonObject o = e.getAsJsonObject();
                  ItemStack stack = ItemStack.CODEC.parse(ops, o.get("stack")).result().orElse(ItemStack.EMPTY);
                  if (stack.isEmpty()) {
                     UNDECODED.add(e);
                  } else {
                     ResourceLocation recipe = o.has("recipe") ? ResourceLocation.tryParse(o.get("recipe").getAsString()) : null;
                     boolean display = o.has("display") && o.get("display").getAsBoolean();
                     Favorites.Entry entry = new Favorites.Entry(stack, recipe, display);
                     ENTRIES.add(entry);
                     RAW.put(entry, o);
                  }
               } catch (Exception var12) {
                  UNDECODED.add(e);
               }
            }
         }
      }
   }

   public static boolean contains(Favorites.Entry entry) {
      for (int i = 0, n = ENTRIES.size(); i < n; i++) {
         if (ENTRIES.get(i).same(entry)) {
            return true;
         }
      }

      return false;
   }

   public static void toggle(Favorites.Entry entry) {
      if (!ENTRIES.removeIf(e -> e.same(entry))) {
         Favorites.Entry added = new Favorites.Entry(entry.stack.copyWithCount(1), entry.recipe, entry.display);
         if (TeiConfig.BOOKMARK_ADD_POSITION.get() == TeiConfig.BookmarkPosition.FRONT) {
            ENTRIES.addFirst(added);
         } else {
            ENTRIES.add(added);
         }
      }

      save();
   }

   public static void insert(Favorites.Entry entry, int index) {
      Favorites.Entry existing = ENTRIES.stream().filter(e -> e.same(entry)).findFirst().orElse(null);
      ENTRIES.removeIf(e -> e.same(entry));
      Favorites.Entry added = new Favorites.Entry(entry.stack.copyWithCount(1), entry.recipe, entry.display);
      if (existing != null && existing.display == added.display && RAW.containsKey(existing)) {
         RAW.put(added, RAW.get(existing));
      }

      ENTRIES.add(Math.max(0, Math.min(ENTRIES.size(), index)), added);
      save();
   }

   public static void move(Favorites.Entry entry, int index) {
      insert(entry, index);
   }

   public static void clear() {
      // "Unpin all" is one click: keep the previous list as favorites.json.cleared.bak so it can be restored by hand.
      try {
         Path f = file();
         if (Files.isRegularFile(f)) {
            Files.copy(f, f.resolveSibling(f.getFileName() + ".cleared.bak"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (Exception var1) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not back up favorites before clearing", var1);
      }

      ENTRIES.clear();
      UNDECODED.clear();
      save();
   }

   public static void remove(Favorites.Entry entry) {
      ENTRIES.removeIf(e -> e.same(entry));
      save();
   }

   private static void save() {
      version++;
      Set<Favorites.Entry> live = Collections.newSetFromMap(new IdentityHashMap<>());
      live.addAll(ENTRIES);
      RAW.keySet().retainAll(live);
      if (registries != null && !readOnly) {
         try {
            RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
            JsonArray arr = new JsonArray();

            for (Favorites.Entry e : ENTRIES) {
               JsonObject o = new JsonObject();
               JsonElement stack = null;

               try {
                  stack = (JsonElement)ItemStack.CODEC.encodeStart(ops, e.stack).result().orElse(null);
               } catch (Exception var8) {
               }

               if (stack == null) {
                  JsonObject raw = RAW.get(e);
                  if (raw != null) {
                     arr.add(raw);
                  } else {
                     TrulyEnoughItems.LOGGER.warn("[TEI] Could not save favorite {}", e.stack);
                  }
               } else {
                  o.add("stack", stack);
                  if (e.recipe != null) {
                     o.addProperty("recipe", e.recipe.toString());
                  }

                  if (e.display) {
                     o.addProperty("display", true);
                  }

                  arr.add(o);
               }
            }

            for (JsonElement raw : UNDECODED) {
               arr.add(raw);
            }

            ConfigIO.writeAtomic(file(), GSON.toJson(arr));
         } catch (Exception var9) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not save favorites", var9);
         }
      }
   }

   /**
    * Time / weather / game mode entries (like REI's TimeFavoriteEntry): an icon item carrying the command in its custom
    * data, so they are saved, compared and moved like any other favorite.
    */
   public static final List<String> SPECIAL_ACTIONS = List.of(
      "time:day", "time:noon", "time:night", "time:midnight",
      "weather:clear", "weather:rain", "weather:thunder",
      "gamemode:survival", "gamemode:creative", "gamemode:adventure", "gamemode:spectator"
   );
   private static final String ACTION_KEY = "tei_action";

   public static ItemStack special(String action) {
      ItemStack stack = new ItemStack(switch (action) {
         case "time:day" -> Items.SUNFLOWER;
         case "time:noon" -> Items.CLOCK;
         case "time:night" -> Items.RED_BED;
         case "time:midnight" -> Items.BLACK_BED;
         case "weather:clear" -> Items.LIGHT_BLUE_STAINED_GLASS;
         case "weather:rain" -> Items.WATER_BUCKET;
         case "weather:thunder" -> Items.LIGHTNING_ROD;
         case "gamemode:survival" -> Items.IRON_SWORD;
         case "gamemode:creative" -> Items.GRASS_BLOCK;
         case "gamemode:adventure" -> Items.MAP;
         default -> Items.ENDER_EYE;
      });
      CompoundTag tag = new CompoundTag();
      tag.putString(ACTION_KEY, action);
      stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
      stack.set(DataComponents.ITEM_NAME, specialName(action));
      return stack;
   }

   public static Component specialName(String action) {
      return Component.translatable("tei.favorites.special." + action.replace(':', '.'));
   }

   /** The action of a time/weather/game mode entry, or null for an ordinary stack. */
   @Nullable
   public static String actionOf(ItemStack stack) {
      CustomData data = stack.get(DataComponents.CUSTOM_DATA);
      if (data == null) {
         return null;
      }

      CompoundTag tag = data.getUnsafe();
      return tag.contains(ACTION_KEY, 8) ? tag.getString(ACTION_KEY) : null;
   }

   /** For tooltips; running goes through Cheats' configurable command templates. */
   public static String commandOf(String action) {
      String[] p = action.split(":", 2);
      return switch (p[0]) {
         case "time" -> "time set " + p[1];
         case "weather" -> "weather " + p[1];
         default -> "gamemode " + p[1];
      };
   }

   public static boolean canRunSpecial() {
      net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
      return player != null && player.hasPermissions(2) && Cheats.isCheatMode();
   }

   public static boolean runSpecial(String action) {
      net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
      if (player == null || !canRunSpecial()) {
         return false;
      }

      String[] p = action.split(":", 2);
      return switch (p[0]) {
         case "time" -> Cheats.runTimeCommand(p[1]);
         case "weather" -> Cheats.runWeatherCommand(p[1]);
         default -> Cheats.runGamemodeCommand(p[1]);
      };
   }

   public static record Entry(ItemStack stack, @Nullable ResourceLocation recipe, boolean display) {
      public Entry(ItemStack stack, @Nullable ResourceLocation recipe) {
         this(stack, recipe, false);
      }

      boolean same(Favorites.Entry o) {
         return this.stack.getItem() == o.stack.getItem() && Objects.equals(this.recipe, o.recipe) && dev.lorp.tei.core.StackIdentity.same(this.stack, o.stack);
      }
   }
}
