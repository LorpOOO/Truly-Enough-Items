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
import java.util.List;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

public final class History {
   private static final int LIMIT = 108;
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final List<ItemStack> LOOKUP = new ArrayList<>();
   private static final List<ItemStack> CRAFT = new ArrayList<>();
   private static int version;
   private static Provider registries;
   private static final long SAVE_INTERVAL_MS = 5000L;
   private static boolean dirty;
   private static boolean readOnly;
   private static long lastSave;

   private History() {
   }

   private static Path file() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("history.json");
   }

   public static int version() {
      if (dirty && System.currentTimeMillis() - lastSave >= SAVE_INTERVAL_MS) {
         flush();
      }

      return version;
   }

   public static void addLookup(ItemStack stack) {
      add(LOOKUP, stack);
   }

   public static void addCraft(ItemStack stack) {
      add(CRAFT, stack);
   }

   private static void add(List<ItemStack> list, ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         list.removeIf(s -> dev.lorp.tei.core.StackIdentity.same(s, stack));
         list.addFirst(stack.copyWithCount(1));

         while (list.size() > LIMIT) {
            list.removeLast();
         }

         version++;
         save();
      }
   }

   public static List<ItemStack> lookups() {
      return Collections.unmodifiableList(LOOKUP);
   }

   public static List<ItemStack> crafts() {
      return Collections.unmodifiableList(CRAFT);
   }

   public static void remove(ItemStack stack) {
      if (LOOKUP.removeIf(s -> dev.lorp.tei.core.StackIdentity.same(s, stack)) | CRAFT.removeIf(s -> dev.lorp.tei.core.StackIdentity.same(s, stack))) {
         version++;
         save();
      }
   }

   public static void clear() {
      flush();
      registries = null;
      LOOKUP.clear();
      CRAFT.clear();
      version++;
   }

   public static void ensureLoaded(Provider provider) {
      if (provider != registries) {
         flush();
         registries = provider;
         readOnly = false;
         LOOKUP.clear();
         CRAFT.clear();
         version++;
         Path f = file();
         if (Files.exists(f)) {
            try {
               JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
               RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, provider);
               read(o.getAsJsonArray("lookups"), LOOKUP, ops);
               read(o.getAsJsonArray("crafts"), CRAFT, ops);
            } catch (Exception e) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Could not read {}: {}", f, e.toString());
               readOnly = !ConfigIO.backupCorrupt(f);
            }
         }
      }
   }

   private static void read(JsonArray arr, List<ItemStack> into, RegistryOps<JsonElement> ops) {
      if (arr != null) {
         for (JsonElement e : arr) {
            try {
               ItemStack.CODEC.parse(ops, e).result().filter(s -> !s.isEmpty()).ifPresent(into::add);
            } catch (Exception ignored) {
            }

            if (into.size() >= LIMIT) {
               break;
            }
         }
      }
   }

   private static void save() {
      dirty = true;
      if (System.currentTimeMillis() - lastSave >= SAVE_INTERVAL_MS) {
         flush();
      }
   }

   public static void flush() {
      if (dirty && registries != null && !readOnly) {
         dirty = false;
         lastSave = System.currentTimeMillis();

         try {
            RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
            JsonObject o = new JsonObject();
            o.add("lookups", write(LOOKUP, ops));
            o.add("crafts", write(CRAFT, ops));
            ConfigIO.writeAtomic(file(), GSON.toJson(o));
         } catch (Exception e) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not save history: {}", e.toString());
         }
      }
   }

   private static JsonArray write(List<ItemStack> list, RegistryOps<JsonElement> ops) {
      JsonArray arr = new JsonArray();

      for (ItemStack s : list) {
         try {
            ItemStack.CODEC.encodeStart(ops, s).result().ifPresent(arr::add);
         } catch (Exception ignored) {
         }
      }

      return arr;
   }
}
