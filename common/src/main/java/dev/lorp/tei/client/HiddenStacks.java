package dev.lorp.tei.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.platform.Services;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class HiddenStacks {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final Map<HiddenStacks.Key, JsonElement> STACKS = new LinkedHashMap<>();
   private static final Set<Item> ITEMS = new LinkedHashSet<>();
   private static final List<JsonElement> UNDECODED_STACKS = new ArrayList<>();
   private static final List<String> UNKNOWN_ITEMS = new ArrayList<>();
   private static volatile List<Predicate<ItemStack>> PLUGIN_FILTERS = List.of();
   private static volatile Map<HiddenStacks.Key, ItemStack> RUNTIME = Map.of();
   private static Provider loadedWith;
   private static boolean readOnly;
   private static int version;
   @Nullable
   private static volatile Predicate<ItemStack> CONFIG_HIDDEN;

   private HiddenStacks() {
   }

   private static Path file() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("hidden_items_player.json");
   }

   public static int version() {
      ensureLoaded();
      return version;
   }

   private static Provider registries() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null ? mc.level.registryAccess() : null;
   }

   public static void reset() {
      // save() is a no-op until ensureLoaded() runs again, so dropping the decoded stacks cannot touch the file.
      loadedWith = null;
      STACKS.clear();
      ITEMS.clear();
      UNDECODED_STACKS.clear();
      UNKNOWN_ITEMS.clear();
      version++;
   }

   private static void ensureLoaded() {
      Provider provider = registries();
      if (provider != null && provider != loadedWith) {
         loadedWith = provider;
         STACKS.clear();
         ITEMS.clear();
         UNDECODED_STACKS.clear();
         UNKNOWN_ITEMS.clear();
         readOnly = false;
         version++;
         migrateLegacy();
         Path f = file();
         if (Files.exists(f)) {
            JsonObject root;
            try {
               root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception var10) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Could not read hidden stacks from {}", f, var10);
               readOnly = !ConfigIO.backupCorrupt(f);
               return;
            }

            RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, provider);
            JsonElement var5 = root.get("items");
            if (var5 instanceof JsonArray) {
               for (JsonElement e : (JsonArray)var5) {
                  String s = e.isJsonPrimitive() ? e.getAsString() : null;
                  ResourceLocation id = s == null ? null : ResourceLocation.tryParse(s);
                  if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                     ITEMS.add((Item)BuiltInRegistries.ITEM.get(id));
                  } else if (s != null) {
                     UNKNOWN_ITEMS.add(s);
                  }
               }
            }

            var5 = root.get("stacks");
            if (var5 instanceof JsonArray) {
               for (JsonElement ex : (JsonArray)var5) {
                  ItemStack s;
                  try {
                     s = ItemStack.CODEC.parse(ops, ex).result().orElse(ItemStack.EMPTY);
                  } catch (Exception var9) {
                     s = ItemStack.EMPTY;
                  }

                  if (s.isEmpty()) {
                     UNDECODED_STACKS.add(ex);
                  } else {
                     STACKS.putIfAbsent(new HiddenStacks.Key(s.copyWithCount(1)), ex);
                  }
               }
            }
         }
      }
   }

   private static void save() {
      version++;
      Provider provider = loadedWith;
      if (provider != null && !readOnly) {
         try {
            RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, provider);
            JsonObject root = new JsonObject();
            JsonArray items = new JsonArray();

            for (Item i : ITEMS) {
               items.add(BuiltInRegistries.ITEM.getKey(i).toString());
            }

            for (String s : UNKNOWN_ITEMS) {
               items.add(s);
            }

            JsonArray stacks = new JsonArray();

            for (Entry<HiddenStacks.Key, JsonElement> e : STACKS.entrySet()) {
               JsonElement raw = e.getValue();
               if (raw == null) {
                  try {
                     raw = (JsonElement)ItemStack.CODEC.encodeStart(ops, e.getKey().stack()).result().orElse(null);
                  } catch (Exception var9) {
                     raw = null;
                  }

                  if (raw == null) {
                     TrulyEnoughItems.LOGGER.warn("[TEI] Could not save hidden stack {}", e.getKey().stack());
                     continue;
                  }

                  e.setValue(raw);
               }

               stacks.add(raw);
            }

            for (JsonElement raw : UNDECODED_STACKS) {
               stacks.add(raw);
            }

            root.add("items", items);
            root.add("stacks", stacks);
            ConfigIO.writeAtomic(file(), GSON.toJson(root));
         } catch (Exception var10) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not save hidden stacks", var10);
         }
      }
   }

   static synchronized void migrateLegacy() {
      Path player = file();
      Path legacy = TeiGroups.hiddenFile();

      try {
         if (!Files.exists(player) && Files.exists(legacy)) {
            JsonElement parsed;
            try {
               parsed = JsonParser.parseString(Files.readString(legacy, StandardCharsets.UTF_8));
            } catch (Exception var11) {
               return;
            }

            if (parsed instanceof JsonObject root && root.get("stacks") instanceof JsonArray stacks) {
               JsonArray movedItems = new JsonArray();
               JsonArray keptItems = new JsonArray();
               JsonElement rest = root.get("items");
               if (rest instanceof JsonArray) {
                  for (JsonElement e : (JsonArray)rest) {
                     String s = e.isJsonPrimitive() ? e.getAsString().trim() : null;
                     if (s != null && !s.isEmpty() && !s.startsWith("#") && !s.contains(",") && ResourceLocation.tryParse(s) != null) {
                        movedItems.add(new JsonPrimitive(s));
                     } else {
                        keptItems.add(e);
                     }
                  }
               }

               JsonObject out = new JsonObject();
               out.add("items", movedItems);
               out.add("stacks", stacks.deepCopy());
               ConfigIO.writeAtomic(player, GSON.toJson(out));
               JsonObject restx = new JsonObject();

               for (Entry<String, JsonElement> ex : root.entrySet()) {
                  if (!ex.getKey().equals("stacks")) {
                     restx.add(ex.getKey(), (JsonElement)(ex.getKey().equals("items") ? keptItems : ex.getValue()));
                  }
               }

               if (!restx.has("items")) {
                  restx.add("items", keptItems);
               }

               ConfigIO.writeAtomic(legacy, GSON.toJson(restx) + "\n");
               TrulyEnoughItems.LOGGER
                  .info(
                     "[TEI] Moved {} hidden items and {} hidden stacks from {} to {}",
                     new Object[]{movedItems.size(), stacks.size(), legacy.getFileName(), player.getFileName()}
                  );
               return;
            }
         }
      } catch (Exception var12) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not move the hidden stacks out of {}", legacy, var12);
      }
   }

   public static boolean isHidden(ItemStack stack) {
      return isPlayerHidden(stack) || isConfigHidden(stack);
   }

   /** {@link #isHidden} without the config/tei/hidden.json predicate, for callers that already tested it. */
   public static boolean isPlayerHidden(ItemStack stack) {
      ensureLoaded();
      return stack.isEmpty() ? false : ITEMS.contains(stack.getItem()) || !STACKS.isEmpty() && STACKS.containsKey(new HiddenStacks.Key(stack));
   }

   public static boolean isConfigHidden(ItemStack stack) {
      Predicate<ItemStack> cfg = CONFIG_HIDDEN;
      if (cfg != null && !stack.isEmpty()) {
         try {
            return cfg.test(stack);
         } catch (Throwable var3) {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean isDisabled(ItemStack stack) {
      if (!RUNTIME.isEmpty() && RUNTIME.containsKey(new HiddenStacks.Key(stack))) {
         return true;
      } else if (CONFIG_HIDDEN != null && !editMode() && isConfigHidden(stack)) {
         return true;
      } else {
         for (Predicate<ItemStack> p : PLUGIN_FILTERS) {
            try {
               if (p.test(stack)) {
                  return true;
               }
            } catch (Throwable var4) {
            }
         }

         return false;
      }
   }

   /** Why a stack is left out of the item list, for /tei why: one line per reason, empty when shown. */
   public static List<String> reasons(ItemStack stack) {
      List<String> out = new java.util.ArrayList<>();
      if (!RUNTIME.isEmpty() && RUNTIME.containsKey(new HiddenStacks.Key(stack))) {
         out.add("removed at runtime by a JEI plugin");
      }

      if (CONFIG_HIDDEN != null && isConfigHidden(stack)) {
         out.add(editMode() ? "hidden by config/tei/hidden.json (shown now: edit mode)" : "hidden by config/tei/hidden.json");
      }

      for (Predicate<ItemStack> p : PLUGIN_FILTERS) {
         try {
            if (p.test(stack)) {
               out.add("hidden by an EMI plugin (e.g. KubeJS RecipeViewerEvents, c:hidden_from_recipe_viewers)");
               break;
            }
         } catch (Throwable ignored) {
         }
      }

      if (isPlayerHidden(stack)) {
         out.add("hidden by the player (config/tei/hidden_items_player.json)");
      }

      return out;
   }

   private static boolean editMode() {
      try {
         return TeiConfig.EDIT_MODE.get();
      } catch (Throwable var1) {
         return false;
      }
   }

   private static boolean refuseConfigHidden(ItemStack stack) {
      if (!isConfigHidden(stack)) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            mc.player
               .displayClientMessage(
                  Component.translatableWithFallback(
                     "tei.edit_mode.config_hidden",
                     "%s is hidden by config/tei/hidden.json: change it in the pack settings",
                     new Object[]{stack.getHoverName()}
                  ),
                  true
               );
         }

         return true;
      }
   }

   public static void toggle(ItemStack stack) {
      ensureLoaded();
      if (!stack.isEmpty() && !refuseConfigHidden(stack)) {
         if (isHidden(stack)) {
            STACKS.remove(new HiddenStacks.Key(stack));
            if (ITEMS.remove(stack.getItem())) {
               for (ItemStack other : variantsOf(stack.getItem())) {
                  if (!dev.lorp.tei.core.StackIdentity.same(other, stack)) {
                     STACKS.putIfAbsent(new HiddenStacks.Key(other.copyWithCount(1)), null);
                  }
               }
            }
         } else {
            STACKS.put(new HiddenStacks.Key(stack.copyWithCount(1)), null);
         }

         save();
      }
   }

   public static void toggleById(ItemStack stack) {
      ensureLoaded();
      if (!stack.isEmpty()) {
         if (ModIngredientStacks.isCarrier(stack)) {
            toggle(stack);
         } else if (!refuseConfigHidden(stack)) {
            Item item = stack.getItem();
            if (isHidden(stack)) {
               ITEMS.remove(item);
            } else {
               ITEMS.add(item);
            }

            STACKS.keySet().removeIf(k -> k.stack().getItem() == item);
            save();
         }
      }
   }

   public static void clear() {
      ensureLoaded();
      ITEMS.clear();
      STACKS.clear();
      UNDECODED_STACKS.clear();
      UNKNOWN_ITEMS.clear();
      save();
   }

   public static int count() {
      ensureLoaded();
      return ITEMS.size() + STACKS.size();
   }

   private static List<ItemStack> variantsOf(Item item) {
      List<ItemStack> out = new ArrayList<>();
      Set<HiddenStacks.Key> seen = new HashSet<>();

      for (ItemStack s : IndexManager.get().itemList()) {
         if (s.getItem() == item && seen.add(new HiddenStacks.Key(s))) {
            out.add(s);
         }
      }

      return out;
   }

   public static synchronized void setRuntimeRemoved(Collection<ItemStack> stacks, boolean removed) {
      boolean changed = false;
      Map<HiddenStacks.Key, ItemStack> next = new LinkedHashMap<>(RUNTIME);

      for (ItemStack s : stacks) {
         if (s != null && !s.isEmpty()) {
            HiddenStacks.Key k = new HiddenStacks.Key(s.copyWithCount(1));
            changed |= removed ? next.put(k, k.stack()) == null : next.remove(k) != null;
         }
      }

      if (changed) {
         RUNTIME = next;
         version++;
      }
   }

   public static synchronized void clearRuntime() {
      if (!RUNTIME.isEmpty()) {
         RUNTIME = Map.of();
         version++;
      }
   }

   public static synchronized void setConfigHidden(@Nullable Predicate<ItemStack> hidden) {
      CONFIG_HIDDEN = hidden;
      version++;
   }

   public static synchronized void setPluginFilters(List<Predicate<ItemStack>> filters) {
      PLUGIN_FILTERS = List.copyOf(filters);
      version++;
   }

   private static record Key(ItemStack stack) {
      @Override
      public boolean equals(Object o) {
         if (o instanceof HiddenStacks.Key k && dev.lorp.tei.core.StackIdentity.same(this.stack, k.stack)) {
            return true;
         }

         return false;
      }

      @Override
      public int hashCode() {
         return dev.lorp.tei.core.StackIdentity.hash(this.stack);
      }
   }
}
