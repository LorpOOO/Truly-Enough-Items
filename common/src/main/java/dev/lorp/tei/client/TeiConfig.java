package dev.lorp.tei.client;

import dev.lorp.tei.config.TeiConfigSpec;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class TeiConfig {
   public static final TeiConfigSpec SPEC;
   private static final List<TeiConfigSpec.ConfigValue<?>> VALUES = new ArrayList<>();
   private static final List<Runnable> RESETS = new ArrayList<>();
   public static final TeiConfigSpec.BooleanValue SHOW_ITEM_LIST;
   public static final TeiConfigSpec.BooleanValue SHOW_FAVORITES;
   public static final TeiConfigSpec.BooleanValue SHOW_FOLDER_NAMES;
   public static final TeiConfigSpec.BooleanValue SHOW_MOBS;
   public static final TeiConfigSpec.BooleanValue COLLAPSE_STACKS;
   public static final TeiConfigSpec.IntValue MAX_COLUMNS;
   public static final TeiConfigSpec.BooleanValue LEFT_CLICK_SHOWS_RECIPES;
   public static final TeiConfigSpec.BooleanValue SHOW_RAW_MATERIALS;
   public static final TeiConfigSpec.BooleanValue SHOW_RECIPE_IDS;
   public static final TeiConfigSpec.ConfigValue<List<? extends String>> HIDDEN_CATEGORIES;
   public static final TeiConfigSpec.ConfigValue<List<? extends String>> DISABLED_TEI_RECIPES;
   public static final TeiConfigSpec.ConfigValue<List<? extends String>> CATEGORY_ORDER;
   public static final TeiConfigSpec.ConfigValue<List<? extends String>> HIDDEN_MULTIBLOCKS;
   public static final TeiConfigSpec.BooleanValue LOOKUP_FLUID_CONTENTS;
   public static final TeiConfigSpec.BooleanValue HIDE_RECIPES_WITH_HIDDEN_ITEMS;
   public static final TeiConfigSpec.BooleanValue MERGE_IDENTICAL_RECIPES;
   public static final TeiConfigSpec.BooleanValue CRAFTABLE_RECIPES_FIRST;
   public static final TeiConfigSpec.BooleanValue BOOKMARKED_RECIPES_FIRST;
   public static final TeiConfigSpec.BooleanValue INGREDIENTS_SUMMARY;
   public static final TeiConfigSpec.BooleanValue CYCLE_INGREDIENTS;
   public static final TeiConfigSpec.EnumValue<TeiConfig.RecipeBookAction> RECIPE_BOOK_ACTION;
   public static final TeiConfigSpec.EnumValue<TeiConfig.ItemListSort> ITEM_LIST_SORT;
   public static final TeiConfigSpec.BooleanValue ITEM_LIST_SCROLLING;
   public static final TeiConfigSpec.BooleanValue ITEM_LIST_SORT_DESCENDING;
   public static final TeiConfigSpec.EnumValue<TeiConfig.CheatMode> CHEAT_MODE;
   public static final TeiConfigSpec.BooleanValue RECIPE_SYNC_WARNING;
   public static final TeiConfigSpec.ConfigValue<String> GIVE_COMMAND;
   public static final TeiConfigSpec.EnumValue<TeiConfig.HelpLevel> HELP_LEVEL;
   public static final TeiConfigSpec.EnumValue<TeiConfig.IndexSource> INDEX_SOURCE;
   public static final TeiConfigSpec.EnumValue<TeiConfig.SidebarSide> SEARCH_SIDEBAR;
   public static final TeiConfigSpec.EnumValue<TeiConfig.SearchMode> SEARCH_TOOLTIP_BY_DEFAULT;
   public static final TeiConfigSpec.EnumValue<TeiConfig.SearchMode> SEARCH_MOD_NAME_BY_DEFAULT;
   public static final TeiConfigSpec.EnumValue<TeiConfig.SearchMode> SEARCH_TAGS_BY_DEFAULT;
   public static final TeiConfigSpec.EnumValue<TeiConfig.EffectLocation> EFFECT_LOCATION;
   public static final TeiConfigSpec.BooleanValue SHOW_HOVER_OVERLAY;
   public static final TeiConfigSpec.BooleanValue APPEND_MOD_ID;
   public static final TeiConfigSpec.BooleanValue APPEND_ITEM_MOD_ID;
   public static final TeiConfigSpec.BooleanValue MISCRAFT_PREVENTION;
   public static final TeiConfigSpec.EnumValue<TeiConfig.FluidUnit> FLUID_UNIT;
   public static final TeiConfigSpec.BooleanValue CENTER_SEARCH_BAR;
   public static final TeiConfigSpec.EnumValue<TeiConfig.SearchBarPosition> SEARCH_BAR_POSITION;
   public static final TeiConfigSpec.BooleanValue MIRROR_SIDEBARS;
   public static final TeiConfigSpec.EnumValue<TeiConfig.SidebarType> SEARCH_SIDEBAR_FOCUS;
   public static final TeiConfigSpec.EnumValue<TeiConfig.SidebarType> EMPTY_SEARCH_SIDEBAR_FOCUS;
   public static final TeiConfigSpec.EnumValue<TeiConfig.ButtonVisibility> CONFIG_BUTTON_VISIBILITY;
   public static final TeiConfigSpec.EnumValue<TeiConfig.ButtonVisibility> RECIPE_TREE_BUTTON_VISIBILITY;
   public static final TeiConfigSpec.IntValue MAXIMUM_RECIPE_SCREEN_HEIGHT;
   public static final TeiConfigSpec.EnumValue<TeiConfig.RecipePageMode> RECIPE_PAGE_MODE;
   public static final TeiConfigSpec.IntValue MINIMUM_RECIPE_SCREEN_WIDTH;
   public static final TeiConfigSpec.IntValue RECIPE_COLUMNS;
   public static final TeiConfigSpec.IntValue VERTICAL_MARGIN;
   public static final TeiConfigSpec.EnumValue<TeiConfig.SidebarSide> WORKSTATION_LOCATION;
   public static final TeiConfigSpec.BooleanValue RECIPE_DEFAULT_BUTTON;
   public static final TeiConfigSpec.BooleanValue RECIPE_TREE_BUTTON;
   public static final TeiConfigSpec.BooleanValue RECIPE_FILL_BUTTON;
   public static final TeiConfigSpec.BooleanValue RECIPE_SCREENSHOT_BUTTON;
   public static final TeiConfigSpec.IntValue RECIPE_SCREENSHOT_SCALE;
   public static final TeiConfig.Sidebar LEFT_SIDEBAR;
   public static final TeiConfig.Sidebar RIGHT_SIDEBAR;
   public static final TeiConfig.Sidebar TOP_SIDEBAR;
   public static final TeiConfig.Sidebar BOTTOM_SIDEBAR;
   public static final TeiConfigSpec.BooleanValue DEV_MODE;
   public static final TeiConfigSpec.BooleanValue LOG_UNTRANSLATED_TAGS;
   public static final TeiConfigSpec.BooleanValue LOG_NON_TAG_INGREDIENTS;
   public static final TeiConfigSpec.BooleanValue SHOW_RECIPE_DECORATORS;
   public static final TeiConfigSpec.BooleanValue HIGHLIGHT_DEFAULTED;
   public static final TeiConfigSpec.BooleanValue HIGHLIGHT_EXCLUSION_AREAS;
   public static final TeiConfigSpec.EnumValue<TeiConfig.BookmarkPosition> BOOKMARK_ADD_POSITION;
   public static final TeiConfigSpec.BooleanValue SMOOTH_SCROLLING;
   public static final TeiConfigSpec.IntValue SMOOTH_SCROLL_RATE;
   public static final TeiConfigSpec.ConfigValue<List<? extends String>> CRAFTABLES_CATEGORIES;
   public static final TeiConfigSpec.BooleanValue CHEAT_TO_HOTBAR;
   public static final TeiConfigSpec.BooleanValue SHOW_SEARCH_ALIASES;
   public static final TeiConfigSpec.BooleanValue SHOW_CREATIVE_TAB_NAMES;
   public static final TeiConfigSpec.BooleanValue SEARCH_AUTOCOMPLETE;
   public static final TeiConfigSpec.BooleanValue SEARCH_MOD_ALIASES;
   private static TeiConfig.Snapshot startup;

   private TeiConfig() {
   }

   private static void track(TeiConfigSpec.ConfigValue<?> v, Runnable reset) {
      VALUES.add(v);
      RESETS.add(reset);
   }

   private static TeiConfigSpec.BooleanValue bool(TeiConfigSpec.Builder b, String path, boolean def) {
      TeiConfigSpec.BooleanValue v = b.define(path, def);
      track(v, () -> v.set(Boolean.valueOf(def)));
      return v;
   }

   private static TeiConfigSpec.IntValue integer(TeiConfigSpec.Builder b, String path, int def, int min, int max) {
      TeiConfigSpec.IntValue v = b.defineInRange(path, def, min, max);
      track(v, () -> v.set(Integer.valueOf(def)));
      return v;
   }

   private static <E extends Enum<E>> TeiConfigSpec.EnumValue<E> enumValue(TeiConfigSpec.Builder b, String path, E def) {
      TeiConfigSpec.EnumValue<E> v = b.defineEnum(path, def);
      track(v, () -> v.set(def));
      return v;
   }

   private static TeiConfigSpec.ConfigValue<String> string(TeiConfigSpec.Builder b, String path, String def) {
      TeiConfigSpec.ConfigValue<String> v = b.define(path, def, o -> o instanceof String);
      track(v, () -> v.set(def));
      return v;
   }

   public static void resetAll() {
      RESETS.forEach(Runnable::run);
   }

   public static List<TeiConfigSpec.ConfigValue<?>> values() {
      return Collections.unmodifiableList(VALUES);
   }

   static void captureStartup() {
      if (startup == null) {
         startup = snapshot();
      }
   }

   public static TeiConfig.Snapshot startupSnapshot() {
      if (startup == null) {
         captureStartup();
      }

      return startup;
   }

   public static TeiConfig.Snapshot snapshot() {
      return new TeiConfig.Snapshot();
   }

   public static void saveAll() {
      SPEC.save();
      TeiGlobalConfig.save();
   }

   public static boolean isHidden(ResourceLocation category) {
      return HIDDEN_CATEGORIES.get().contains(category.toString());
   }

   public static final List<String> TEI_RECIPE_SOURCES = List.of(
      "tei:vanilla_extra", "tei:villager_trades", "tei:ore_generation", "tei:structures", "tei:effects", "tei:multiblocks", "tei:ftbquests"
   );

   public static boolean isTeiRecipesDisabled(ResourceLocation plugin) {
      return DISABLED_TEI_RECIPES.get().contains(plugin.toString());
   }

   public static void setTeiRecipesDisabled(ResourceLocation plugin, boolean disabled) {
      List<String> list = new ArrayList<>(DISABLED_TEI_RECIPES.get());
      list.remove(plugin.toString());
      if (disabled) {
         list.add(plugin.toString());
      }

      DISABLED_TEI_RECIPES.set(list);
      saveAll();
      dev.lorp.tei.core.IndexManager.markDirty();
   }

   public static boolean isMultiblockHidden(ResourceLocation multiblock) {
      List<? extends String> hidden = HIDDEN_MULTIBLOCKS.get();
      return hidden.contains(multiblock.toString()) || hidden.contains(multiblock.getNamespace() + ":*");
   }

   public static void setMultiblockHidden(ResourceLocation multiblock, List<ResourceLocation> known, boolean hide) {
      List<String> list = new ArrayList<>(HIDDEN_MULTIBLOCKS.get());
      if (!hide && list.remove(multiblock.getNamespace() + ":*")) {
         known.stream().filter(k -> k.getNamespace().equals(multiblock.getNamespace())).map(ResourceLocation::toString).filter(k -> !list.contains(k)).forEach(list::add);
      }

      list.remove(multiblock.toString());
      if (hide) {
         list.add(multiblock.toString());
      }

      HIDDEN_MULTIBLOCKS.set(list);
      saveAll();
      dev.lorp.tei.core.IndexManager.markDirty();
   }

   public static void moveCategory(List<ResourceLocation> current, ResourceLocation id, int delta) {
      List<String> ids = new ArrayList<>();

      for (ResourceLocation c : current) {
         ids.add(c.toString());
      }

      int i = ids.indexOf(id.toString());
      int j = i + delta;
      if (i >= 0 && j >= 0 && j < ids.size()) {
         Collections.swap(ids, i, j);
         CATEGORY_ORDER.set(ids);
         saveAll();
      }
   }

   public static void resetCategoryOrder() {
      CATEGORY_ORDER.set(List.of());
      saveAll();
   }

   public static void setHidden(ResourceLocation category, boolean hidden) {
      List<String> list = new ArrayList<>(HIDDEN_CATEGORIES.get());
      list.remove(category.toString());
      if (hidden) {
         list.add(category.toString());
      }

      HIDDEN_CATEGORIES.set(list);
      saveAll();
   }

   public static String enumName(Enum<?> e) {
      return e.name().toLowerCase(Locale.ROOT).replace('_', '-');
   }

   public static String enumKey(Enum<?> e) {
      String type = e.getDeclaringClass().getSimpleName().replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
      return "tei.config.enum." + type + "." + e.name().toLowerCase(Locale.ROOT);
   }

   public static Component enumText(Enum<?> e) {
      return Component.translatable(enumKey(e));
   }

   private static <E extends Enum<E>> E byName(Class<E> type, String name, E fallback) {
      String n = name.trim().toLowerCase(Locale.ROOT);

      for (E e : (E[])type.getEnumConstants()) {
         if (enumName(e).equals(n)) {
            return e;
         }
      }

      return fallback;
   }

   private static int[] parseInts(String s, int[] fallback) {
      String[] parts = s.split(",");
      if (parts.length != fallback.length) {
         return (int[])fallback.clone();
      } else {
         int[] out = new int[parts.length];

         try {
            for (int i = 0; i < parts.length; i++) {
               out[i] = Integer.parseInt(parts[i].strip());
            }

            return out;
         } catch (NumberFormatException var5) {
            return (int[])fallback.clone();
         }
      }
   }

   private static String joinInts(int[] values) {
      StringBuilder sb = new StringBuilder();

      for (int i = 0; i < values.length; i++) {
         if (i > 0) {
            sb.append(", ");
         }

         sb.append(values[i]);
      }

      return sb.toString();
   }

   public static List<TeiConfig.Sidebar> sidebars() {
      return Collections.unmodifiableList(List.of(LEFT_SIDEBAR, RIGHT_SIDEBAR, TOP_SIDEBAR, BOTTOM_SIDEBAR));
   }

   static {
      TeiConfigSpec.Builder b = new TeiConfigSpec.Builder();
      b.push("itemList");
      SHOW_ITEM_LIST = bool(b, "showItemList", true);
      SHOW_FAVORITES = bool(b, "showFavorites", true);
      SHOW_FOLDER_NAMES = bool(b, "showFolderNames", false);
      SHOW_MOBS = bool(b, "showMobs", true);
      COLLAPSE_STACKS = bool(b, "collapseStacks", true);
      MAX_COLUMNS = integer(b, "maxColumns", 12, 1, 32);
      LEFT_CLICK_SHOWS_RECIPES = bool(b, "leftClickShowsRecipes", true);
      RECIPE_BOOK_ACTION = enumValue(b, "recipeBookAction", TeiConfig.RecipeBookAction.TOGGLE_CRAFTABLES);
      ITEM_LIST_SORT = enumValue(b, "sort", TeiConfig.ItemListSort.CREATIVE);
      ITEM_LIST_SCROLLING = bool(b, "scrolling", false);
      ITEM_LIST_SORT_DESCENDING = bool(b, "sortDescending", false);
      BOOKMARK_ADD_POSITION = enumValue(b, "bookmarkAddPosition", TeiConfig.BookmarkPosition.END);
      SMOOTH_SCROLLING = bool(b, "smoothScrolling", false);
      SMOOTH_SCROLL_RATE = integer(b, "smoothScrollRate", 9, 1, 90);
      CRAFTABLES_CATEGORIES = b.defineListAllowEmpty(
         "craftablesCategories", List.of("minecraft:crafting"), () -> "minecraft:crafting", o -> o instanceof String s && ResourceLocation.tryParse(s) != null
      );
      track(CRAFTABLES_CATEGORIES, () -> CRAFTABLES_CATEGORIES.set(List.of("minecraft:crafting")));
      CHEAT_TO_HOTBAR = bool(b, "cheatToHotbar", true);
      b.pop();
      b.push("tooltips");
      SHOW_RAW_MATERIALS = bool(b, "showRawMaterials", true);
      SHOW_RECIPE_IDS = bool(b, "showRecipeIds", false);
      SHOW_SEARCH_ALIASES = bool(b, "showSearchAliases", true);
      SHOW_CREATIVE_TAB_NAMES = bool(b, "showCreativeTabNames", false);
      b.pop();
      b.push("recipes");
      HIDDEN_CATEGORIES = b.defineListAllowEmpty("hiddenCategories", List.of(), () -> "minecraft:composting", o -> {
         if (o instanceof String s && ResourceLocation.tryParse(s) != null) {
            return true;
         }

         return false;
      });
      track(HIDDEN_CATEGORIES, () -> HIDDEN_CATEGORIES.set(List.of()));
      DISABLED_TEI_RECIPES = b.defineListAllowEmpty("disabledTeiRecipes", List.of(), () -> "tei:structures", o -> {
         if (o instanceof String s && ResourceLocation.tryParse(s) != null) {
            return true;
         }

         return false;
      });
      track(DISABLED_TEI_RECIPES, () -> DISABLED_TEI_RECIPES.set(List.of()));
      CATEGORY_ORDER = b.defineListAllowEmpty("categoryOrder", List.of(), () -> "minecraft:crafting", o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
      track(CATEGORY_ORDER, () -> CATEGORY_ORDER.set(List.of()));
      HIDDEN_MULTIBLOCKS = b.defineListAllowEmpty("hiddenMultiblocks", List.of(), () -> "mymod:altar", o -> o instanceof String s && !s.isBlank());
      track(HIDDEN_MULTIBLOCKS, () -> HIDDEN_MULTIBLOCKS.set(List.of()));
      LOOKUP_FLUID_CONTENTS = bool(b, "lookupFluidContents", true);
      HIDE_RECIPES_WITH_HIDDEN_ITEMS = bool(b, "hideRecipesWithHiddenItems", true);
      MERGE_IDENTICAL_RECIPES = bool(b, "mergeIdenticalRecipes", false);
      CRAFTABLE_RECIPES_FIRST = bool(b, "craftableRecipesFirst", true);
      BOOKMARKED_RECIPES_FIRST = bool(b, "bookmarkedRecipesFirst", true);
      INGREDIENTS_SUMMARY = bool(b, "ingredientsSummary", false);
      CYCLE_INGREDIENTS = bool(b, "cycleIngredients", true);
      b.pop();
      b.comment("Options ported from EMI's config (emi.css), same names and defaults.").push("general");
      CHEAT_MODE = enumValue(b, "cheatMode", TeiConfig.CheatMode.CREATIVE);
      HELP_LEVEL = enumValue(b, "helpLevel", TeiConfig.HelpLevel.NORMAL);
      INDEX_SOURCE = enumValue(b, "indexSource", TeiConfig.IndexSource.CREATIVE);
      SEARCH_SIDEBAR = enumValue(b, "searchSidebar", TeiConfig.SidebarSide.RIGHT);
      SEARCH_TOOLTIP_BY_DEFAULT = enumValue(b, "searchTooltipByDefault", TeiConfig.SearchMode.TRUE);
      SEARCH_MOD_NAME_BY_DEFAULT = enumValue(b, "searchModNameByDefault", TeiConfig.SearchMode.FALSE);
      SEARCH_TAGS_BY_DEFAULT = enumValue(b, "searchTagsByDefault", TeiConfig.SearchMode.FALSE);
      SEARCH_AUTOCOMPLETE = bool(b, "searchAutocomplete", true);
      SEARCH_MOD_ALIASES = bool(b, "searchModAliases", true);
      b.pop();
      b.push("server");
      RECIPE_SYNC_WARNING = bool(b, "recipeSyncWarning", true);
      b.pop();
      b.comment(
            "Commands TEI sends when it cheats without TEI on the server. {player_name} is the player, {item_identifier} the item"
               + " with its components, {count} the amount."
         )
         .push("commands");
      GIVE_COMMAND = string(b, "give", "/give {player_name} {item_identifier} {count}");
      b.pop();
      b.push("ui");
      EFFECT_LOCATION = enumValue(b, "effectLocation", TeiConfig.EffectLocation.TOP);
      SHOW_HOVER_OVERLAY = bool(b, "showHoverOverlay", true);
      APPEND_MOD_ID = bool(b, "appendModId", true);
      APPEND_ITEM_MOD_ID = bool(b, "appendItemModId", true);
      MISCRAFT_PREVENTION = bool(b, "miscraftPrevention", true);
      FLUID_UNIT = enumValue(b, "fluidUnit", TeiConfig.FluidUnit.MILLIBUCKETS);
      CENTER_SEARCH_BAR = bool(b, "centerSearchBar", true);
      SEARCH_BAR_POSITION = enumValue(b, "searchBarPosition", TeiConfig.SearchBarPosition.BOTTOM);
      MIRROR_SIDEBARS = bool(b, "mirrorSidebars", false);
      SEARCH_SIDEBAR_FOCUS = enumValue(b, "searchSidebarFocus", TeiConfig.SidebarType.INDEX);
      EMPTY_SEARCH_SIDEBAR_FOCUS = enumValue(b, "emptySearchSidebarFocus", TeiConfig.SidebarType.NONE);
      CONFIG_BUTTON_VISIBILITY = enumValue(b, "configButtonVisibility", TeiConfig.ButtonVisibility.SHOWN);
      RECIPE_TREE_BUTTON_VISIBILITY = enumValue(b, "recipeTreeButtonVisibility", TeiConfig.ButtonVisibility.AUTO);
      MAXIMUM_RECIPE_SCREEN_HEIGHT = integer(b, "maximumRecipeScreenHeight", 256, 0, 100000);
      RECIPE_PAGE_MODE = enumValue(b, "recipePageMode", TeiConfig.RecipePageMode.MULTIPLE);
      MINIMUM_RECIPE_SCREEN_WIDTH = integer(b, "minimumRecipeScreenWidth", 176, 0, 100000);
      RECIPE_COLUMNS = integer(b, "recipeColumns", 1, 1, 4);
      VERTICAL_MARGIN = integer(b, "verticalMargin", 20, 0, 100000);
      WORKSTATION_LOCATION = enumValue(b, "workstationLocation", TeiConfig.SidebarSide.BOTTOM);
      RECIPE_DEFAULT_BUTTON = bool(b, "recipeDefaultButton", true);
      RECIPE_TREE_BUTTON = bool(b, "recipeTreeButton", true);
      RECIPE_FILL_BUTTON = bool(b, "recipeFillButton", true);
      RECIPE_SCREENSHOT_BUTTON = bool(b, "recipeScreenshotButton", false);
      RECIPE_SCREENSHOT_SCALE = integer(b, "recipeScreenshotScale", 0, 0, 100);
      LEFT_SIDEBAR = new TeiConfig.Sidebar(b, "left", "favorites", "12, 100", "left, top", false);
      RIGHT_SIDEBAR = new TeiConfig.Sidebar(b, "right", "index, craftables", "12, 100", "right, top", true);
      TOP_SIDEBAR = new TeiConfig.Sidebar(b, "top", "none", "9, 9", "center, center", false);
      BOTTOM_SIDEBAR = new TeiConfig.Sidebar(b, "bottom", "none", "9, 9", "center, center", false);
      b.pop();
      b.comment("Binds use EMI's format: optional \"ctrl\"/\"alt\"/\"shift\" followed by a key name such as key.keyboard.r or key.mouse.left.").push("binds");

      for (TeiBind bind : TeiKeys.ALL) {
         TeiConfigSpec.ConfigValue<List<? extends String>> v = b.defineListAllowEmpty(
            bind.id, bind.defaultNames(), () -> "key.keyboard.unknown", o -> o instanceof String
         );
         bind.attach(v);
         track(v, bind::setToDefault);
      }

      b.pop();
      b.push("dev");
      boolean devEnv = Services.PLATFORM.isDevelopment();
      DEV_MODE = bool(b, "devMode", devEnv);
      LOG_UNTRANSLATED_TAGS = bool(b, "logUntranslatedTags", devEnv);
      LOG_NON_TAG_INGREDIENTS = bool(b, "logNonTagIngredients", false);
      SHOW_RECIPE_DECORATORS = bool(b, "showRecipeDecorators", devEnv);
      HIGHLIGHT_DEFAULTED = bool(b, "highlightDefaulted", false);
      HIGHLIGHT_EXCLUSION_AREAS = bool(b, "highlightExclusionAreas", false);
      b.pop();
      SPEC = b.build();
   }

   public static enum ButtonVisibility {
      AUTO,
      SHOWN,
      HIDDEN;
   }

   public static enum CheatMode {
      TRUE,
      FALSE,
      CREATIVE;
   }

   public static enum EffectLocation {
      TOP,
      LEFT_COMPRESSED,
      RIGHT_COMPRESSED,
      LEFT,
      RIGHT,
      HIDDEN;
   }

   public static enum FluidUnit {
      LITERS,
      MILLIBUCKETS,
      DROPLETS;
   }

   public static enum HeaderType {
      VISIBLE,
      INVISIBLE;
   }

   public static enum HelpLevel {
      VERBOSE,
      NORMAL,
      NONE;
   }

   public static enum Horizontal {
      LEFT,
      CENTER,
      RIGHT;
   }

   public static enum IndexSource {
      CREATIVE,
      REGISTERED,
      CREATIVE_PLUS_REGISTERED;
   }

   public static enum ItemListSort {
      CREATIVE,
      MOD,
      NAME,
      ID;
   }

   public static enum SearchMode {
      TRUE,
      FALSE,
      NEVER;
   }

   public static enum BookmarkPosition {
      END,
      FRONT;
   }

   public static enum RecipeBookAction {
      DEFAULT,
      TOGGLE_CRAFTABLES,
      TOGGLE_VISIBILITY;
   }

   public static final class Sidebar {
      public final String side;
      public final TeiConfigSpec.ConfigValue<String> pages;
      public final TeiConfigSpec.ConfigValue<String> subpanels;
      public final TeiConfigSpec.ConfigValue<String> size;
      public final TeiConfigSpec.ConfigValue<String> margins;
      public final TeiConfigSpec.ConfigValue<String> align;
      public final TeiConfigSpec.EnumValue<TeiConfig.HeaderType> header;
      public final TeiConfigSpec.EnumValue<TeiConfig.SidebarTheme> theme;
      private final int[] defaultSize;
      private final int[] defaultAlign;
      private final boolean columnsFromMaxColumns;

      Sidebar(TeiConfigSpec.Builder b, String side, String defPages, String defSize, String defAlign, boolean columnsFromMaxColumns) {
         this.side = side;
         this.columnsFromMaxColumns = columnsFromMaxColumns;
         this.pages = TeiConfig.string(b, side + "SidebarPages", defPages);
         this.subpanels = TeiConfig.string(b, side + "SidebarSubpanels", "none");
         this.size = TeiConfig.string(b, side + "SidebarSize", defSize);
         this.margins = TeiConfig.string(b, side + "SidebarMargins", "2, 2, 2, 2");
         this.align = TeiConfig.string(b, side + "SidebarAlign", defAlign);
         this.header = TeiConfig.enumValue(b, side + "SidebarHeader", TeiConfig.HeaderType.VISIBLE);
         this.theme = TeiConfig.enumValue(b, side + "SidebarTheme", TeiConfig.SidebarTheme.TRANSPARENT);
         this.defaultSize = TeiConfig.parseInts(defSize, new int[]{12, 100});
         String[] a = defAlign.split(",");
         this.defaultAlign = new int[]{
            TeiConfig.byName(TeiConfig.Horizontal.class, a[0], TeiConfig.Horizontal.CENTER).ordinal(),
            TeiConfig.byName(TeiConfig.Vertical.class, a[1], TeiConfig.Vertical.CENTER).ordinal()
         };
      }

      public List<TeiConfig.SidebarType> pageTypes() {
         List<TeiConfig.SidebarType> out = new ArrayList<>();
         String s = this.pages.get().trim();
         if (!s.isEmpty() && !s.equals("none")) {
            for (String part : s.split(",")) {
               out.add(TeiConfig.byName(TeiConfig.SidebarType.class, part, TeiConfig.SidebarType.NONE));
            }

            return out;
         } else {
            return out;
         }
      }

      public List<TeiConfig.Sidebar.Subpanel> subpanelList() {
         List<TeiConfig.Sidebar.Subpanel> out = new ArrayList<>();
         String s = this.subpanels.get().trim();
         if (!s.isEmpty() && !s.equals("none")) {
            for (String part : s.split(",")) {
               String[] sub = part.trim().split("\\s+");
               int rows = 1;

               try {
                  if (sub.length > 1) {
                     rows = Math.min(Integer.parseInt(sub[1]), 100);
                  }
               } catch (NumberFormatException var10) {
               }

               if (rows >= 1) {
                  out.add(new TeiConfig.Sidebar.Subpanel(TeiConfig.byName(TeiConfig.SidebarType.class, sub[0], TeiConfig.SidebarType.NONE), rows));
               }
            }

            return out;
         } else {
            return out;
         }
      }

      public void set(List<TeiConfig.SidebarType> newPages, List<TeiConfig.Sidebar.Subpanel> newSubpanels) {
         Set<TeiConfig.SidebarType> seen = EnumSet.noneOf(TeiConfig.SidebarType.class);
         List<String> p = new ArrayList<>();

         for (TeiConfig.SidebarType t : newPages) {
            if (t != TeiConfig.SidebarType.NONE && seen.add(t)) {
               p.add(TeiConfig.enumName(t));
            }
         }

         List<String> sp = new ArrayList<>();

         for (TeiConfig.Sidebar.Subpanel s : newSubpanels) {
            if (s.type() != TeiConfig.SidebarType.NONE && seen.add(s.type())) {
               sp.add(TeiConfig.enumName(s.type()) + " " + Math.max(1, s.rows()));
            }
         }

         this.pages.set(p.isEmpty() ? "none" : String.join(", ", p));
         this.subpanels.set(sp.isEmpty() ? "none" : String.join(", ", sp));
      }

      public void setPages(List<TeiConfig.SidebarType> newPages) {
         this.set(newPages, this.subpanelList());
      }

      public void setSubpanels(List<TeiConfig.Sidebar.Subpanel> newSubpanels) {
         this.set(this.pageTypes(), newSubpanels);
      }

      public int[] sizeValues() {
         int[] v = TeiConfig.parseInts(this.size.get(), this.defaultSize);

         for (int i = 0; i < v.length; i++) {
            v[i] = Mth.clamp(v[i], 1, 1000);
         }

         if (this.columnsFromMaxColumns) {
            v[0] = TeiConfig.MAX_COLUMNS.get();
         }

         return v;
      }

      public int columns() {
         return this.sizeValues()[0];
      }

      public int rows() {
         return this.sizeValues()[1];
      }

      public void setSize(int index, int value) {
         int[] v = this.sizeValues();
         v[index] = Mth.clamp(value, 1, 1000);
         if (this.columnsFromMaxColumns && index == 0) {
            v[0] = Mth.clamp(v[0], 1, 32);
            TeiConfig.MAX_COLUMNS.set(Integer.valueOf(v[0]));
         }

         this.size.set(TeiConfig.joinInts(v));
      }

      public int[] marginValues() {
         int[] v = TeiConfig.parseInts(this.margins.get(), new int[]{2, 2, 2, 2});

         for (int i = 0; i < v.length; i++) {
            v[i] = Mth.clamp(v[i], -1000, 1000);
         }

         return v;
      }

      public void setMargin(int index, int value) {
         int[] v = this.marginValues();
         v[index] = Mth.clamp(value, -1000, 1000);
         this.margins.set(TeiConfig.joinInts(v));
      }

      public TeiConfig.Horizontal horizontal() {
         String[] a = this.align.get().split(",");
         TeiConfig.Horizontal def = TeiConfig.Horizontal.values()[this.defaultAlign[0]];
         return a.length == 2 ? TeiConfig.byName(TeiConfig.Horizontal.class, a[0], def) : def;
      }

      public TeiConfig.Vertical vertical() {
         String[] a = this.align.get().split(",");
         TeiConfig.Vertical def = TeiConfig.Vertical.values()[this.defaultAlign[1]];
         return a.length == 2 ? TeiConfig.byName(TeiConfig.Vertical.class, a[1], def) : def;
      }

      public void setAlign(TeiConfig.Horizontal h, TeiConfig.Vertical v) {
         this.align.set(TeiConfig.enumName(h) + ", " + TeiConfig.enumName(v));
      }

      public boolean canShowChess() {
         int[] s = this.sizeValues();
         return s[0] == 8 && s[1] == 8 && this.theme.get() == TeiConfig.SidebarTheme.MODERN;
      }

      public static record Subpanel(TeiConfig.SidebarType type, int rows) {
      }
   }

   public static void setMirrored(boolean on) {
      if (MIRROR_SIDEBARS.get() != on) {
         MIRROR_SIDEBARS.set(on);
         TeiConfig.Sidebar l = LEFT_SIDEBAR;
         TeiConfig.Sidebar r = RIGHT_SIDEBAR;
         swap(l.pages, r.pages);
         swap(l.subpanels, r.subpanels);
         int[] ls = l.sizeValues();
         int[] rs = r.sizeValues();
         for (int i = 0; i < 2; i++) {
            l.setSize(i, rs[i]);
            r.setSize(i, ls[i]);
         }

         swap(l.header, r.header);
         swap(l.theme, r.theme);
         String lm = l.margins.get();
         l.margins.set(mirrorMargins(r.margins.get()));
         r.margins.set(mirrorMargins(lm));
         TeiConfig.Horizontal lh = l.horizontal();
         TeiConfig.Vertical lv = l.vertical();
         l.setAlign(mirror(r.horizontal()), r.vertical());
         r.setAlign(mirror(lh), lv);
         SEARCH_SIDEBAR.set(mirror(SEARCH_SIDEBAR.get()));
         SEARCH_BAR_POSITION.set(switch (SEARCH_BAR_POSITION.get()) {
            case BOTTOM_LEFT -> TeiConfig.SearchBarPosition.BOTTOM_RIGHT;
            case BOTTOM_RIGHT -> TeiConfig.SearchBarPosition.BOTTOM_LEFT;
            case TOP_LEFT -> TeiConfig.SearchBarPosition.TOP_RIGHT;
            case TOP_RIGHT -> TeiConfig.SearchBarPosition.TOP_LEFT;
            case BOTTOM -> TeiConfig.SearchBarPosition.BOTTOM;
            case TOP -> TeiConfig.SearchBarPosition.TOP;
         });
         WORKSTATION_LOCATION.set(mirror(WORKSTATION_LOCATION.get()));
      }
   }

   private static <T> void swap(TeiConfigSpec.ConfigValue<T> a, TeiConfigSpec.ConfigValue<T> b) {
      T t = a.get();
      a.set(b.get());
      b.set(t);
   }

   private static String mirrorMargins(String m) {
      int[] v = parseInts(m, new int[]{2, 2, 2, 2});
      return v.length == 4 ? joinInts(new int[]{v[0], v[3], v[2], v[1]}) : m;
   }

   private static TeiConfig.Horizontal mirror(TeiConfig.Horizontal h) {
      return h == TeiConfig.Horizontal.LEFT ? TeiConfig.Horizontal.RIGHT : (h == TeiConfig.Horizontal.RIGHT ? TeiConfig.Horizontal.LEFT : h);
   }

   private static TeiConfig.SidebarSide mirror(TeiConfig.SidebarSide s) {
      return s == TeiConfig.SidebarSide.LEFT ? TeiConfig.SidebarSide.RIGHT : (s == TeiConfig.SidebarSide.RIGHT ? TeiConfig.SidebarSide.LEFT : s);
   }

   public static TeiConfig.SearchBarPosition searchBarPosition() {
      TeiConfig.SearchBarPosition p = SEARCH_BAR_POSITION.get();
      if (!CENTER_SEARCH_BAR.get() && !p.left() && !p.right()) {
         boolean onLeft = SEARCH_SIDEBAR.get() == TeiConfig.SidebarSide.LEFT;
         return p.top()
            ? (onLeft ? TeiConfig.SearchBarPosition.TOP_LEFT : TeiConfig.SearchBarPosition.TOP_RIGHT)
            : (onLeft ? TeiConfig.SearchBarPosition.BOTTOM_LEFT : TeiConfig.SearchBarPosition.BOTTOM_RIGHT);
      } else {
         return p;
      }
   }

   public static void setSearchBarPosition(TeiConfig.SearchBarPosition p) {
      CENTER_SEARCH_BAR.set(true);
      SEARCH_BAR_POSITION.set(p);
   }

   public static boolean hasPages(TeiConfig.SidebarSide side) {
      return switch (side) {
         case LEFT -> !LEFT_SIDEBAR.pageTypes().isEmpty();
         case RIGHT -> !RIGHT_SIDEBAR.pageTypes().isEmpty();
         case TOP -> !TOP_SIDEBAR.pageTypes().isEmpty();
         case BOTTOM -> !BOTTOM_SIDEBAR.pageTypes().isEmpty();
         case NONE -> true;
      };
   }

   public static TeiConfig.SidebarSide searchSide() {
      TeiConfig.SidebarSide side = SEARCH_SIDEBAR.get();
      if (hasPages(side)) {
         return side;
      } else if (RIGHT_SIDEBAR.pageTypes().contains(TeiConfig.SidebarType.INDEX)) {
         return TeiConfig.SidebarSide.RIGHT;
      } else if (LEFT_SIDEBAR.pageTypes().contains(TeiConfig.SidebarType.INDEX)) {
         return TeiConfig.SidebarSide.LEFT;
      } else if (TOP_SIDEBAR.pageTypes().contains(TeiConfig.SidebarType.INDEX)) {
         return TeiConfig.SidebarSide.TOP;
      } else {
         return BOTTOM_SIDEBAR.pageTypes().contains(TeiConfig.SidebarType.INDEX) ? TeiConfig.SidebarSide.BOTTOM : side;
      }
   }

   public static enum SearchBarPosition {
      BOTTOM,
      BOTTOM_LEFT,
      BOTTOM_RIGHT,
      TOP,
      TOP_LEFT,
      TOP_RIGHT;

      public boolean top() {
         return this == TOP || this == TOP_LEFT || this == TOP_RIGHT;
      }

      public boolean left() {
         return this == BOTTOM_LEFT || this == TOP_LEFT;
      }

      public boolean right() {
         return this == BOTTOM_RIGHT || this == TOP_RIGHT;
      }
   }

   public static enum RecipePageMode {
      MULTIPLE,
      SINGLE;
   }

   public static enum SidebarSide {
      NONE,
      LEFT,
      RIGHT,
      TOP,
      BOTTOM;
   }

   public static enum SidebarTheme {
      TRANSPARENT,
      VANILLA,
      MODERN;
   }

   public static enum SidebarType {
      NONE,
      INDEX,
      CRAFTABLES,
      FAVORITES,
      LOOKUP_HISTORY,
      CRAFT_HISTORY,
      EMPTY,
      CHESS;
   }

   public static final class Snapshot {
      private final List<Object> originals = new ArrayList<>();

      private Snapshot() {
         for (TeiConfigSpec.ConfigValue<?> v : TeiConfig.VALUES) {
            this.originals.add(v.get());
         }
      }

      public int changes() {
         int n = 0;

         for (int i = 0; i < TeiConfig.VALUES.size(); i++) {
            if (!Objects.equals(TeiConfig.VALUES.get(i).get(), this.originals.get(i))) {
               n++;
            }
         }

         return n;
      }

      public void restore() {
         for (int i = 0; i < TeiConfig.VALUES.size(); i++) {
            restoreOne(TeiConfig.VALUES.get(i), this.originals.get(i));
         }
      }

      private static <T> void restoreOne(TeiConfigSpec.ConfigValue<T> v, Object original) {
         v.set((T)original);
      }
   }

   public static enum Vertical {
      TOP,
      CENTER,
      BOTTOM;
   }
}
