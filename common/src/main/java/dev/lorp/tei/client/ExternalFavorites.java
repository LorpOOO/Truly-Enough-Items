package dev.lorp.tei.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.emi.emi.registry.EmiIngredientSerializers;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Services;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.FileUtil;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

final class ExternalFavorites {
   private ExternalFavorites() {
   }

   private static Path markerFile() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("imported_favorites.json");
   }

   static List<Favorites.Entry> collect(Provider provider) {
      List<Favorites.Entry> out = new ArrayList<>();
      JsonObject marker = readMarker();
      boolean changed = false;
      RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, provider);
      Path emi = Services.PLATFORM.gameDir().resolve("emi.json");
      if (fresh(marker, emi)) {
         out.addAll(emi(emi));
         stamp(marker, emi);
         changed = true;
      }

      for (Path jei : jeiFiles()) {
         if (fresh(marker, jei)) {
            out.addAll(jei(jei, ops));
            stamp(marker, jei);
            changed = true;
         }
      }

      if (changed) {
         try {
            ConfigIO.writeAtomic(markerFile(), new GsonBuilder().setPrettyPrinting().create().toJson(marker));
         } catch (Exception e) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not save {}", markerFile().getFileName(), e);
         }
      }

      return out;
   }

   private static JsonObject readMarker() {
      try {
         Path f = markerFile();
         if (Files.isRegularFile(f)) {
            return JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
         }
      } catch (Exception ignored) {
      }

      return new JsonObject();
   }

   private static boolean fresh(JsonObject marker, Path f) {
      try {
         if (!Files.isRegularFile(f)) {
            return false;
         } else {
            String key = f.toAbsolutePath().normalize().toString();
            return !marker.has(key) || marker.get(key).getAsLong() < Files.getLastModifiedTime(f).toMillis();
         }
      } catch (Exception e) {
         return false;
      }
   }

   private static void stamp(JsonObject marker, Path f) {
      try {
         marker.addProperty(f.toAbsolutePath().normalize().toString(), Files.getLastModifiedTime(f).toMillis());
      } catch (Exception ignored) {
      }
   }

   private static List<Favorites.Entry> emi(Path f) {
      List<Favorites.Entry> out = new ArrayList<>();
      try {
         JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
         if (!o.has("favorites") || !o.get("favorites").isJsonArray()) {
            return out;
         }

         if (EmiIngredientSerializers.BY_TYPE.isEmpty()) {
            EmiIngredientSerializers.clear();
         }

         for (JsonElement e : o.getAsJsonArray("favorites")) {
            try {
               if (e.isJsonObject() && e.getAsJsonObject().has("stack")) {
                  JsonObject fav = e.getAsJsonObject();
                  EmiIngredient ing = EmiIngredientSerializer.getDeserialized(fav.get("stack"));
                  ItemStack stack = ing == null || ing.isEmpty() ? ItemStack.EMPTY : emiStack(ing.getEmiStacks().getFirst());
                  if (!stack.isEmpty()) {
                     ResourceLocation recipe = fav.has("recipe") ? ResourceLocation.tryParse(fav.get("recipe").getAsString()) : null;
                     out.add(new Favorites.Entry(stack.copyWithCount(1), recipe));
                  }
               }
            } catch (Exception ignored) {
            }
         }
      } catch (Exception e) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read EMI favorites from {}", f, e);
      }

      if (!out.isEmpty()) {
         TrulyEnoughItems.LOGGER.info("[TEI] Imported {} EMI favorites from {}", out.size(), f);
      }

      return out;
   }

   private static ItemStack emiStack(EmiStack s) {
      ItemStack item = s.getItemStack();
      if (!item.isEmpty()) {
         return item;
      } else {
         return s.getKey() instanceof Fluid fluid && fluid != Fluids.EMPTY ? FluidIngredients.stack(fluid) : ItemStack.EMPTY;
      }
   }

   private static List<Favorites.Entry> jei(Path f, RegistryOps<JsonElement> ops) {
      List<Favorites.Entry> out = new ArrayList<>();
      try {
         JsonElement root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
         if (!root.isJsonArray()) {
            return out;
         }

         for (JsonElement e : root.getAsJsonArray()) {
            try {
               if (e.isJsonObject() && e.getAsJsonObject().has("bookmarkType")) {
                  JsonObject b = e.getAsJsonObject();
                  if ("RECIPE".equalsIgnoreCase(b.get("bookmarkType").getAsString())) {
                     JsonObject r = b.has("recipe") && b.get("recipe").isJsonObject() ? b.getAsJsonObject("recipe") : new JsonObject();
                     ItemStack stack = findStack(r, ops, 0);
                     ResourceLocation id = recipeId(r);
                     if (!stack.isEmpty()) {
                        out.add(new Favorites.Entry(stack.copyWithCount(1), id));
                     }
                  } else {
                     ItemStack stack = typed(b, ops);
                     if (!stack.isEmpty()) {
                        out.add(new Favorites.Entry(stack.copyWithCount(1), null));
                     }
                  }
               }
            } catch (Exception ignored) {
            }
         }
      } catch (Exception e) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read JEI bookmarks from {}", f, e);
      }

      if (!out.isEmpty()) {
         TrulyEnoughItems.LOGGER.info("[TEI] Imported {} JEI bookmarks from {}", out.size(), f);
      }

      return out;
   }

   private static ItemStack typed(JsonObject o, RegistryOps<JsonElement> ops) {
      if (!o.has("ingredient") || !o.get("ingredient").isJsonObject()) {
         return ItemStack.EMPTY;
      } else {
         String type = o.has("type") ? o.get("type").getAsString() : "item_stack";
         JsonObject ing = o.getAsJsonObject("ingredient");
         if (type.contains("fluid")) {
            ResourceLocation id = ing.has("id") ? ResourceLocation.tryParse(ing.get("id").getAsString()) : null;
            Fluid fluid = id != null ? BuiltInRegistries.FLUID.get(id) : Fluids.EMPTY;
            return fluid != Fluids.EMPTY ? FluidIngredients.stack(fluid) : ItemStack.EMPTY;
         } else {
            return type.contains("item") ? ItemStack.CODEC.parse(ops, ing).result().orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
         }
      }
   }

   private static ItemStack findStack(JsonObject o, RegistryOps<JsonElement> ops, int depth) {
      if (depth > 6) {
         return ItemStack.EMPTY;
      } else {
         ItemStack direct = typed(o, ops);
         if (!direct.isEmpty()) {
            return direct;
         } else {
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
               if (e.getValue().isJsonObject()) {
                  ItemStack s = findStack(e.getValue().getAsJsonObject(), ops, depth + 1);
                  if (!s.isEmpty()) {
                     return s;
                  }
               }
            }

            return ItemStack.EMPTY;
         }
      }
   }

   @Nullable
   private static ResourceLocation recipeId(JsonObject r) {
      for (String k : new String[]{"registryName", "registry_name", "id", "recipe_id"}) {
         if (r.has(k) && r.get(k).isJsonPrimitive()) {
            ResourceLocation id = ResourceLocation.tryParse(r.get(k).getAsString());
            if (id != null) {
               return id;
            }
         }
      }

      return null;
   }

   private static List<Path> jeiFiles() {
      List<Path> out = new ArrayList<>();
      Path base = Services.PLATFORM.configDir().resolve("jei").resolve("world");
      Minecraft mc = Minecraft.getInstance();
      try {
         if (mc.getSingleplayerServer() != null) {
            Path root = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
            String level = root.getFileName().toString();
            out.add(base.resolve("local").resolve(sanitize(level)).resolve("bookmarks.json"));
         } else {
            ServerData sd = mc.getCurrentServer();
            if (sd != null) {
               Path server = base.resolve("server");
               if (sd.isRealm()) {
                  out.add(server.resolve(sanitize(sd.name + " (Realms)")).resolve("bookmarks.json"));
               } else if (sd.isLan()) {
                  out.add(server.resolve(sanitize(sd.name + " (LAN connection)")).resolve("bookmarks.json"));
               } else {
                  out.add(server.resolve(sanitize(sd.name + " (" + address(sd.ip) + ")")).resolve("bookmarks.json"));
               }

               String legacy = String.join("_", (sd.name + "_" + Integer.toHexString(sd.ip.hashCode())).split("[^a-zA-Z0-9_-]"));
               out.add(server.resolve(legacy).resolve("bookmarks.json"));
            }
         }
      } catch (Exception e) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Could not work out the JEI bookmark folder: {}", e.toString());
      }

      return out;
   }

   private static String address(String ip) {
      try {
         com.google.common.net.HostAndPort hp = com.google.common.net.HostAndPort.fromString(ip).withDefaultPort(SharedConstants.DEFAULT_MINECRAFT_PORT);
         String host = hp.getHost();
         if (!com.google.common.net.InetAddresses.isInetAddress(host)) {
            host = java.net.IDN.toASCII(host);
         }

         host = sanitize(host.toLowerCase(Locale.ROOT));
         return hp.getPort() != SharedConstants.DEFAULT_MINECRAFT_PORT ? host + " " + hp.getPort() : host;
      } catch (Exception e) {
         return sanitize(ip);
      }
   }

   private static String sanitize(String name) {
      String s = FileUtil.sanitizeName(name).trim();
      if (s.isEmpty()) {
         return "_";
      } else {
         return FileUtil.isPathPortable(Path.of(s)) ? s : "_" + s + "_";
      }
   }
}
