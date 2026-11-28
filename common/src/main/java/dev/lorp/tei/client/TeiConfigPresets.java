package dev.lorp.tei.client;

import java.util.List;
import net.minecraft.client.Minecraft;

public final class TeiConfigPresets {
   public static final List<TeiConfigPresets.Preset> ALL = List.of(
      new TeiConfigPresets.Preset("sidebars", "productive", TeiConfigPresets::productive),
      new TeiConfigPresets.Preset(null, "recipe_book_plus", TeiConfigPresets::recipeBookPlus),
      new TeiConfigPresets.Preset(null, "low_distraction", TeiConfigPresets::lowDistraction),
      new TeiConfigPresets.Preset(null, "empty_search_craftable", TeiConfigPresets::emptySearchCraftable),
      new TeiConfigPresets.Preset("binds", "author_binds", TeiConfigPresets::authorBinds),
      new TeiConfigPresets.Preset("restore", "backup", () -> TeiConfig.startupSnapshot().restore()),
      new TeiConfigPresets.Preset(null, "defaults", TeiConfig::resetAll)
   );

   private TeiConfigPresets() {
   }

   private static void layout(
      TeiConfig.Sidebar sb, TeiConfig.SidebarTheme theme, TeiConfig.HeaderType header, int columns, int rows, TeiConfig.Horizontal h, TeiConfig.Vertical v
   ) {
      sb.theme.set(theme);
      sb.header.set(header);
      sb.setSize(0, columns);
      sb.setSize(1, rows);
      sb.setAlign(h, v);
   }

   public static void productive() {
      TeiConfig.RIGHT_SIDEBAR.setPages(List.of(TeiConfig.SidebarType.INDEX));
      TeiConfig.LEFT_SIDEBAR.setPages(List.of(TeiConfig.SidebarType.CRAFTABLES));
      TeiConfig.TOP_SIDEBAR.setPages(List.of(TeiConfig.SidebarType.FAVORITES));
      TeiConfig.BOTTOM_SIDEBAR.setPages(List.of());
      boolean small = Minecraft.getInstance().getWindow().getGuiScaledHeight() < 260;
      layout(
         TeiConfig.LEFT_SIDEBAR,
         TeiConfig.SidebarTheme.MODERN,
         TeiConfig.HeaderType.VISIBLE,
         10,
         small ? 8 : 10,
         TeiConfig.Horizontal.RIGHT,
         TeiConfig.Vertical.CENTER
      );
      layout(TeiConfig.RIGHT_SIDEBAR, TeiConfig.SidebarTheme.MODERN, TeiConfig.HeaderType.VISIBLE, 12, 100, TeiConfig.Horizontal.RIGHT, TeiConfig.Vertical.TOP);
      layout(
         TeiConfig.TOP_SIDEBAR, TeiConfig.SidebarTheme.TRANSPARENT, TeiConfig.HeaderType.INVISIBLE, 12, 4, TeiConfig.Horizontal.LEFT, TeiConfig.Vertical.TOP
      );
   }

   public static void recipeBookPlus() {
      TeiConfig.RIGHT_SIDEBAR.setPages(List.of(TeiConfig.SidebarType.INDEX));
      TeiConfig.LEFT_SIDEBAR.setPages(List.of(TeiConfig.SidebarType.CRAFTABLES, TeiConfig.SidebarType.FAVORITES));
      TeiConfig.TOP_SIDEBAR.setPages(List.of());
      TeiConfig.BOTTOM_SIDEBAR.setPages(List.of());
      layout(TeiConfig.LEFT_SIDEBAR, TeiConfig.SidebarTheme.VANILLA, TeiConfig.HeaderType.VISIBLE, 8, 7, TeiConfig.Horizontal.RIGHT, TeiConfig.Vertical.CENTER);
      layout(TeiConfig.RIGHT_SIDEBAR, TeiConfig.SidebarTheme.MODERN, TeiConfig.HeaderType.VISIBLE, 12, 100, TeiConfig.Horizontal.RIGHT, TeiConfig.Vertical.TOP);
   }

   public static void lowDistraction() {
      TeiConfig.SEARCH_SIDEBAR_FOCUS.set(TeiConfig.SidebarType.INDEX);
      TeiConfig.EMPTY_SEARCH_SIDEBAR_FOCUS.set(TeiConfig.SidebarType.EMPTY);
      TeiConfig.RIGHT_SIDEBAR.setPages(List.of(TeiConfig.SidebarType.INDEX, TeiConfig.SidebarType.EMPTY));
   }

   public static void emptySearchCraftable() {
      TeiConfig.SEARCH_SIDEBAR_FOCUS.set(TeiConfig.SidebarType.INDEX);
      TeiConfig.EMPTY_SEARCH_SIDEBAR_FOCUS.set(TeiConfig.SidebarType.CRAFTABLES);
      TeiConfig.RIGHT_SIDEBAR.setPages(List.of(TeiConfig.SidebarType.INDEX, TeiConfig.SidebarType.CRAFTABLES));
      TeiConfig.LEFT_SIDEBAR.setPages(List.of(TeiConfig.SidebarType.FAVORITES));
      TeiConfig.TOP_SIDEBAR.setPages(List.of());
      TeiConfig.BOTTOM_SIDEBAR.setPages(List.of());
   }

   public static void authorBinds() {
      TeiKeys.TOGGLE_VISIBILITY.setBinds(TeiBind.key(79, 1));
      TeiKeys.FOCUS_SEARCH.setBinds(TeiBind.key(70, 1));
      TeiKeys.CLEAR_SEARCH.setBinds(TeiBind.key(68, 1));
      TeiKeys.VIEW_RECIPES.setToDefault();
      TeiKeys.VIEW_USES.setToDefault();
      TeiKeys.FAVORITE.setToDefault();
      TeiKeys.VIEW_STACK_TREE.setToDefault();
      TeiKeys.VIEW_TREE.setBinds(TeiBind.key(67, 0));
      TeiKeys.BACK.setToDefault();
      TeiKeys.CRAFT_ONE.setToDefault();
      TeiKeys.CRAFT_ALL.setBinds();
      TeiKeys.CRAFT_ONE_TO_INVENTORY.setBinds(TeiBind.mouse(1, 4));
      TeiKeys.CRAFT_ALL_TO_INVENTORY.setBinds(TeiBind.mouse(0, 4));
      TeiKeys.SHOW_CRAFT.setToDefault();
      TeiKeys.CHEAT_ONE_TO_INVENTORY.setToDefault();
      TeiKeys.CHEAT_STACK_TO_INVENTORY.setToDefault();
      TeiKeys.CHEAT_ONE_TO_CURSOR.setToDefault();
      TeiKeys.CHEAT_STACK_TO_CURSOR.setToDefault();
   }

   public static record Preset(String group, String id, Runnable action) {
   }
}
