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
   private static final Map<String, Favorites.Folder> FOLDERS = new java.util.LinkedHashMap<>();
   private static final Set<String> EXPANDED = new java.util.LinkedHashSet<>();
   private static boolean batching;
   private static boolean savePending;
   private static final String FOLDER_KEY = "tei_folder";
   public static final int DEFAULT_FOLDER_COLOR = 0xFFFF55;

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

   public static List<Favorites.Entry> allEntries() {
      List<Favorites.Entry> out = new ArrayList<>(ENTRIES);
      for (Favorites.Folder f : FOLDERS.values()) {
         out.addAll(f.items);
      }

      return out;
   }

   public static boolean isExpanded(Favorites.Folder f) {
      return EXPANDED.contains(f.id);
   }

   public static void toggleExpanded(Favorites.Folder f) {
      if (!EXPANDED.remove(f.id)) {
         EXPANDED.add(f.id);
      }

      version++;
   }

   @Nullable
   public static Favorites.Folder lastOpened() {
      Favorites.Folder last = null;
      for (String id : EXPANDED) {
         Favorites.Folder f = FOLDERS.get(id);
         if (f != null && isShown(f)) {
            last = f;
         }
      }

      return last;
   }

   @Nullable
   public static Favorites.Folder parentOf(Favorites.Folder f) {
      for (Favorites.Folder p : FOLDERS.values()) {
         for (Favorites.Entry e : p.items) {
            if (f.id.equals(folderOf(e.stack))) {
               return p;
            }
         }
      }

      return null;
   }

   private static boolean isShown(Favorites.Folder f) {
      for (Favorites.Folder p = parentOf(f); p != null; p = parentOf(p)) {
         if (!isExpanded(p)) {
            return false;
         }
      }

      return true;
   }

   public static boolean canPlace(Favorites.Entry entry, Favorites.Folder into) {
      String id = folderOf(entry.stack);
      if (id != null) {
         for (Favorites.Folder p = into; p != null; p = parentOf(p)) {
            if (p.id.equals(id)) {
               return false;
            }
         }
      }

      return true;
   }

   public static int rootIndexOf(Favorites.Folder f) {
      for (Favorites.Folder p = parentOf(f); p != null; p = parentOf(p)) {
         f = p;
      }

      for (int i = 0; i < ENTRIES.size(); i++) {
         if (f.id.equals(folderOf(ENTRIES.get(i).stack))) {
            return i;
         }
      }

      return ENTRIES.size() - 1;
   }

   public static List<Favorites.Entry> pins(Favorites.Folder f) {
      List<Favorites.Entry> out = new ArrayList<>();
      for (Favorites.Entry e : f.items) {
         Favorites.Folder sub = folderOf(e);
         if (sub != null) {
            out.addAll(pins(sub));
         } else {
            out.add(e);
         }
      }

      return out;
   }

   private static void forget(Favorites.Folder f) {
      for (Favorites.Entry e : f.items) {
         Favorites.Folder sub = folderOf(e);
         if (sub != null) {
            forget(sub);
         }
      }

      FOLDERS.remove(f.id);
      EXPANDED.remove(f.id);
   }

   public static void append(Favorites.Entry entry) {
      Favorites.Folder f = lastOpened();
      if (f != null) {
         insertInto(entry, f, f.items.size());
      } else {
         insert(entry, ENTRIES.size());
      }
   }

   public static void batch(Runnable changes) {
      batching = true;
      try {
         changes.run();
      } finally {
         batching = false;
         if (savePending) {
            savePending = false;
            save();
         }
      }
   }

   public static void removeAll(List<Favorites.Entry> entries) {
      backupBeforeClear(file());
      batch(() -> entries.forEach(Favorites::remove));
   }

   public static int insertInto(Favorites.Entry entry, Favorites.Folder f, int index) {
      if (canPlace(entry, f)) {
         Favorites.Entry existing = findAnywhere(entry);
         int before = f.items.indexOf(existing);
         removeEverywhere(entry);
         if (before >= 0 && before < index) {
            index--;
         }

         Favorites.Entry added = existing != null ? existing : new Favorites.Entry(entry.stack.copyWithCount(1), entry.recipe, entry.display);
         index = Math.max(0, Math.min(f.items.size(), index));
         f.items.add(index, added);
         save();
         return index + 1;
      }

      return index;
   }

   @Nullable
   public static Favorites.Folder folder(String id) {
      return FOLDERS.get(id);
   }

   @Nullable
   public static String folderOf(ItemStack stack) {
      if (!stack.is(Items.PAPER)) {
         return null;
      } else {
         CustomData data = stack.get(DataComponents.CUSTOM_DATA);
         if (data == null) {
            return null;
         } else {
            CompoundTag tag = data.getUnsafe();
            return tag.contains(FOLDER_KEY, 8) ? tag.getString(FOLDER_KEY) : null;
         }
      }
   }

   @Nullable
   public static Favorites.Folder folderOf(Favorites.Entry e) {
      String id = folderOf(e.stack);
      return id != null ? FOLDERS.get(id) : null;
   }

   private static ItemStack folderStack(String id) {
      ItemStack stack = new ItemStack(Items.PAPER);
      CompoundTag tag = new CompoundTag();
      tag.putString(FOLDER_KEY, id);
      stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
      return stack;
   }

   public static Favorites.Folder createFolder(String name) {
      String id = java.util.UUID.randomUUID().toString();
      Favorites.Folder f = new Favorites.Folder(id, name, DEFAULT_FOLDER_COLOR);
      FOLDERS.put(id, f);
      ENTRIES.add(new Favorites.Entry(folderStack(id), null));
      save();
      return f;
   }

   public static void editFolder(Favorites.Folder f, String name, int color, ItemStack icon) {
      f.name = name;
      if (icon != f.icon) {
         f.icon = icon.copyWithCount(1);
         f.rawIcon = null;
      }

      f.color = color & 0xFFFFFF;
      save();
   }

   public static void deleteFolder(Favorites.Folder f, boolean withContents) {
      if (withContents) {
         backupBeforeClear(file());
      }

      Favorites.Folder parent = parentOf(f);
      List<Favorites.Entry> list = parent != null ? parent.items : ENTRIES;
      int at = list.size();
      for (int i = 0; i < list.size(); i++) {
         if (f.id.equals(folderOf(list.get(i).stack))) {
            at = i;
            break;
         }
      }

      list.removeIf(e -> f.id.equals(folderOf(e.stack)));
      if (withContents) {
         forget(f);
      } else {
         (parent != null ? parent.undecoded : UNDECODED).addAll(f.undecoded);
         for (Favorites.Entry e : f.items) {
            if (!containsIn(list, e)) {
               list.add(at++, e);
            }
         }

         FOLDERS.remove(f.id);
         EXPANDED.remove(f.id);
      }

      save();
   }

   public static void moveIntoFolder(Favorites.Entry entry, Favorites.Folder f) {
      insertInto(entry, f, f.items.size());
   }

   @Nullable
   private static Favorites.Entry findAnywhere(Favorites.Entry entry) {
      for (Favorites.Entry e : allEntries()) {
         if (e.same(entry)) {
            return e;
         }
      }

      return null;
   }

   private static void removeEverywhere(Favorites.Entry entry) {
      ENTRIES.removeIf(e -> e.same(entry));
      for (Favorites.Folder f : FOLDERS.values()) {
         f.items.removeIf(e -> e.same(entry));
      }
   }

   private static boolean containsIn(List<Favorites.Entry> list, Favorites.Entry entry) {
      for (Favorites.Entry e : list) {
         if (e.same(entry)) {
            return true;
         }
      }

      return false;
   }

   public static void reset() {
      registries = null;
      version++;
      ENTRIES.clear();
      RAW.clear();
      UNDECODED.clear();
      FOLDERS.clear();
      EXPANDED.clear();
   }

   public static void ensureLoaded(Provider provider) {
      if (provider != registries) {
         registries = provider;
         version++;
         ENTRIES.clear();
         RAW.clear();
         UNDECODED.clear();
         FOLDERS.clear();
         EXPANDED.clear();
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
                  if (o.has("folder")) {
                     ENTRIES.add(decodeFolder(o, ops));
                     continue;
                  }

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

         ENTRIES.removeIf(e -> isRemovedShortcut(e.stack));
         FOLDERS.values().forEach(folder -> folder.items.removeIf(e -> isRemovedShortcut(e.stack)));
         if (!readOnly) {
            boolean added = false;

            for (Favorites.Entry imported : ExternalFavorites.collect(provider)) {
               if (!contains(imported)) {
                  ENTRIES.add(imported);
                  added = true;
               }
            }

            if (added) {
               save();
            }
         }
      }
   }

   public static boolean contains(Favorites.Entry entry) {
      if (containsIn(ENTRIES, entry)) {
         return true;
      } else {
         for (Favorites.Folder f : FOLDERS.values()) {
            if (containsIn(f.items, entry)) {
               return true;
            }
         }

         return false;
      }
   }

   public static void toggle(Favorites.Entry entry) {
      if (folderOf(entry.stack) != null) {
         return;
      }

      if (contains(entry)) {
         removeEverywhere(entry);
      } else {
         Favorites.Folder opened = lastOpened();
         List<Favorites.Entry> list = opened != null ? opened.items : ENTRIES;
         Favorites.Entry added = new Favorites.Entry(entry.stack.copyWithCount(1), entry.recipe, entry.display);
         if (TeiConfig.BOOKMARK_ADD_POSITION.get() == TeiConfig.BookmarkPosition.FRONT) {
            list.addFirst(added);
         } else {
            list.add(added);
         }
      }

      save();
   }

   public static int insert(Favorites.Entry entry, int index) {
      List<Favorites.Entry> list = ENTRIES;
      Favorites.Entry existing = findAnywhere(entry);
      boolean isFolder = folderOf(entry.stack) != null;
      if (isFolder && existing == null) {
         return index;
      }

      int before = list.indexOf(existing);
      removeEverywhere(entry);
      if (before >= 0 && before < index) {
         index--;
      }

      Favorites.Entry added = isFolder ? existing : new Favorites.Entry(entry.stack.copyWithCount(1), entry.recipe, entry.display);
      if (existing != null && existing.display == added.display && RAW.containsKey(existing)) {
         RAW.put(added, RAW.get(existing));
      }

      index = Math.max(0, Math.min(list.size(), index));
      list.add(index, added);
      save();
      return index + 1;
   }

   public static void clear() {
      if (!ENTRIES.isEmpty() || !UNDECODED.isEmpty()) {
         backupBeforeClear(file());
      }

      ENTRIES.clear();
      UNDECODED.clear();
      FOLDERS.clear();
      EXPANDED.clear();

      save();
   }

   static void backupBeforeClear(Path f) {
      try {
         if (Files.isRegularFile(f)) {
            for (int i = 2; i >= 1; i--) {
               Path from = clearedBackup(f, i);
               if (Files.exists(from)) {
                  Files.move(from, clearedBackup(f, i + 1), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
               }
            }

            Files.copy(f, clearedBackup(f, 1), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (Exception var3) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not back up {} before clearing", f.getFileName(), var3);
      }
   }

   private static Path clearedBackup(Path f, int n) {
      return f.resolveSibling(f.getFileName() + (n == 1 ? ".cleared.bak" : ".cleared." + n + ".bak"));
   }

   public static void remove(Favorites.Entry entry) {
      if (folderOf(entry.stack) == null) {
         removeEverywhere(entry);
         save();
      }
   }

   private static void save() {
      version++;
      if (batching) {
         savePending = true;
         return;
      }

      Set<Favorites.Entry> live = Collections.newSetFromMap(new IdentityHashMap<>());
      live.addAll(allEntries());
      RAW.keySet().retainAll(live);
      if (registries != null && !readOnly) {
         try {
            RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
            JsonArray arr = new JsonArray();

            for (Favorites.Entry e : ENTRIES) {
               JsonElement c = encode(e, ops);
               if (c != null) {
                  arr.add(c);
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

   @Nullable
   private static JsonElement encode(Favorites.Entry e, RegistryOps<JsonElement> ops) {
      if (folderOf(e.stack) != null) {
         Favorites.Folder f = folderOf(e);
         if (f == null) {
            return null;
         }

         JsonObject o = new JsonObject();
         o.addProperty("folder", f.id);
         o.addProperty("name", f.name);
         o.addProperty("color", f.color);
         JsonElement icon = f.icon.isEmpty() ? null : (JsonElement)ItemStack.CODEC.encodeStart(ops, f.icon).result().orElse(null);
         if (icon == null) {
            icon = f.rawIcon;
         }

         if (icon != null) {
            o.add("icon", icon);
         }

         JsonArray items = new JsonArray();
         for (Favorites.Entry child : f.items) {
            JsonElement c = encode(child, ops);
            if (c != null) {
               items.add(c);
            }
         }

         f.undecoded.forEach(items::add);
         o.add("items", items);
         return o;
      }

      JsonElement stack = null;

      try {
         stack = (JsonElement)ItemStack.CODEC.encodeStart(ops, e.stack).result().orElse(null);
      } catch (Exception ignored) {
      }

      if (stack == null) {
         JsonObject raw = RAW.get(e);
         if (raw == null) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not save favorite {}", e.stack);
         }

         return raw;
      } else {
         JsonObject o = new JsonObject();
         o.add("stack", stack);
         if (e.recipe != null) {
            o.addProperty("recipe", e.recipe.toString());
         }

         if (e.display) {
            o.addProperty("display", true);
         }

         return o;
      }
   }

   private static Favorites.Entry decodeFolder(JsonObject o, RegistryOps<JsonElement> ops) {
      String id = o.get("folder").getAsString();
      if (FOLDERS.containsKey(id)) {
         id = java.util.UUID.randomUUID().toString();
      }

      Favorites.Folder folder = new Favorites.Folder(
         id, o.has("name") ? o.get("name").getAsString() : "", o.has("color") ? o.get("color").getAsInt() : DEFAULT_FOLDER_COLOR
      );
      FOLDERS.put(id, folder);
      if (o.has("icon")) {
         folder.rawIcon = o.get("icon");
         folder.icon = ItemStack.CODEC.parse(ops, folder.rawIcon).result().orElse(ItemStack.EMPTY);
      }

      if (o.has("items")) {
         for (JsonElement ie : o.getAsJsonArray("items")) {
            if (ie.isJsonObject() && ie.getAsJsonObject().has("folder")) {
               try {
                  folder.items.add(decodeFolder(ie.getAsJsonObject(), ops));
               } catch (Exception e) {
                  folder.undecoded.add(ie);
               }
            } else {
               Favorites.Entry child = decode(ie, ops);
               if (child != null) {
                  folder.items.add(child);
                  RAW.put(child, ie.getAsJsonObject());
               } else {
                  folder.undecoded.add(ie);
               }
            }
         }
      }

      return new Favorites.Entry(folderStack(id), null);
   }

   @Nullable
   private static Favorites.Entry decode(JsonElement el, RegistryOps<JsonElement> ops) {
      try {
         JsonObject o = el.getAsJsonObject();
         ItemStack stack = ItemStack.CODEC.parse(ops, o.get("stack")).result().orElse(ItemStack.EMPTY);
         if (stack.isEmpty()) {
            return null;
         } else {
            ResourceLocation recipe = o.has("recipe") ? ResourceLocation.tryParse(o.get("recipe").getAsString()) : null;
            return new Favorites.Entry(stack, recipe, o.has("display") && o.get("display").getAsBoolean());
         }
      } catch (Exception e) {
         return null;
      }
   }

   public static final class Folder {
      final String id;
      String name;
      int color;
      ItemStack icon = ItemStack.EMPTY;
      @Nullable
      JsonElement rawIcon;
      final List<Favorites.Entry> items = new ArrayList<>();
      final List<JsonElement> undecoded = new ArrayList<>();

      Folder(String id, String name, int color) {
         this.id = id;
         this.name = name;
         this.color = color & 0xFFFFFF;
      }

      public String id() {
         return this.id;
      }

      public String name() {
         return this.name;
      }

      public int color() {
         return this.color;
      }

      public ItemStack icon() {
         return this.icon;
      }

      public List<Favorites.Entry> items() {
         return Collections.unmodifiableList(this.items);
      }
   }

   private static boolean isRemovedShortcut(ItemStack stack) {
      CustomData data = stack.get(DataComponents.CUSTOM_DATA);
      return data != null && data.getUnsafe().contains("tei_action", 8);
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
