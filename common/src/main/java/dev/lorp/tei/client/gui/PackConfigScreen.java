package dev.lorp.tei.client.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.client.ConfigIO;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiGlobalConfig;
import dev.lorp.tei.client.TeiGroups;
import dev.lorp.tei.client.TooltipHandler;
import dev.lorp.tei.config.TeiConfigSpec;
import dev.lorp.tei.core.IndexManager;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

public final class PackConfigScreen extends Screen {
   private static final int ROW = 20;
   private static final int GAP = 4;
   private static final int CONTROL = 150;
   private static final int LABEL = 84;
   private static final int LINE = 22;
   private static final int TOOLTIP_WIDTH = 240;
   private static final int WHITE = -1;
   private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();
   private static PackConfigScreen.Tab lastTab = PackConfigScreen.Tab.GROUPS;
   @Nullable
   private final Screen parent;
   private final List<PackConfigScreen.FileModel> files = new ArrayList<>();
   private final List<String> hidden = new ArrayList<>();
   @Nullable
   private JsonObject hiddenRoot;
   @Nullable
   private JsonElement hiddenBaseline;
   @Nullable
   private Component hiddenError;
   private String newFileName = "";
   private final List<TeiConfigSpec.ConfigValue<?>> owned = List.of(
      TeiConfig.HIDDEN_CATEGORIES,
      TeiConfig.CATEGORY_ORDER,
      TeiConfig.DISABLED_TEI_RECIPES,
      TeiConfig.HIDDEN_MULTIBLOCKS,
      TeiConfig.DEV_MODE,
      TeiConfig.LOG_UNTRANSLATED_TAGS,
      TeiConfig.LOG_NON_TAG_INGREDIENTS,
      TeiConfig.SHOW_RECIPE_IDS,
      TeiConfig.SHOW_RECIPE_DECORATORS,
      TeiConfig.HIGHLIGHT_DEFAULTED,
      TeiConfig.HIGHLIGHT_EXCLUSION_AREAS
   );
   private final List<Object> ownedOriginals = new ArrayList<>();
   private PackConfigScreen.Tab tab = lastTab;
   private final List<PackConfigScreen.Entry> entries = new ArrayList<>();
   private final Set<String> collapsedIds = new HashSet<>(Set.of("category_order", "multiblocks"));
   @Nullable
   private AbstractWidget focusedWidget;
   @Nullable
   private Component status;
   private double scroll;
   private int listTop;
   private int listBottom;
   private int rowW;
   private int rowX;
   private boolean draggingBar;

   public PackConfigScreen(@Nullable Screen parent) {
      super(Component.translatable("tei.pack.title"));
      this.parent = parent;

      for (TeiConfigSpec.ConfigValue<?> v : this.owned) {
         this.ownedOriginals.add(v.get());
      }

      this.loadGroupFiles();
      this.loadHidden();
   }

   private static boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= (double)x && mx < (double)(x + w) && my >= (double)y && my < (double)(y + h);
   }

   private void click() {
      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   private void loadGroupFiles() {
      Path dir = TeiGroups.configDir();
      List<Path> paths = new ArrayList<>();

      try {
         Files.createDirectories(dir);

         try (Stream<Path> list = Files.list(dir)) {
            list.filter(px -> px.getFileName().toString().endsWith(".json"))
               .sorted(
                  Comparator.<Path, Boolean>comparing(px -> px.getFileName().toString().equals("default.json"))
                     .thenComparing(px -> px.getFileName().toString(), String.CASE_INSENSITIVE_ORDER)
               )
               .forEach(paths::add);
         }
      } catch (Exception var11) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not list {}", dir, var11);
      }

      for (Path p : paths) {
         PackConfigScreen.FileModel f = new PackConfigScreen.FileModel(p.getFileName().toString());

         try {
            readGroupFile(f, JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)));
            f.baseline = buildFile(f);
         } catch (Exception var9) {
            f.error = var9 instanceof PackConfigScreen.BadInput b ? b.message.getString() : String.valueOf(var9.getMessage());
            f.groups.clear();
         }

         this.files.add(f);
      }
   }

   private static void readGroupFile(PackConfigScreen.FileModel f, JsonElement root) {
      List<JsonObject> objects = new ArrayList<>();
      if (root instanceof JsonArray) {
         for (JsonElement el : (JsonArray)root) {
            if (el instanceof JsonObject o) {
               objects.add(o);
            }
         }
      } else if (root instanceof JsonObject o) {
         JsonElement var15 = o.get("groups");
         if (var15 instanceof JsonArray) {
            for (JsonElement elx : (JsonArray)var15) {
               if (elx instanceof JsonObject g) {
                  objects.add(g);
               }
            }

            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
               if (!e.getKey().equals("groups")) {
                  f.rootExtra.add(e.getKey(), e.getValue().deepCopy());
               }
            }
         } else if (!o.entrySet().isEmpty()) {
            objects.add(o);
         }
      }

      for (JsonObject ox : objects) {
         String id;
         String name;
         boolean var25;
         label57: {
            id = ox.get("id") instanceof JsonPrimitive p ? p.getAsString() : "";
            JsonElement nameEl = ox.get("name");
            name = nameEl != null && !nameEl.isJsonNull() ? (nameEl.isJsonPrimitive() ? nameEl.getAsString() : COMPACT.toJson(nameEl)) : "";
            if (ox.get("per_item") instanceof JsonPrimitive px && px.isBoolean() && px.getAsBoolean()) {
               var25 = true;
               break label57;
            }

            var25 = false;
         }

         boolean perItem = var25;
         f.groups.add(new PackConfigScreen.GroupModel(ox.deepCopy(), id, name, perItem, entriesText(ox.get("entries"))));
      }
   }

   private static String entriesText(@Nullable JsonElement el) {
      if (el != null && !el.isJsonNull()) {
         List<String> lines = new ArrayList<>();
         if (el instanceof JsonArray) {
            for (JsonElement e : (JsonArray)el) {
               lines.add(entryText(e));
            }
         } else {
            lines.add(entryText(el));
         }

         return String.join("\n", lines);
      } else {
         return "";
      }
   }

   private static String entryText(JsonElement e) {
      return e.isJsonPrimitive() ? e.getAsString() : COMPACT.toJson(e);
   }

   private void loadHidden() {
      Path file = TeiGroups.hiddenFile();

      try {
         if (Files.exists(file)) {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            JsonElement items = root;
            if (root instanceof JsonObject o) {
               this.hiddenRoot = o.deepCopy();
               items = o.get("items");
            }

            if (items instanceof JsonArray) {
               for (JsonElement e : (JsonArray)items) {
                  this.hidden.add(entryText(e));
               }
            } else if (items != null && !items.isJsonNull()) {
               this.hidden.add(entryText(items));
            }
         }

         this.hiddenBaseline = this.buildHidden();
      } catch (Exception var7) {
         this.hiddenError = Component.literal(var7 instanceof PackConfigScreen.BadInput b ? b.message.getString() : String.valueOf(var7.getMessage()));
         this.hidden.clear();
      }
   }

   private static JsonElement parseLine(String line, String where) throws PackConfigScreen.BadInput {
      try {
         JsonElement el = JsonParser.parseString(line);
         if (!el.isJsonObject()) {
            throw new IllegalStateException("not an object");
         } else {
            return el;
         }
      } catch (Exception var3) {
         throw new PackConfigScreen.BadInput(Component.translatable("tei.pack.error.json", new Object[]{where, line}));
      }
   }

   private static JsonArray parseEntries(String text, String where) throws PackConfigScreen.BadInput {
      JsonArray out = new JsonArray();

      for (String raw : text.split("\n")) {
         String line = raw.trim();
         if (!line.isEmpty()) {
            if (line.startsWith("{")) {
               out.add(parseLine(line, where));
            } else {
               for (String part : line.split(",")) {
                  if (!part.isBlank()) {
                     out.add(part.trim());
                  }
               }
            }
         }
      }

      return out;
   }

   private static JsonObject buildGroup(PackConfigScreen.GroupModel g, String where) throws PackConfigScreen.BadInput {
      JsonObject out = new JsonObject();
      String id = g.id.trim();
      if (!id.isEmpty()) {
         if (ResourceLocation.tryParse(id) == null) {
            throw new PackConfigScreen.BadInput(Component.translatable("tei.pack.error.id", new Object[]{where, id}));
         }

         out.addProperty("id", id);
      }

      String name = g.name.trim();
      if (name.startsWith("{")) {
         out.add("name", parseLine(name, where));
      } else if (!name.isEmpty()) {
         out.addProperty("name", name);
      }

      JsonObject src = g.original;
      if (src != null && src.has("icon")) {
         out.add("icon", src.get("icon").deepCopy());
      }

      if (g.perItem) {
         out.addProperty("per_item", true);
      } else if (src != null && src.has("per_item")) {
         out.addProperty("per_item", false);
      }

      JsonArray entries = parseEntries(g.entries, where);
      if (src == null || src.has("entries") || !entries.isEmpty()) {
         out.add("entries", entries);
      }

      if (src != null) {
         for (Map.Entry<String, JsonElement> e : src.entrySet()) {
            if (!out.has(e.getKey()) && !Set.of("id", "name", "per_item", "entries").contains(e.getKey())) {
               out.add(e.getKey(), e.getValue().deepCopy());
            }
         }
      }

      return out;
   }

   private static JsonObject buildFile(PackConfigScreen.FileModel f) throws PackConfigScreen.BadInput {
      JsonObject root = new JsonObject();
      JsonArray groups = new JsonArray();

      for (int i = 0; i < f.groups.size(); i++) {
         PackConfigScreen.GroupModel g = f.groups.get(i);
         groups.add(buildGroup(g, f.fileName + (g.id.isBlank() ? " #" + (i + 1) : " " + g.id.trim())));
      }

      root.add("groups", groups);

      for (Map.Entry<String, JsonElement> e : f.rootExtra.entrySet()) {
         root.add(e.getKey(), e.getValue().deepCopy());
      }

      return root;
   }

   private JsonObject buildHidden() throws PackConfigScreen.BadInput {
      JsonObject root = new JsonObject();
      JsonArray items = new JsonArray();

      for (String raw : this.hidden) {
         String line = raw.trim();
         if (!line.isEmpty()) {
            items.add((JsonElement)(line.startsWith("{") ? parseLine(line, "hidden.json") : new JsonPrimitive(line)));
         }
      }

      root.add("items", items);
      if (this.hiddenRoot != null) {
         for (Map.Entry<String, JsonElement> e : this.hiddenRoot.entrySet()) {
            if (!e.getKey().equals("items")) {
               root.add(e.getKey(), e.getValue().deepCopy());
            }
         }
      }

      return root;
   }

   private static Component boolText(boolean v) {
      return v ? Component.literal("true").withStyle(ChatFormatting.GREEN) : Component.literal("false").withStyle(ChatFormatting.RED);
   }

   private EditBox editBox(int width, String value, int maxLength, Consumer<String> responder) {
      EditBox box = new EditBox(this.font, 0, 0, width, 18, Component.empty());
      box.setMaxLength(maxLength);
      box.setValue(value);
      box.setResponder(responder);
      return box;
   }

   private static Button deleteButton(Runnable action) {
      return Button.builder(Component.literal("x").withStyle(ChatFormatting.RED), b -> action.run()).size(20, 20).build();
   }

   private static Component translation(String key) {
      String k = key.trim();
      if (k.isEmpty()) {
         return Component.translatable("tei.pack.groups.no_name").withStyle(ChatFormatting.GRAY);
      } else if (k.startsWith("{")) {
         return Component.translatable("tei.pack.groups.json_name").withStyle(ChatFormatting.GRAY);
      } else {
         return I18n.exists(k)
            ? Component.literal(I18n.get(k, new Object[0]))
            : Component.translatable("tei.pack.groups.no_translation").withStyle(ChatFormatting.GOLD);
      }
   }

   private void addFile() {
      String name = this.newFileName.trim().toLowerCase(Locale.ROOT);
      if (name.endsWith(".json")) {
         name = name.substring(0, name.length() - 5);
      }

      if (name.isEmpty()) {
         this.status = Component.translatable("tei.pack.error.file_name").withStyle(ChatFormatting.RED);
      } else {
         String fileName = name + ".json";

         for (PackConfigScreen.FileModel f : this.files) {
            if (f.fileName.equalsIgnoreCase(fileName)) {
               this.status = Component.translatable("tei.pack.error.file_exists", new Object[]{fileName}).withStyle(ChatFormatting.RED);
               return;
            }
         }

         PackConfigScreen.FileModel fx = new PackConfigScreen.FileModel(fileName);
         fx.groups.add(newGroup(fx));
         int at = this.files.size();

         while (at > 0 && this.files.get(at - 1).fileName.equals("default.json")) {
            at--;
         }

         this.files.add(at, fx);
         this.newFileName = "";
         this.status = null;
         this.rebuild();
      }
   }

   private static PackConfigScreen.GroupModel newGroup(PackConfigScreen.FileModel f) {
      String ns = f.base().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
      if (ns.isEmpty() || ns.equals("default")) {
         ns = "tei";
      }

      String path = "new_group" + (f.added == 0 ? "" : "_" + f.added);
      f.added++;
      return new PackConfigScreen.GroupModel(null, ns + ":" + path, "group." + ns + "." + path, false, "");
   }

   private void rebuild() {
      this.setFocusedWidget(null);
      this.buildEntries();
   }

   private void add(PackConfigScreen.Entry e, @Nullable PackConfigScreen.Header owner) {
      e.owner = owner;
      this.entries.add(e);
   }

   private void buildEntries() {
      this.entries.clear();
      switch (this.tab) {
         case GROUPS:
            this.add(new PackConfigScreen.InfoRow(Component.translatable("tei.pack.groups.info"), Component.translatable("tei.pack.groups.info.tooltip")), null);

            for (PackConfigScreen.FileModel f : this.files) {
               PackConfigScreen.Header h = new PackConfigScreen.Header(
                  "file." + f.fileName,
                  f.error != null ? Component.literal(f.fileName).withStyle(ChatFormatting.RED) : Component.literal(f.fileName),
                  false,
                  f.error != null
                     ? Component.translatable("tei.pack.error.unreadable", new Object[]{f.error})
                     : Component.translatable("tei.pack.groups.file.tooltip", new Object[]{f.groups.size()})
               );
               this.entries.add(h);
               if (f.error == null) {
                  for (PackConfigScreen.GroupModel g : f.groups) {
                     this.add(new PackConfigScreen.GroupCard(f, g), h);
                  }

                  this.add(new PackConfigScreen.ButtonRow(Component.translatable("tei.pack.groups.add_group"), () -> {
                     f.groups.add(newGroup(f));
                     this.rebuild();
                  }), h);
               }
            }

            this.add(new PackConfigScreen.NewFileRow(), null);
            break;
         case HIDDEN:
            this.add(new PackConfigScreen.InfoRow(Component.translatable("tei.pack.hidden.info"), Component.translatable("tei.pack.hidden.info.tooltip")), null);
            if (this.hiddenError != null) {
               this.add(
                  new PackConfigScreen.InfoRow(
                     Component.translatable("tei.pack.error.unreadable", new Object[]{this.hiddenError}).withStyle(ChatFormatting.RED), null
                  ),
                  null
               );
            } else {
               for (int i = 0; i < this.hidden.size(); i++) {
                  this.add(new PackConfigScreen.HiddenRow(i), null);
               }

               this.add(new PackConfigScreen.ButtonRow(Component.translatable("tei.pack.hidden.add"), () -> {
                  this.hidden.add("");
                  this.rebuild();
                  this.scroll = (double)this.maxScroll();
               }), null);
            }
            break;
         case CATEGORIES:
            PackConfigScreen.Header teiHead = new PackConfigScreen.Header(
               "tei_recipes", Component.translatable("tei.pack.tei_recipes"), true, Component.translatable("tei.pack.tei_recipes.tip")
            );
            this.entries.add(teiHead);
            PackConfigScreen.Entry teiLast = null;

            for (String src : TeiConfig.TEI_RECIPE_SOURCES) {
               net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.parse(src);
               PackConfigScreen.BoolRow row = new PackConfigScreen.BoolRow(
                  Component.translatable("tei.pack.tei_recipes." + id.getPath()),
                  Component.literal(src).withStyle(ChatFormatting.GRAY),
                  () -> !TeiConfig.isTeiRecipesDisabled(id),
                  v -> TeiConfig.setTeiRecipesDisabled(id, !v)
               );
               row.connector = true;
               this.add(row, teiHead);
               teiLast = row;
            }

            if (teiLast != null) {
               teiLast.endGroup = true;
            }

            this.addMultiblocks();
            PackConfigScreen.Header orderHead = new PackConfigScreen.Header(
               "category_order", Component.translatable("tei.pack.category_order"), true, Component.translatable("tei.pack.category_order.tip")
            );
            this.entries.add(orderHead);
            List<TeiCategory> current = IndexManager.get().categories();
            List<net.minecraft.resources.ResourceLocation> currentIds = current.stream().map(TeiCategory::id).toList();
            PackConfigScreen.Entry orderLast = null;

            for (int i = 0; i < current.size(); i++) {
               PackConfigScreen.OrderRow row = new PackConfigScreen.OrderRow(current.get(i), currentIds, i > 0, i < current.size() - 1);
               row.connector = true;
               this.add(row, orderHead);
               orderLast = row;
            }

            if (!TeiConfig.CATEGORY_ORDER.get().isEmpty()) {
               PackConfigScreen.ButtonRow reset = new PackConfigScreen.ButtonRow(Component.translatable("tei.pack.category_order.reset"), () -> {
                  TeiConfig.resetCategoryOrder();
                  this.rebuild();
               });
               reset.connector = true;
               this.add(reset, orderHead);
               orderLast = reset;
            }

            if (orderLast != null) {
               orderLast.endGroup = true;
            }

            TreeMap<String, List<TeiCategory>> byMod = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

            for (TeiCategory c : IndexManager.get().categories()) {
               byMod.computeIfAbsent(TooltipHandler.categoryMod(c), k -> new ArrayList<>()).add(c);
            }

            if (byMod.isEmpty()) {
               this.add(new PackConfigScreen.InfoRow(Component.translatable("tei.pack.categories.empty"), null), null);
            }

            for (Map.Entry<String, List<TeiCategory>> e : byMod.entrySet()) {
               PackConfigScreen.Header h = new PackConfigScreen.Header("categories." + e.getKey(), Component.literal(e.getKey()), true, null);
               this.entries.add(h);
               e.getValue().sort(Comparator.comparing(cx -> cx.title().getString(), String.CASE_INSENSITIVE_ORDER));
               PackConfigScreen.Entry last = null;

               for (TeiCategory c : e.getValue()) {
                  PackConfigScreen.BoolRow row = new PackConfigScreen.BoolRow(
                     c.title(),
                     Component.literal(c.id().toString()).withStyle(ChatFormatting.GRAY),
                     () -> !TeiConfig.isHidden(c.id()),
                     v -> TeiConfig.setHidden(c.id(), !v)
                  );
                  row.connector = true;
                  this.add(row, h);
                  last = row;
               }

               if (last != null) {
                  last.endGroup = true;
               }
            }
            break;
         case DEV:
            this.dev("dev.dev_mode", TeiConfig.DEV_MODE);
            this.dev("dev.log_untranslated_tags", TeiConfig.LOG_UNTRANSLATED_TAGS);
            this.dev("dev.log_non_tag_ingredients", TeiConfig.LOG_NON_TAG_INGREDIENTS);
            this.dev("dev.show_recipe_ids", TeiConfig.SHOW_RECIPE_IDS);
            this.dev("dev.show_recipe_decorators", TeiConfig.SHOW_RECIPE_DECORATORS);
            this.dev("dev.highlight_defaulted", TeiConfig.HIGHLIGHT_DEFAULTED);
            this.dev("dev.highlight_exclusion_areas", TeiConfig.HIGHLIGHT_EXCLUSION_AREAS);
      }
   }

   private void dev(String id, TeiConfigSpec.BooleanValue v) {
      this.add(
         new PackConfigScreen.BoolRow(Component.translatable("tei.config." + id), Component.translatable("tei.config.tooltip." + id), v::get, v::set), null
      );
   }

   protected void init() {
      this.setFocusedWidget(null);
      this.rowW = Math.min(400, this.width - 60);
      this.rowX = (this.width - this.rowW) / 2;
      this.listTop = 48;
      this.listBottom = this.height - 46;
      this.buildEntries();
      PackConfigScreen.Tab[] tabs = PackConfigScreen.Tab.values();
      int tw = (this.rowW + 4) / tabs.length;

      for (int i = 0; i < tabs.length; i++) {
         PackConfigScreen.Tab t = tabs[i];
         Button b = (Button)this.addRenderableWidget(Button.builder(t.title(), xx -> {
            this.tab = t;
            lastTab = t;
            this.scroll = 0.0;
            this.status = null;
            this.rebuildWidgets();
         }).bounds(this.rowX - 2 + i * tw, 22, tw - 4, 20).build());
         b.active = t != this.tab;
      }

      int w = Math.min(400, this.width - 40) / 3 * 3;
      int x = (this.width - w) / 2;
      int bw = w / 3 - 4;
      this.addRenderableWidget(
         Button.builder(Component.translatable("tei.pack.client_settings"), b -> this.minecraft.setScreen(new TeiConfigScreen(this)))
            .bounds(x + 2, this.height - 28, bw, 20)
            .build()
      );
      this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.cancel()).bounds(x + 2 + w / 3, this.height - 28, bw, 20).build());
      this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.done()).bounds(x + 2 + 2 * w / 3, this.height - 28, bw, 20).build());
   }

   private void setFocusedWidget(@Nullable AbstractWidget w) {
      if (this.focusedWidget != null && this.focusedWidget != w) {
         this.focusedWidget.setFocused(false);
      }

      this.focusedWidget = w;
      if (w != null) {
         w.setFocused(true);
      }
   }

   private void done() {
      dev.lorp.tei.plugin.external.CatalogPlugin.rebuildLiveViews();
      List<Path> written = new ArrayList<>();

      try {
         List<Object[]> writes = new ArrayList<>();

         for (PackConfigScreen.FileModel f : this.files) {
            if (f.error == null) {
               JsonObject json = buildFile(f);
               if (!json.equals(f.baseline)) {
                  writes.add(new Object[]{TeiGroups.configDir().resolve(f.fileName), json});
               }
            }
         }

         if (this.hiddenError == null) {
            JsonObject json = this.buildHidden();
            if (!json.equals(this.hiddenBaseline)) {
               writes.add(new Object[]{TeiGroups.hiddenFile(), json});
            }
         }

         for (Object[] w : writes) {
            Path p = (Path)w[0];
            ConfigIO.writeAtomic(p, PRETTY.toJson((JsonElement)w[1]) + "\n");
            written.add(p);
         }
      } catch (PackConfigScreen.BadInput var6) {
         this.status = var6.message.copy().withStyle(ChatFormatting.RED);
         return;
      } catch (Exception var7) {
         TrulyEnoughItems.LOGGER.error("[TEI] Could not save pack settings", var7);
         this.status = Component.translatable("tei.pack.error.write", new Object[]{String.valueOf(var7.getMessage())}).withStyle(ChatFormatting.RED);
         if (!written.isEmpty()) {
            TeiGroups.reloadConfig();
         }

         return;
      }

      if (!written.isEmpty()) {
         TeiGroups.reloadConfig();
      }

      TeiConfig.SPEC.save();
      TeiGlobalConfig.save();
      this.minecraft.setScreen(this.parent);
   }

   private boolean changed(TeiConfigSpec.ConfigValue<?> v) {
      return !java.util.Objects.equals(v.get(), this.ownedOriginals.get(this.owned.indexOf(v)));
   }

   private void addMultiblocks() {
      Map<net.minecraft.resources.ResourceLocation, Component> known = dev.lorp.tei.plugin.multiblock.MultiblockPlugin.known();
      if (known.isEmpty()) {
         return;
      }

      PackConfigScreen.Header head = new PackConfigScreen.Header(
         "multiblocks", Component.translatable("tei.pack.multiblocks"), true, Component.translatable("tei.pack.multiblocks.tip")
      );
      this.entries.add(head);
      List<net.minecraft.resources.ResourceLocation> ids = known.keySet().stream().sorted().toList();
      PackConfigScreen.Entry last = null;

      for (net.minecraft.resources.ResourceLocation id : ids) {
         PackConfigScreen.BoolRow row = new PackConfigScreen.BoolRow(
            known.get(id),
            Component.literal(id.toString()).withStyle(ChatFormatting.GRAY),
            () -> !TeiConfig.isMultiblockHidden(id),
            v -> TeiConfig.setMultiblockHidden(id, ids, !v)
         );
         row.connector = true;
         this.add(row, head);
         last = row;
      }

      last.endGroup = true;
   }

   private void cancel() {
      boolean sourcesChanged = this.changed(TeiConfig.DISABLED_TEI_RECIPES) || this.changed(TeiConfig.HIDDEN_MULTIBLOCKS);

      for (int i = 0; i < this.owned.size(); i++) {
         restoreOne(this.owned.get(i), this.ownedOriginals.get(i));
      }

      if (sourcesChanged) {
         IndexManager.markDirty();
      }

      TeiConfig.SPEC.save();
      TeiGlobalConfig.save();
      this.minecraft.setScreen(this.parent);
   }

   private static <T> void restoreOne(TeiConfigSpec.ConfigValue<T> v, Object original) {
      v.set((T)original);
   }

   public void onClose() {
      this.done();
   }

   private boolean visible(PackConfigScreen.Entry e) {
      return e.owner == null || !e.owner.collapsed;
   }

   private int contentHeight() {
      int h = 0;

      for (PackConfigScreen.Entry e : this.entries) {
         if (this.visible(e)) {
            h += e.height() + 4;
         }
      }

      return h;
   }

   private int maxScroll() {
      return Math.max(0, this.contentHeight() - (this.listBottom - this.listTop - 4) + 40);
   }

   private void scrollTo(double my) {
      int max = this.maxScroll();
      int track = this.listBottom - this.listTop;
      int thumb = Math.max(16, track * track / (max + track));
      this.scroll = Mth.clamp((my - (double)this.listTop - (double)thumb / 2.0) / (double)Math.max(1, track - thumb) * (double)max, 0.0, (double)max);
   }

   public void render(GuiGraphics g, int mx, int my, float pt) {
      super.render(g, mx, my, pt);
      TeiConfigScreen.drawTitle(g, this.font, this.width / 2, 8);
      g.fill(0, this.listTop - 2, this.width, this.listTop - 1, 1442840575);
      g.fill(0, this.listBottom + 1, this.width, this.listBottom + 2, 1442840575);
      int maxScroll = this.maxScroll();
      this.scroll = Mth.clamp(this.scroll, 0.0, (double)maxScroll);
      g.enableScissor(0, this.listTop, this.width, this.listBottom);
      int y = this.listTop + 4 - (int)this.scroll;
      boolean inList = my >= this.listTop && my < this.listBottom;

      for (PackConfigScreen.Entry e : this.entries) {
         if (this.visible(e)) {
            if (e instanceof PackConfigScreen.GroupCard c) {
               c.lastY = y;
            }

            if (y + e.height() >= this.listTop && y <= this.listBottom) {
               e.render(g, this.rowX + 2, y, this.rowW - 3, inList ? mx : -1000, inList ? my : -1000, pt);
            }

            y += e.height() + 4;
         }
      }

      g.disableScissor();
      if (maxScroll > 0) {
         int track = this.listBottom - this.listTop;
         int thumb = Math.max(16, track * track / (maxScroll + track));
         int ty = this.listTop + (int)((double)(track - thumb) * this.scroll / (double)maxScroll);
         int sx = this.rowX + this.rowW + 6;
         g.fill(sx, this.listTop, sx + 6, this.listBottom, -16777216);
         g.fill(sx, ty, sx + 6, ty + thumb, -8355712);
         g.fill(sx, ty, sx + 5, ty + thumb - 1, -4144960);
      }

      if (this.status != null) {
         TeiDraw.fitCentered(g, this.font, this.status, this.width / 2, this.height - 41, Math.min(400, this.width - 40));
      }

      if (!this.draggingBar) {
         PackConfigScreen.Entry hovered = this.entryAt((double)mx, (double)my);
         Component tip = hovered == null ? null : hovered.tooltip(mx, my);
         if (tip != null) {
            List<FormattedCharSequence> lines = new ArrayList<>();

            for (String line : tip.getString().split("\n")) {
               lines.addAll(this.font.split(Component.literal(line).withStyle(tip.getStyle()), Math.min(this.width / 2 - 16, 240)));
            }

            if (!lines.isEmpty()) {
               g.renderTooltip(this.font, lines, mx, my);
            }
         }
      }
   }

   @Nullable
   private PackConfigScreen.Entry entryAt(double mx, double my) {
      if (!(my < (double)this.listTop) && !(my >= (double)this.listBottom)) {
         int y = this.listTop + 4 - (int)this.scroll;

         for (PackConfigScreen.Entry e : this.entries) {
            if (this.visible(e)) {
               if (my >= (double)y && my < (double)(y + e.height()) && mx >= (double)this.rowX && mx < (double)(this.rowX + this.rowW + 4)) {
                  return e;
               }

               y += e.height() + 4;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static boolean isText(AbstractWidget w) {
      return w instanceof EditBox || w instanceof MultiLineEditBox;
   }

   public boolean mouseClicked(double mx, double my, int button) {
      int sx = this.rowX + this.rowW + 6;
      if (button == 0 && this.maxScroll() > 0 && mx >= (double)sx && mx < (double)(sx + 6) && my >= (double)this.listTop && my < (double)this.listBottom) {
         this.setFocusedWidget(null);
         this.draggingBar = true;
         this.scrollTo(my);
         return true;
      } else if (my >= (double)this.listTop && my < (double)this.listBottom) {
         PackConfigScreen.Entry e = this.entryAt(mx, my);
         if (e != null) {
            for (AbstractWidget w : e.widgets()) {
               if (button == 1 && w instanceof EditBox box && box.isMouseOver(mx, my)) {
                  box.setValue("");
                  this.setFocusedWidget(box);
                  return true;
               }

               if (w.mouseClicked(mx, my, button)) {
                  this.setFocusedWidget(isText(w) ? w : null);
                  return true;
               }
            }

            this.setFocusedWidget(null);
            if (e.mouseClicked(mx, my, button)) {
               return true;
            }
         } else {
            this.setFocusedWidget(null);
         }

         return true;
      } else {
         this.setFocusedWidget(null);
         return super.mouseClicked(mx, my, button);
      }
   }

   public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
      if (this.draggingBar) {
         this.scrollTo(my);
         return true;
      } else {
         return this.focusedWidget != null && this.focusedWidget.mouseDragged(mx, my, button, dx, dy) ? true : super.mouseDragged(mx, my, button, dx, dy);
      }
   }

   public boolean mouseReleased(double mx, double my, int button) {
      if (this.draggingBar) {
         this.draggingBar = false;
         return true;
      } else {
         if (this.focusedWidget != null) {
            this.focusedWidget.mouseReleased(mx, my, button);
         }

         return super.mouseReleased(mx, my, button);
      }
   }

   public boolean mouseScrolled(double mx, double my, double dx, double dy) {
      if (this.entryAt(mx, my) instanceof PackConfigScreen.GroupCard c
         && c.entriesBox.isMouseOver(mx, my)
         && c.entriesBox.getInnerHeight() + 8 > c.entriesBox.getHeight()) {
         return c.entriesBox.mouseScrolled(mx, my, dx, dy);
      }

      this.scroll -= dy * 20.0;
      return true;
   }

   public boolean keyPressed(int key, int scan, int mods) {
      if (this.focusedWidget != null) {
         if (key == 256) {
            this.setFocusedWidget(null);
            return true;
         } else {
            this.focusedWidget.keyPressed(key, scan, mods);
            return true;
         }
      } else {
         return super.keyPressed(key, scan, mods);
      }
   }

   public boolean charTyped(char c, int mods) {
      return this.focusedWidget != null ? this.focusedWidget.charTyped(c, mods) : super.charTyped(c, mods);
   }

   private static final class BadInput extends Exception {
      final Component message;

      BadInput(Component message) {
         super(message.getString(), null, false, false);
         this.message = message;
      }
   }

   private final class BoolRow extends PackConfigScreen.Entry {
      final Component name;
      @Nullable
      final Component tip;
      final Supplier<Boolean> get;
      final Button button;

      BoolRow(Component name, @Nullable Component tip, Supplier<Boolean> get, Consumer<Boolean> set) {
         this.name = name;
         this.tip = tip;
         this.get = get;
         this.button = Button.builder(PackConfigScreen.boolText(get.get()), b -> {
            set.accept(!get.get());
            b.setMessage(PackConfigScreen.boolText(get.get()));
         }).size(150, 20).build();
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         int cx = this.frame(g, x, y, w);
         TeiDraw.fit(g, PackConfigScreen.this.font, this.name, cx + 6, y + 6, x + w - cx - 150 - 12, -1, false);
         this.button.setPosition(x + w - 150, y);
         this.button.render(g, mx, my, pt);
      }

      @Override
      List<AbstractWidget> widgets() {
         return List.of(this.button);
      }

      @Nullable
      @Override
      Component tooltip(int mx, int my) {
         return this.tip;
      }
   }

   private final class OrderRow extends PackConfigScreen.Entry {
      final TeiCategory category;
      final Button up;
      final Button down;

      OrderRow(TeiCategory category, List<net.minecraft.resources.ResourceLocation> order, boolean canUp, boolean canDown) {
         this.category = category;
         this.up = Button.builder(Component.literal("\u25b2"), b -> this.move(order, -1)).size(20, 20).build();
         this.down = Button.builder(Component.literal("\u25bc"), b -> this.move(order, 1)).size(20, 20).build();
         this.up.active = canUp;
         this.down.active = canDown;
      }

      private void move(List<net.minecraft.resources.ResourceLocation> order, int delta) {
         TeiConfig.moveCategory(order, this.category.id(), delta);
         PackConfigScreen.this.rebuild();
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         int cx = this.frame(g, x, y, w);
         TeiDraw.fit(g, PackConfigScreen.this.font, this.category.title(), cx + 6, y + 6, x + w - cx - 44 - 12, -1, false);
         this.up.setPosition(x + w - 42, y);
         this.down.setPosition(x + w - 20, y);
         this.up.render(g, mx, my, pt);
         this.down.render(g, mx, my, pt);
      }

      @Override
      List<AbstractWidget> widgets() {
         return List.of(this.up, this.down);
      }

      @Nullable
      @Override
      Component tooltip(int mx, int my) {
         return Component.literal(this.category.id().toString());
      }
   }

   private final class ButtonRow extends PackConfigScreen.Entry {
      final Button button;

      ButtonRow(Component text, Runnable action) {
         this.button = Button.builder(text, b -> action.run()).size(150, 20).build();
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.button.setPosition(x + w / 2 - 75, y);
         this.button.render(g, mx, my, pt);
      }

      @Override
      List<AbstractWidget> widgets() {
         return List.of(this.button);
      }
   }

   private abstract class Entry {
      @Nullable
      PackConfigScreen.Header owner;
      boolean connector;
      boolean endGroup;

      int height() {
         return 20;
      }

      abstract void render(GuiGraphics var1, int var2, int var3, int var4, int var5, int var6, float var7);

      List<AbstractWidget> widgets() {
         return List.of();
      }

      boolean mouseClicked(double mx, double my, int button) {
         return false;
      }

      @Nullable
      Component tooltip(int mx, int my) {
         return null;
      }

      int frame(GuiGraphics g, int x, int y, int w) {
         int h = this.height();
         if (this.connector) {
            g.fill(x + 4, y + h / 2 - 1, x + 10, y + h / 2 + 1, -1);
            if (this.endGroup) {
               g.fill(x + 2, y - 4, x + 4, y + h / 2 + 1, -1);
            } else {
               g.fill(x + 2, y - 4, x + 4, y + h, -1);
            }

            x += 10;
         }

         g.fill(x, y, x + w - (this.connector ? 10 : 0), y + h, 1711276032);
         return x;
      }
   }

   private static final class FileModel {
      final String fileName;
      final List<PackConfigScreen.GroupModel> groups = new ArrayList<>();
      final JsonObject rootExtra = new JsonObject();
      @Nullable
      String error;
      @Nullable
      JsonElement baseline;
      int added;

      FileModel(String fileName) {
         this.fileName = fileName;
      }

      String base() {
         return this.fileName.endsWith(".json") ? this.fileName.substring(0, this.fileName.length() - 5) : this.fileName;
      }
   }

   private final class GroupCard extends PackConfigScreen.Entry {
      final PackConfigScreen.GroupModel model;
      final EditBox idBox;
      final EditBox nameBox;
      final Button perItem;
      final Button delete;
      final MultiLineEditBox entriesBox;
      int lastY;

      GroupCard(PackConfigScreen.FileModel file, PackConfigScreen.GroupModel model) {
         this.model = model;
         int control = this.controlWidth();
         this.idBox = PackConfigScreen.this.editBox(control - 26, model.id, 256, s -> model.id = s);
         this.idBox.setHint(Component.literal("tei:" + file.base()).withStyle(ChatFormatting.DARK_GRAY));
         this.nameBox = PackConfigScreen.this.editBox(control - 2, model.name, 1024, s -> model.name = s);
         this.nameBox.setHint(Component.literal("group.mymod.ores").withStyle(ChatFormatting.DARK_GRAY));
         this.perItem = Button.builder(PackConfigScreen.boolText(model.perItem), b -> {
            model.perItem = !model.perItem;
            b.setMessage(PackConfigScreen.boolText(model.perItem));
         }).size(Math.min(150, control), 20).build();
         this.delete = PackConfigScreen.deleteButton(() -> {
            file.groups.remove(model);
            PackConfigScreen.this.rebuild();
         });
         this.entriesBox = new MultiLineEditBox(
            PackConfigScreen.this.font,
            0,
            0,
            control - 10,
            26,
            Component.literal("minecraft:stone, #c:ores").withStyle(ChatFormatting.DARK_GRAY),
            Component.empty()
         );
         this.entriesBox.setValue(model.entries);
         this.entriesBox.setValueListener(s -> model.entries = s);
      }

      int controlWidth() {
         return PackConfigScreen.this.rowW - 3 - 84 - 4;
      }

      int boxHeight() {
         int lines = Mth.clamp(this.entriesBox.getInnerHeight() / 9, 2, 10);
         return lines * 9 + 8;
      }

      @Override
      int height() {
         return 88 + this.boxHeight() + 4;
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         g.fill(x, y, x + w, y + this.height(), 1711276032);
         int cx = x + 84;
         int cr = x + w - 4;
         this.label(g, "id", x, y);
         this.idBox.setPosition(cx + 1, y + 1);
         this.idBox.render(g, mx, my, pt);
         this.delete.setPosition(cr - 20, y);
         this.delete.render(g, mx, my, pt);
         this.label(g, "name", x, y + 22);
         this.nameBox.setPosition(cx + 1, y + 22 + 1);
         this.nameBox.render(g, mx, my, pt);
         this.label(g, "translation", x, y + 44);
         TeiDraw.fit(g, PackConfigScreen.this.font, PackConfigScreen.translation(this.model.name), cx + 2, y + 44 + 6, cr - cx - 4, -1, false);
         this.label(g, "per_item", x, y + 66);
         this.perItem.setPosition(cx, y + 66);
         this.perItem.render(g, mx, my, pt);
         this.label(g, "entries", x, y + 88);
         this.entriesBox.setHeight(this.boxHeight());
         this.entriesBox.setPosition(cx + 1, y + 88 + 1);
         this.entriesBox.render(g, mx, my, pt);
      }

      void label(GuiGraphics g, String id, int x, int y) {
         TeiDraw.fit(g, PackConfigScreen.this.font, Component.translatable("tei.pack.groups." + id), x + 6, y + 6, 74, -1, false);
      }

      @Override
      List<AbstractWidget> widgets() {
         return List.of(this.idBox, this.delete, this.nameBox, this.perItem, this.entriesBox);
      }

      @Nullable
      @Override
      Component tooltip(int mx, int my) {
         if (this.delete.isMouseOver((double)mx, (double)my)) {
            return Component.translatable("tei.pack.groups.delete");
         } else if (mx >= PackConfigScreen.this.rowX + 2 + 84) {
            return null;
         } else {
            for (int i = 0; i < 5; i++) {
               if (my < this.lastY + (i + 1) * 22 || i == 4) {
                  return Component.translatable("tei.pack.groups." + List.of("id", "name", "translation", "per_item", "entries").get(i) + ".tooltip");
               }
            }

            return null;
         }
      }
   }

   private static final class GroupModel {
      @Nullable
      final JsonObject original;
      String id;
      String name;
      String entries;
      boolean perItem;

      GroupModel(@Nullable JsonObject original, String id, String name, boolean perItem, String entries) {
         this.original = original;
         this.id = id;
         this.name = name;
         this.perItem = perItem;
         this.entries = entries;
      }
   }

   private final class Header extends PackConfigScreen.Entry {
      final String id;
      final Component name;
      final boolean subGroup;
      @Nullable
      final Component tip;
      boolean collapsed;

      Header(String id, Component name, boolean subGroup, @Nullable Component tip) {
         this.id = id;
         this.name = name;
         this.subGroup = subGroup;
         this.tip = tip;
         this.collapsed = PackConfigScreen.this.collapsedIds.contains(id);
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         boolean hovered = PackConfigScreen.in((double)mx, (double)my, x, y, w, 20);
         if (this.subGroup) {
            TeiDraw.fit(g, PackConfigScreen.this.font, this.name, x + 20, y + 6, w - 24, -1, false);
            if (hovered || this.collapsed) {
               g.drawString(PackConfigScreen.this.font, this.collapsed ? "[+]" : "[-]", x, y + 6, -1);
            }
         } else {
            int tw = Math.min(PackConfigScreen.this.font.width(this.name), w - 60);
            TeiDraw.fit(g, PackConfigScreen.this.font, this.name, x + w / 2 - tw / 2, y + 6, w - 60, -1, false);
            if (hovered || this.collapsed) {
               g.drawString(PackConfigScreen.this.font, this.collapsed ? "[+]" : "[-]", x + w / 2 - tw / 2 - 20, y + 6, -1);
            }
         }
      }

      @Override
      boolean mouseClicked(double mx, double my, int button) {
         this.collapsed = !this.collapsed;
         if (this.collapsed) {
            PackConfigScreen.this.collapsedIds.add(this.id);
         } else {
            PackConfigScreen.this.collapsedIds.remove(this.id);
         }

         PackConfigScreen.this.click();
         return true;
      }

      @Nullable
      @Override
      Component tooltip(int mx, int my) {
         return this.tip;
      }
   }

   private final class HiddenRow extends PackConfigScreen.Entry {
      final EditBox box;
      final Button delete;

      HiddenRow(int index) {
         this.box = PackConfigScreen.this.editBox(10, PackConfigScreen.this.hidden.get(index), 2048, s -> {
            if (index < PackConfigScreen.this.hidden.size()) {
               PackConfigScreen.this.hidden.set(index, s);
            }
         });
         this.box.setHint(Component.literal("minecraft:barrier, #c:ores").withStyle(ChatFormatting.DARK_GRAY));
         this.delete = PackConfigScreen.deleteButton(() -> {
            if (index < PackConfigScreen.this.hidden.size()) {
               PackConfigScreen.this.hidden.remove(index);
            }

            PackConfigScreen.this.rebuild();
         });
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         g.fill(x, y, x + w, y + 20, 1711276032);
         this.box.setWidth(w - 4 - 24 - 2);
         this.box.setPosition(x + 3, y + 1);
         this.box.render(g, mx, my, pt);
         this.delete.setPosition(x + w - 4 - 20, y);
         this.delete.render(g, mx, my, pt);
      }

      @Override
      List<AbstractWidget> widgets() {
         return List.of(this.box, this.delete);
      }

      @Nullable
      @Override
      Component tooltip(int mx, int my) {
         return this.delete.isMouseOver((double)mx, (double)my) ? Component.translatable("tei.pack.hidden.delete") : null;
      }
   }

   private final class InfoRow extends PackConfigScreen.Entry {
      final Component text;
      @Nullable
      final Component tip;

      InfoRow(Component text, @Nullable Component tip) {
         this.text = text;
         this.tip = tip;
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         TeiDraw.fit(g, PackConfigScreen.this.font, this.text, x + 6, y + 6, w - 12, -6250336, false);
      }

      @Nullable
      @Override
      Component tooltip(int mx, int my) {
         return this.tip;
      }
   }

   private final class NewFileRow extends PackConfigScreen.Entry {
      final EditBox box = PackConfigScreen.this.editBox(10, PackConfigScreen.this.newFileName, 64, s -> PackConfigScreen.this.newFileName = s);
      final Button add;

      NewFileRow() {
         this.box.setFilter(s -> s.matches("[A-Za-z0-9_.\\-]*"));
         this.box.setHint(Component.literal("mymod").withStyle(ChatFormatting.DARK_GRAY));
         this.add = Button.builder(Component.translatable("tei.pack.groups.add_file"), b -> PackConfigScreen.this.addFile()).size(60, 20).build();
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         g.fill(x, y, x + w, y + 20, 1711276032);
         TeiDraw.fit(g, PackConfigScreen.this.font, Component.translatable("tei.pack.groups.new_file"), x + 6, y + 6, 74, -1, false);
         this.box.setWidth(w - 84 - 4 - 64 - 2);
         this.box.setPosition(x + 84 + 1, y + 1);
         this.box.render(g, mx, my, pt);
         this.add.setPosition(x + w - 4 - 60, y);
         this.add.render(g, mx, my, pt);
      }

      @Override
      List<AbstractWidget> widgets() {
         return List.of(this.box, this.add);
      }

      @Nullable
      @Override
      Component tooltip(int mx, int my) {
         return Component.translatable("tei.pack.groups.new_file.tooltip");
      }
   }

   private static enum Tab {
      GROUPS,
      HIDDEN,
      CATEGORIES,
      DEV;

      Component title() {
         return Component.translatable("tei.pack.tab." + this.name().toLowerCase(Locale.ROOT));
      }
   }
}
