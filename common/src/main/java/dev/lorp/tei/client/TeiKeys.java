package dev.lorp.tei.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.KeyMapping;

public final class TeiKeys {
   private static final List<TeiBind> BINDS = new ArrayList<>();
   public static final List<TeiBind> ALL = Collections.unmodifiableList(BINDS);
   private static final int NONE = InputConstants.UNKNOWN.getValue();
   public static final TeiBind TOGGLE_VISIBILITY = bind("toggleVisibility", "toggle_visibility", TeiBind.key(79, 1));
   public static final TeiBind FOCUS_SEARCH = bind("focusSearch", "focus_search", TeiBind.key(70, 1));
   public static final TeiBind CLEAR_SEARCH = bind("clearSearch", "clear_search", TeiBind.key(NONE, 0));
   public static final TeiBind DISPLAY_ALL_RECIPES = bind("displayAllRecipes", "display_all_recipes", TeiBind.key(89, 1));
   public static final TeiBind VIEW_RECIPES = bind("viewRecipes", "view_recipes", TeiBind.key(82, 0), TeiBind.mouse(0, 0));
   public static final TeiBind VIEW_USES = bind("viewUses", "view_uses", TeiBind.key(85, 0), TeiBind.mouse(1, 0));
   public static final TeiBind FAVORITE = bind("favorite", "favorite", TeiBind.key(65, 0));
   public static final TeiBind DEFAULT_STACK = bind("defaultStack", "default_stack", TeiBind.mouse(0, 1));
   public static final TeiBind VIEW_STACK_TREE = bind("viewStackTree", "view_stack_tree", TeiBind.key(NONE, 0));
   public static final TeiBind VIEW_TREE = bind("viewTree", "view_tree", TeiBind.key(NONE, 0));
   public static final TeiBind BACK = bind("back", "back", TeiBind.key(259, 0));
   public static final TeiBind FORWARD = bind("forward", "forward", TeiBind.key(NONE, 0));
   public static final TeiBind CRAFT_ONE = bind("craftOne", "craft_one", TeiBind.mouse(0, 0));
   public static final TeiBind CRAFT_ALL = bind("craftAll", "craft_all", TeiBind.mouse(0, 4));
   public static final TeiBind CRAFT_ONE_TO_INVENTORY = bind("craftOneToInventory", "craft_one_to_inventory", TeiBind.key(NONE, 0));
   public static final TeiBind CRAFT_ALL_TO_INVENTORY = bind("craftAllToInventory", "craft_all_to_inventory", TeiBind.key(NONE, 0));
   public static final TeiBind CRAFT_ONE_TO_CURSOR = bind("craftOneToCursor", "craft_one_to_cursor", TeiBind.mouse(0, 1));
   public static final TeiBind SHOW_CRAFT = bind("showCraft", "show_craft", TeiBind.key(340, 0));
   public static final TeiBind CHEAT_ONE_TO_INVENTORY = bind("cheatOneToInventory", "cheat_one_to_inventory", TeiBind.mouse(1, 1));
   public static final TeiBind CHEAT_STACK_TO_INVENTORY = bind("cheatStackToInventory", "cheat_stack_to_inventory", TeiBind.mouse(0, 1));
   public static final TeiBind CHEAT_ONE_TO_CURSOR = bind("cheatOneToCursor", "cheat_one_to_cursor", TeiBind.mouse(2, 1));
   public static final TeiBind CHEAT_STACK_TO_CURSOR = bind("cheatStackToCursor", "cheat_stack_to_cursor", TeiBind.key(NONE, 0));
   public static final TeiBind DELETE_CURSOR_STACK = bind("deleteCursorStack", "delete_cursor_stack", TeiBind.mouse(0, 0));
   public static final TeiBind COPY_RECIPE_ID = bind("copyRecipeId", "copy_recipe_id", TeiBind.key(NONE, 0));
   public static final TeiBind NEXT_PAGE = bind("nextPage", "next_page", TeiBind.key(NONE, 0));
   public static final TeiBind PREVIOUS_PAGE = bind("previousPage", "previous_page", TeiBind.key(NONE, 0));
   public static final TeiBind TOGGLE_CHEAT_MODE = bind("toggleCheatMode", "toggle_cheat_mode", TeiBind.key(NONE, 0));
   public static final TeiBind SHARE_TO_CHAT = bind("shareToChat", "share_to_chat", TeiBind.key(NONE, 0));
   public static final TeiBind NEXT_CATEGORY = bind("nextCategory", "next_category", TeiBind.key(262, 0));
   public static final TeiBind PREVIOUS_CATEGORY = bind("previousCategory", "previous_category", TeiBind.key(263, 0));
   public static final TeiBind NEXT_RECIPE_PAGE = bind("nextRecipePage", "next_recipe_page", TeiBind.key(267, 0));
   public static final TeiBind PREVIOUS_RECIPE_PAGE = bind("previousRecipePage", "previous_recipe_page", TeiBind.key(266, 0));
   public static final TeiBind EXPORT_RECIPE = bind("exportRecipe", "export_recipe", TeiBind.key(297, 0));
   public static final TeiBind EXPORT_CATEGORY = bind("exportCategory", "export_category", TeiBind.key(297, 4));
   public static final TeiBind PAUSE_CYCLING = bind("pauseCycling", "pause_cycling", TeiBind.key(NONE, 0));
   public static final TeiBind PIN_TOOLTIP = bind("pinTooltip", "pin_tooltip", TeiBind.key(NONE, 0));
   public static final TeiBind CRAFT_HOVERED_RECIPE = bind("craftHoveredRecipe", "craft_hovered_recipe", TeiBind.key(NONE, 0));
   public static final TeiBind CRAFT_HOVERED_RECIPE_ALL = bind("craftHoveredRecipeAll", "craft_hovered_recipe_all", TeiBind.key(NONE, 0));
   public static final TeiBind QUICK_CRAFT = bind("quickCraft", "quick_craft", TeiBind.key(NONE, 0));
   public static final TeiBind QUICK_CRAFT_ALL = bind("quickCraftAll", "quick_craft_all", TeiBind.key(NONE, 0));
   public static final List<TeiBind> CRAFTS = List.of(CRAFT_ONE, CRAFT_ALL, CRAFT_ONE_TO_INVENTORY, CRAFT_ALL_TO_INVENTORY, CRAFT_ONE_TO_CURSOR);
   public static final List<TeiBind> CHEATS = List.of(CHEAT_ONE_TO_INVENTORY, CHEAT_STACK_TO_INVENTORY, CHEAT_ONE_TO_CURSOR, CHEAT_STACK_TO_CURSOR);
   public static final TeiBind SHOW_RECIPES = VIEW_RECIPES;
   public static final TeiBind SHOW_USES = VIEW_USES;
   public static final TeiBind TOGGLE_OVERLAY = TOGGLE_VISIBILITY;

   private static TeiBind bind(String id, String name, TeiBind.ModifiedKey... defaults) {
      TeiBind b = new TeiBind(id, "key.tei." + name, defaults);
      BINDS.add(b);
      return b;
   }

   private static final java.util.Set<TeiBind> NO_CLICKS = java.util.Set.of(
      FOCUS_SEARCH, CLEAR_SEARCH, DISPLAY_ALL_RECIPES, NEXT_PAGE, PREVIOUS_PAGE, TOGGLE_CHEAT_MODE, SHARE_TO_CHAT, NEXT_CATEGORY,
      PREVIOUS_CATEGORY, NEXT_RECIPE_PAGE, PREVIOUS_RECIPE_PAGE, EXPORT_RECIPE, EXPORT_CATEGORY, PAUSE_CYCLING, PIN_TOOLTIP
   );

   private TeiKeys() {
   }

   public static boolean allowsMouse(TeiBind bind, int button) {
      return button >= 2 || !NO_CLICKS.contains(bind);
   }

   public static boolean matches(TeiBind bind, int keyCode, int scanCode) {
      return bind.matchesKey(keyCode, scanCode);
   }

   public static boolean matchesMouse(TeiBind bind, int button) {
      return bind.matchesMouse(button);
   }

   public static boolean matches(KeyMapping mapping, int keyCode, int scanCode) {
      return mapping.matches(keyCode, scanCode);
   }
}
