package dev.lorp.tei.client.gui;

import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.TeiBind;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiConfigPresets;
import dev.lorp.tei.client.TeiGlobalConfig;
import dev.lorp.tei.client.TeiKeys;
import dev.lorp.tei.config.TeiConfigSpec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

public final class TeiConfigScreen extends Screen {
   private static final int ROW = 20;
   private static final int GAP = 4;
   private static final int CONTROL = 150;
   private static final int TOOLTIP_WIDTH = 240;
   private static final int WHITE = -1;
   @Nullable
   private final Screen parent;
   private final List<TeiConfigScreen.Entry> entries = new ArrayList<>();
   private final Set<String> collapsedIds = new HashSet<>();
   private final TeiConfig.Snapshot original;
   @Nullable
   private Button revertButton;
   private EditBox search;
   private double scroll;
   private int listTop;
   private int listBottom;
   private int rowW;
   private int rowX;
   private boolean draggingBar;
   @Nullable
   private TeiBind activeBind;
   private int activeBindOffset;
   private int activeModifiers;
   private int lastModifier;
   @Nullable
   private TeiConfigScreen.Group curGroup;
   @Nullable
   private TeiConfigScreen.Group curSub;
   @Nullable
   private TeiConfigScreen.Entry lastAdded;
   private static final ResourceLocation CONFIG_TEXTURE = TrulyEnoughItems.id("textures/gui/widgets.png");
   private int globalX;
   private int globalY;
   private long resetArmedAt;
   private long globalArmedAt;
   private final List<TeiConfigScreen.Jump> jumps = new ArrayList<>();

   private static List<TeiBind> conflicts(TeiBind self, TeiBind.ModifiedKey key) {
      List<TeiBind> out = new ArrayList<>();
      if (key.isUnbound()) {
         return out;
      } else {
         for (TeiBind other : TeiKeys.ALL) {
            if (other != self) {
               for (TeiBind.ModifiedKey k : other.boundKeys()) {
                  if (!k.isUnbound()
                     && k.modifiers() == key.modifiers()
                     && k.key().getType() == key.key().getType()
                     && k.key().getValue() == key.key().getValue()) {
                     out.add(other);
                     break;
                  }
               }
            }
         }

         return out;
      }
   }

   public TeiConfigScreen(@Nullable Screen parent) {
      super(Component.translatable("tei.configuration.title"));
      this.parent = parent;
      this.original = TeiConfig.snapshot();
   }

   private static boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= (double)x && mx < (double)(x + w) && my >= (double)y && my < (double)(y + h);
   }

   private void click() {
      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   private void setActiveBind(TeiBind bind, int offset) {
      this.activeBind = bind;
      this.activeBindOffset = offset;
      this.activeModifiers = 0;
      this.lastModifier = 0;
      if (this.search != null) {
         this.search.setFocused(false);
      }

      for (TeiConfigScreen.Entry e : this.entries) {
         e.unfocus();
      }
   }

   private void group(String id) {
      TeiConfigScreen.Group g = new TeiConfigScreen.Group(id, Component.translatable("tei.config.group." + id), false);
      this.entries.add(g);
      this.curGroup = g;
      this.curSub = null;
   }

   private void sub(String id) {
      TeiConfigScreen.Group g = new TeiConfigScreen.Group(id, Component.translatable("tei.config.group." + id), true);
      g.group = this.curGroup;
      this.entries.add(g);
      this.curSub = g;
   }

   private void endSub() {
      if (this.lastAdded != null) {
         this.lastAdded.endGroup = true;
      }

      this.curSub = null;
   }

   private void add(TeiConfigScreen.Entry e) {
      e.group = this.curGroup;
      e.sub = this.curSub;
      this.entries.add(e);
      this.lastAdded = e;
   }

   private static Component name(String id) {
      return Component.translatable("tei.config." + id);
   }

   private static Component tip(String id) {
      return Component.translatable("tei.config.tooltip." + id);
   }

   private void bool(String id, TeiConfigSpec.BooleanValue v) {
      this.add(new TeiConfigScreen.BoolRow(name(id), tip(id), v::get, v::set));
   }

   private <E extends Enum<E>> void enumRow(String id, TeiConfigSpec.EnumValue<E> v) {
      this.enumRow(id, v, e -> true);
   }

   private <E extends Enum<E>> void enumRow(String id, TeiConfigSpec.EnumValue<E> v, Predicate<E> filter) {
      this.add(new TeiConfigScreen.EnumRow<>(name(id), tip(id), v::get, v::set, filter));
   }

   private void intRow(String id, TeiConfigSpec.IntValue v, int min, int max) {
      this.add(new TeiConfigScreen.IntRow(name(id), tip(id), v::get, i -> v.set(Integer.valueOf(Mth.clamp(i, min, max)))));
   }

   private void sidebar(TeiConfig.Sidebar sb) {
      String p = "ui." + sb.side + "_sidebar";
      this.sub(p);
      this.add(new TeiConfigScreen.PagesRow(name(p + "_pages"), tip(p + "_pages"), sb));
      this.add(new TeiConfigScreen.SubpanelsRow(name(p + "_subpanels"), tip(p + "_subpanels"), sb));
      this.add(
         new TeiConfigScreen.IntGroupRow(
            name(p + "_size"),
            tip(p + "_size"),
            List.of(Component.translatable("tei.config.sidebar.size.columns"), Component.translatable("tei.config.sidebar.size.rows")),
            i -> sb.sizeValues()[i],
            sb::setSize
         )
      );
      this.add(
         new TeiConfigScreen.IntGroupRow(
            name(p + "_margins"),
            tip(p + "_margins"),
            List.of(
               Component.translatable("tei.config.sidebar.margins.top"),
               Component.translatable("tei.config.sidebar.margins.right"),
               Component.translatable("tei.config.sidebar.margins.bottom"),
               Component.translatable("tei.config.sidebar.margins.left")
            ),
            i -> sb.marginValues()[i],
            sb::setMargin
         )
      );
      this.add(new TeiConfigScreen.AlignRow(name(p + "_align"), tip(p + "_align"), sb));
      this.enumRow(p + "_header", sb.header);
      this.enumRow(p + "_theme", sb.theme);
      this.endSub();
   }

   private void buildEntries() {
      this.entries.clear();
      this.lastAdded = null;
      this.group("general");
      this.bool("general.enabled", TeiConfig.SHOW_ITEM_LIST);
      this.enumRow("general.cheat_mode", TeiConfig.CHEAT_MODE);
      this.enumRow("general.help_level", TeiConfig.HELP_LEVEL, l -> l != TeiConfig.HelpLevel.VERBOSE);
      this.enumRow("general.index_source", TeiConfig.INDEX_SOURCE);
      this.bool("general.recipe_sync_warning", TeiConfig.RECIPE_SYNC_WARNING);
      this.sub("general.search");
      this.add(
         new TeiConfigScreen.EnumRow<>(
            name("ui.search_bar_position"), tip("ui.search_bar_position"), TeiConfig::searchBarPosition, TeiConfig::setSearchBarPosition, e -> true
         )
      );
      this.enumRow("general.search_sidebar", TeiConfig.SEARCH_SIDEBAR, TeiConfig::hasPages);
      this.enumRow("general.search_tooltip_by_default", TeiConfig.SEARCH_TOOLTIP_BY_DEFAULT);
      this.enumRow("general.search_mod_name_by_default", TeiConfig.SEARCH_MOD_NAME_BY_DEFAULT);
      this.enumRow("general.search_tags_by_default", TeiConfig.SEARCH_TAGS_BY_DEFAULT);
      this.bool("general.search_autocomplete", TeiConfig.SEARCH_AUTOCOMPLETE);
      this.bool("general.search_mod_aliases", TeiConfig.SEARCH_MOD_ALIASES);
      this.endSub();
      this.group("ui");
      this.enumRow("ui.recipe_book_action", TeiConfig.RECIPE_BOOK_ACTION);
      this.enumRow("ui.effect_location", TeiConfig.EFFECT_LOCATION);
      this.bool("ui.show_hover_overlay", TeiConfig.SHOW_HOVER_OVERLAY);
      this.sub("ui.mod_id");
      this.bool("ui.append_mod_id", TeiConfig.APPEND_MOD_ID);
      this.bool("ui.append_item_mod_id", TeiConfig.APPEND_ITEM_MOD_ID);
      this.endSub();
      this.bool("ui.miscraft_prevention", TeiConfig.MISCRAFT_PREVENTION);
      this.enumRow("ui.fluid_unit", TeiConfig.FLUID_UNIT);
      this.add(new TeiConfigScreen.BoolRow(name("ui.mirror_sidebars"), tip("ui.mirror_sidebars"), TeiConfig.MIRROR_SIDEBARS::get, TeiConfig::setMirrored));
      this.enumRow("ui.search_sidebar_focus", TeiConfig.SEARCH_SIDEBAR_FOCUS, t -> t != TeiConfig.SidebarType.CHESS);
      this.enumRow("ui.empty_search_sidebar_focus", TeiConfig.EMPTY_SEARCH_SIDEBAR_FOCUS, t -> t != TeiConfig.SidebarType.CHESS);
      this.enumRow("ui.config_button_visibility", TeiConfig.CONFIG_BUTTON_VISIBILITY);
      this.enumRow("ui.recipe_tree_button_visibility", TeiConfig.RECIPE_TREE_BUTTON_VISIBILITY);
      this.sub("ui.recipe_screen");
      this.intRow("ui.maximum_recipe_screen_height", TeiConfig.MAXIMUM_RECIPE_SCREEN_HEIGHT, 0, 100000);
      this.enumRow("ui.recipe_page_mode", TeiConfig.RECIPE_PAGE_MODE);
      this.intRow("ui.minimum_recipe_screen_width", TeiConfig.MINIMUM_RECIPE_SCREEN_WIDTH, 0, 100000);
      this.intRow("ui.recipe_columns", TeiConfig.RECIPE_COLUMNS, 1, 4);
      this.intRow("ui.vertical_margin", TeiConfig.VERTICAL_MARGIN, 0, 100000);
      this.enumRow("ui.workstation_location", TeiConfig.WORKSTATION_LOCATION, s -> s != TeiConfig.SidebarSide.TOP);
      this.bool("ui.lookup_fluid_contents", TeiConfig.LOOKUP_FLUID_CONTENTS);
      this.bool("ui.hide_recipes_with_hidden_items", TeiConfig.HIDE_RECIPES_WITH_HIDDEN_ITEMS);
      this.bool("ui.merge_identical_recipes", TeiConfig.MERGE_IDENTICAL_RECIPES);
      this.bool("ui.bookmarked_recipes_first", TeiConfig.BOOKMARKED_RECIPES_FIRST);
      this.bool("ui.craftable_recipes_first", TeiConfig.CRAFTABLE_RECIPES_FIRST);
      this.bool("ui.ingredients_summary", TeiConfig.INGREDIENTS_SUMMARY);
      this.bool("ui.cycle_ingredients", TeiConfig.CYCLE_INGREDIENTS);
      this.endSub();
      this.sub("ui.recipe_buttons");
      this.bool("ui.recipe_default_button", TeiConfig.RECIPE_DEFAULT_BUTTON);
      this.bool("ui.recipe_tree_button", TeiConfig.RECIPE_TREE_BUTTON);
      this.bool("ui.recipe_fill_button", TeiConfig.RECIPE_FILL_BUTTON);
      this.bool("ui.recipe_screenshot_button", TeiConfig.RECIPE_SCREENSHOT_BUTTON);
      this.endSub();
      this.intRow("ui.recipe_screenshot_scale", TeiConfig.RECIPE_SCREENSHOT_SCALE, 0, 100);

      for (TeiConfig.Sidebar sb : TeiConfig.sidebars()) {
         this.sidebar(sb);
      }

      this.group("binds");
      TeiBind firstCraft = TeiKeys.CRAFTS.get(0);
      TeiBind lastCraft = TeiKeys.CRAFTS.get(TeiKeys.CRAFTS.size() - 1);
      TeiBind firstCheat = TeiKeys.CHEATS.get(0);
      TeiBind lastCheat = TeiKeys.CHEATS.get(TeiKeys.CHEATS.size() - 1);

      for (TeiBind bind : TeiKeys.ALL) {
         if (bind == firstCraft) {
            this.sub("binds.crafts");
         }

         if (bind == firstCheat) {
            this.sub("binds.cheats");
         }

         String id = bind.translationKey.substring(bind.translationKey.lastIndexOf(46) + 1);
         this.add(new TeiConfigScreen.BindRow(bind, tip("binds." + id)));
         if (bind == lastCraft || bind == lastCheat) {
            this.endSub();
         }
      }

      this.group("tei");
      this.bool("ui.show_favorites", TeiConfig.SHOW_FAVORITES);
      this.bool("ui.collapse_stacks", TeiConfig.COLLAPSE_STACKS);
      this.bool("ui.left_click_shows_recipes", TeiConfig.LEFT_CLICK_SHOWS_RECIPES);
      this.bool("ui.show_raw_materials", TeiConfig.SHOW_RAW_MATERIALS);
      this.enumRow("ui.item_list_sort", TeiConfig.ITEM_LIST_SORT);
      this.bool("ui.item_list_sort_descending", TeiConfig.ITEM_LIST_SORT_DESCENDING);
      this.bool("ui.item_list_scrolling", TeiConfig.ITEM_LIST_SCROLLING);
      this.bool("ui.smooth_scrolling", TeiConfig.SMOOTH_SCROLLING);
      this.intRow("ui.smooth_scroll_rate", TeiConfig.SMOOTH_SCROLL_RATE, 1, 90);
      this.enumRow("ui.bookmark_add_position", TeiConfig.BOOKMARK_ADD_POSITION);
      this.bool("ui.show_folder_names", TeiConfig.SHOW_FOLDER_NAMES);
      this.bool("ui.show_mobs", TeiConfig.SHOW_MOBS);
      this.add(new TeiConfigScreen.IdListRow(name("ui.craftables_categories"), tip("ui.craftables_categories"), TeiConfig.CRAFTABLES_CATEGORIES));
      this.bool("ui.cheat_to_hotbar", TeiConfig.CHEAT_TO_HOTBAR);
      this.bool("ui.show_search_aliases", TeiConfig.SHOW_SEARCH_ALIASES);
      this.bool("ui.show_creative_tab_names", TeiConfig.SHOW_CREATIVE_TAB_NAMES);
      this.curGroup = null;
      this.curSub = null;
   }

   protected void init() {
      this.activeBind = null;
      this.buildEntries();
      TeiGlobalConfig.startup();
      this.rowW = Math.min(400, this.width - 60);
      this.rowX = (this.width - this.rowW) / 2;
      this.listTop = 40;
      this.listBottom = this.height - 60;
      int w = Math.min(400, this.width - 40) / 4 * 4;
      int x = (this.width - w) / 2;
      String q = this.search == null ? "" : this.search.getValue();
      this.search = new EditBox(this.font, x + 3, this.height - 51, w / 2 - 4, 18, Component.translatable("tei.config.search"));
      this.search.setHint(Component.translatable("tei.config.search").withStyle(ChatFormatting.DARK_GRAY));
      this.search.setValue(q);
      this.addRenderableWidget(this.search);
      this.revertButton = (Button)this.addRenderableWidget(Button.builder(Component.translatable("tei.config.revert", new Object[]{0}), b -> {
         this.original.restore();
         this.rebuildWidgets();
      }).bounds(x + 2, this.height - 30, w / 2 - 2, 20).build());
      this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.close()).bounds(x + w / 2 + 2, this.height - 30, w / 2 - 2, 20).build());
      this.addRenderableWidget(
         Button.builder(Component.translatable("tei.config.presets"), b -> this.minecraft.setScreen(new TeiConfigScreen.PresetScreen(this)))
            .bounds(x + w / 2 + 2, this.height - 52, w / 2 - 46, 20)
            .build()
      );
      this.addRenderableWidget(
         Button.builder(Component.translatable("tei.config.reset_defaults.button"), b -> {
               long now = System.currentTimeMillis();
               if (now - this.resetArmedAt < 3000L) {
                  this.resetArmedAt = 0L;
                  TeiConfig.resetAll();
                  this.rebuildWidgets();
               } else {
                  this.resetArmedAt = now;
                  b.setMessage(Component.literal("\u21BA").withStyle(ChatFormatting.RED));
                  b.setTooltip(
                     net.minecraft.client.gui.components.Tooltip.create(
                        Component.translatableWithFallback("tei.config.reset_defaults_confirm", "Click again to reset every setting to its default")
                     )
                  );
               }
            })
            .bounds(x + w - 42, this.height - 52, 20, 20)
            .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("tei.config.reset_defaults")))
            .build()
      );
      this.globalX = x + w - 20;
      this.globalY = this.height - 52;
      this.updateChanges();
      this.addJumpButtons();
   }

   static void drawTitle(GuiGraphics g, Font font, int x, int y) {
      TeiNameWidget.render(g, x, y);
   }

   private void addJumpButtons() {
      this.jumps.clear();
      List<String> ids = new ArrayList<>(
         List.of(
            "general",
            "general.search",
            "ui",
            "ui.left_sidebar",
            "ui.right_sidebar",
            "ui.top_sidebar",
            "ui.bottom_sidebar",
            "binds",
            "binds.crafts",
            "binds.cheats"
         )
      );
      List<List<String>> removes = List.of(
         List.of("binds.cheats"),
         List.of("general.search"),
         List.of("ui.top_sidebar", "ui.bottom_sidebar"),
         List.of("binds.crafts"),
         List.of("ui.left_sidebar", "ui.right_sidebar")
      );
      int space = this.listBottom - this.listTop - 10;

      for (List<String> r : removes) {
         if (ids.size() * 16 > space) {
            ids.removeAll(r);
         }
      }

      int y = 40 + (this.listBottom - this.listTop - ids.size() * 16) / 2;

      for (String s : ids) {
         boolean newGroup = !s.contains(".");
         this.jumps.add(new TeiConfigScreen.Jump(s, 2 + (newGroup ? 0 : 8), y, iconU(s), iconV(s)));
         y += 16;
      }
   }

   private static int iconU(String id) {
      return switch (id) {
         case "general.search", "ui.left_sidebar", "binds.crafts" -> 16;
         case "ui.right_sidebar", "binds.cheats" -> 32;
         case "ui.top_sidebar" -> 48;
         case "ui.bottom_sidebar" -> 64;
         default -> 0;
      };
   }

   private static int iconV(String id) {
      String group = id.contains(".") ? id.substring(0, id.indexOf(46)) : id;

      return switch (group) {
         case "ui" -> 16;
         case "binds" -> 32;
         case "dev" -> 48;
         case "tei" -> 64;
         default -> 0;
      };
   }

   @Nullable
   private TeiConfigScreen.Jump jumpAt(double mx, double my) {
      for (TeiConfigScreen.Jump j : this.jumps) {
         if (in(mx, my, j.x(), j.y(), 16, 16)) {
            return j;
         }
      }

      return null;
   }

   private void jump(String id) {
      int y = 0;

      for (TeiConfigScreen.Entry e : this.entries) {
         if (!(e instanceof TeiConfigScreen.Group) && (e.group != null && e.group.id.equals(id) || e.sub != null && e.sub.id.equals(id))) {
            if ((e.group == null || !e.group.collapsed) && (e.sub == null || !e.sub.collapsed)) {
               if (!this.visible(e)) {
                  return;
               } else {
                  this.scroll = (double)Mth.clamp(y - 42, 0, this.maxScroll());
                  return;
               }
            } else {
               if (e.group != null) {
                  e.group.collapsed = false;
                  this.collapsedIds.remove(e.group.id);
               }

               if (e.sub != null) {
                  e.sub.collapsed = false;
                  this.collapsedIds.remove(e.sub.id);
               }

               this.jump(id);
               return;
            }
         }

         if (this.visible(e)) {
            y += e.height() + 4;
         }
      }
   }

   private boolean globalHovered(double mx, double my) {
      return in(mx, my, this.globalX, this.globalY, 20, 20);
   }

   @Nullable
   private TeiConfigScreen.Group currentSection() {
      int y = 0;
      TeiConfigScreen.Group current = null;

      for (TeiConfigScreen.Entry e : this.entries) {
         if (this.visible(e)) {
            if ((double)y > this.scroll) {
               break;
            }

            if (e instanceof TeiConfigScreen.Group) {
               TeiConfigScreen.Group g = (TeiConfigScreen.Group)e;
               if (!g.subGroup) {
                  current = g;
               }
            }

            y += e.height() + 4;
         }
      }

      if (current == null) {
         return null;
      } else {
         int headerY = 0;

         for (TeiConfigScreen.Entry ex : this.entries) {
            if (ex == current) {
               break;
            }

            if (this.visible(ex)) {
               headerY += ex.height() + 4;
            }
         }

         return (double)(headerY + 4) < this.scroll ? current : null;
      }
   }

   private List<FormattedCharSequence> wrap(Component text) {
      List<FormattedCharSequence> lines = new ArrayList<>();

      for (String line : text.getString().split("\n")) {
         lines.addAll(this.font.split(Component.literal(line).withStyle(text.getStyle()), Math.min(this.width / 2 - 16, 240)));
      }

      return lines;
   }

   private void updateChanges() {
      if (this.revertButton != null) {
         int changes = this.original.changes();
         this.revertButton.active = changes > 0;
         this.revertButton.setMessage(Component.translatable("tei.config.revert", new Object[]{changes}));
      }
   }

   private void close() {
      TeiConfig.SPEC.save();
      TeiGlobalConfig.save();
      ItemListOverlay.INSTANCE.refreshSearch();
      this.minecraft.setScreen(this.parent);
   }

   public void onClose() {
      this.close();
   }

   private <E extends Enum<E>> void pickEnum(E current, Predicate<E> filter, Consumer<E> set) {
      List<TeiConfigScreen.Choice> choices = new ArrayList<>();

      for (E e : (E[])current.getDeclaringClass().getEnumConstants()) {
         if (filter.test(e)) {
            Component tooltip = e instanceof TeiConfig.SidebarType
               ? Component.translatable(TeiConfig.enumKey(e) + ".description").withStyle(ChatFormatting.GRAY)
               : null;
            choices.add(new TeiConfigScreen.Choice(TeiConfig.enumText(e), tooltip, () -> set.accept(e)));
         }
      }

      this.minecraft.setScreen(new TeiConfigScreen.PickerScreen(this, choices));
   }

   private String query() {
      return this.search == null ? "" : this.search.getValue().trim().toLowerCase(Locale.ROOT);
   }

   private static boolean matches(TeiConfigScreen.Entry e, String q) {
      if (q.isEmpty() || e.name.getString().toLowerCase(Locale.ROOT).contains(q)) {
         return true;
      } else {
         return e.group != null && e.group.name.getString().toLowerCase(Locale.ROOT).contains(q)
            ? true
            : e.sub != null && e.sub.name.getString().toLowerCase(Locale.ROOT).contains(q);
      }
   }

   private boolean visible(TeiConfigScreen.Entry e) {
      String q = this.query();
      if (!(e instanceof TeiConfigScreen.Group g)) {
         if (e.group != null && e.group.collapsed) {
            return false;
         } else {
            return e.sub != null && e.sub.collapsed ? false : matches(e, q);
         }
      } else if (g.subGroup && g.group != null && g.group.collapsed) {
         return false;
      } else {
         for (TeiConfigScreen.Entry c : this.entries) {
            if (!(c instanceof TeiConfigScreen.Group) && (c.group == g || c.sub == g) && matches(c, q)) {
               return true;
            }
         }

         return false;
      }
   }

   private int contentHeight() {
      int h = 0;

      for (TeiConfigScreen.Entry e : this.entries) {
         if (this.visible(e)) {
            h += e.height() + 4;
         }
      }

      return h;
   }

   public void render(GuiGraphics g, int mx, int my, float pt) {
      this.updateChanges();
      if (this.resetArmedAt != 0L && System.currentTimeMillis() - this.resetArmedAt >= 3000L) {
         this.resetArmedAt = 0L;
         this.rebuildWidgets();
      }

      super.render(g, mx, my, pt);
      drawTitle(g, this.font, this.width / 2, 16);
      TeiConfigScreen.Group section = this.currentSection();
      if (section != null) {
         g.drawCenteredString(this.font, section.name, this.width / 2, 28, -6250336);
      }

      g.fill(0, this.listTop - 2, this.width, this.listTop - 1, 1442840575);
      g.fill(0, this.listBottom + 1, this.width, this.listBottom + 2, 1442840575);
      int maxScroll = this.maxScroll();
      this.scroll = Mth.clamp(this.scroll, 0.0, (double)maxScroll);
      g.enableScissor(0, this.listTop, this.width, this.listBottom);
      int y = this.listTop + 4 - (int)this.scroll;
      boolean inList = my >= this.listTop && my < this.listBottom;

      for (TeiConfigScreen.Entry e : this.entries) {
         if (this.visible(e)) {
            if (y + e.height() >= this.listTop && y <= this.listBottom) {
               e.render(g, this.rowX + 2, y, this.rowW - 3, inList ? mx : -1000, inList ? my : -1000, pt);
            }

            y += e.height() + 4;
         }
      }

      g.disableScissor();
      TeiConfigScreen.Jump hoveredJump = this.activeBind == null ? this.jumpAt((double)mx, (double)my) : null;

      for (TeiConfigScreen.Jump j : this.jumps) {
         if (j == hoveredJump) {
            g.setColor(0.5F, 0.6F, 1.0F, 1.0F);
         }

         TeiDraw.tex(g, CONFIG_TEXTURE, j.x(), j.y(), 128 + j.u(), 72 + j.v(), 16, 16);
         g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      }

      boolean globalHover = this.activeBind == null && this.globalHovered((double)mx, (double)my);
      TeiDraw.tex(g, TeiDraw.BUTTONS, this.globalX, this.globalY, 164, (TeiGlobalConfig.useGlobalConfig ? 40 : 0) + (globalHover ? 20 : 0), 20, 20);
      if (hoveredJump != null) {
         g.renderTooltip(this.font, Component.translatable("tei.config.group." + hoveredJump.id()), mx, my);
      } else if (globalHover) {
         List<FormattedCharSequence> globalTip = this.wrap(Component.translatable("tei.config.global"));
         if (System.currentTimeMillis() - this.globalArmedAt < 3000L) {
            globalTip.addAll(
               this.wrap(
                  Component.translatableWithFallback(
                        "tei.config.global_confirm", "Click again: load the global config over these settings (Revert undoes it until you close this screen)"
                     )
                     .withStyle(ChatFormatting.RED)
               )
            );
         }

         g.renderTooltip(this.font, globalTip, mx, my);
      }

      if (maxScroll > 0) {
         int track = this.listBottom - this.listTop;
         int thumb = Math.max(16, track * track / (maxScroll + track));
         int ty = this.listTop + (int)((double)(track - thumb) * this.scroll / (double)maxScroll);
         int sx = this.rowX + this.rowW + 6;
         g.fill(sx, this.listTop, sx + 6, this.listBottom, -16777216);
         g.fill(sx, ty, sx + 6, ty + thumb, -8355712);
         g.fill(sx, ty, sx + 5, ty + thumb - 1, -4144960);
      }

      if (this.activeBind == null && !this.draggingBar) {
         TeiConfigScreen.Entry hovered = this.entryAt((double)mx, (double)my);
         List<Component> tip = hovered == null ? null : hovered.tooltip(mx, my);
         if (tip != null) {
            List<FormattedCharSequence> lines = new ArrayList<>();

            for (Component c : tip) {
               for (String line : c.getString().split("\n")) {
                  lines.addAll(this.font.split(Component.literal(line).withStyle(c.getStyle()), Math.min(this.width / 2 - 16, 240)));
               }
            }

            if (!lines.isEmpty()) {
               g.renderTooltip(this.font, lines, mx, my);
            }
         }
      }
   }

   @Nullable
   private TeiConfigScreen.Entry entryAt(double mx, double my) {
      if (!(my < (double)this.listTop) && !(my >= (double)this.listBottom)) {
         int y = this.listTop + 4 - (int)this.scroll;

         for (TeiConfigScreen.Entry e : this.entries) {
            if (this.visible(e)) {
               if (my >= (double)y && my < (double)(y + e.height()) && mx >= (double)this.rowX && mx < (double)(this.rowX + this.rowW)) {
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

   private int maxScroll() {
      return Math.max(0, this.contentHeight() - (this.listBottom - this.listTop - 4) + 40);
   }

   private void scrollTo(double my) {
      int max = this.maxScroll();
      int track = this.listBottom - this.listTop;
      int thumb = Math.max(16, track * track / (max + track));
      this.scroll = Mth.clamp((my - (double)this.listTop - (double)thumb / 2.0) / (double)Math.max(1, track - thumb) * (double)max, 0.0, (double)max);
   }

   private void pushModifier(int modifier) {
      this.activeModifiers = this.activeModifiers | TeiBind.maskFromCode(this.lastModifier);
      this.lastModifier = modifier;
      this.activeModifiers = this.activeModifiers & ~TeiBind.maskFromCode(modifier);
   }

   public boolean mouseClicked(double mx, double my, int button) {
      if (this.activeBind != null) {
         if (!dev.lorp.tei.client.TeiKeys.allowsMouse(this.activeBind, button)) {
            this.activeBind = null;
            return true;
         }

         this.pushModifier(0);
         this.activeBind.setBind(this.activeBindOffset, TeiBind.mouse(button, this.activeModifiers));
         this.activeBind = null;
         return true;
      } else {
         TeiConfigScreen.Jump jump = this.jumpAt(mx, my);
         if (jump != null) {
            this.click();
            this.jump(jump.id());
            return true;
         } else if (button == 0 && this.globalHovered(mx, my)) {
            this.click();
            long now = System.currentTimeMillis();
            if (!TeiGlobalConfig.useGlobalConfig && TeiGlobalConfig.hasGlobalFile() && now - this.globalArmedAt >= 3000L) {
               this.globalArmedAt = now;
               return true;
            }

            this.globalArmedAt = 0L;
            TeiGlobalConfig.setGlobalState(!TeiGlobalConfig.useGlobalConfig);
            this.rebuildWidgets();
            return true;
         } else if (button == 1 && this.search != null && this.search.isMouseOver(mx, my)) {
            this.search.setValue("");
            this.setFocused(this.search);
            this.search.setFocused(true);
            return true;
         } else {
            for (TeiConfigScreen.Entry e : this.entries) {
               e.unfocus();
            }

            int sx = this.rowX + this.rowW + 6;
            if (button == 0 && this.maxScroll() > 0 && mx >= (double)sx && mx < (double)(sx + 6) && my >= (double)this.listTop && my < (double)this.listBottom) {
               this.draggingBar = true;
               this.scrollTo(my);
               return true;
            } else {
               TeiConfigScreen.Entry e = this.entryAt(mx, my);
               return e != null && e.mouseClicked(mx, my, button) ? true : super.mouseClicked(mx, my, button);
            }
         }
      }
   }

   public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
      if (this.draggingBar) {
         this.scrollTo(my);
         return true;
      } else {
         return super.mouseDragged(mx, my, button, dx, dy);
      }
   }

   public boolean mouseReleased(double mx, double my, int button) {
      if (this.draggingBar) {
         this.draggingBar = false;
         return true;
      } else {
         return super.mouseReleased(mx, my, button);
      }
   }

   public boolean mouseScrolled(double mx, double my, double dx, double dy) {
      this.scroll -= dy * 20.0;
      return true;
   }

   public boolean keyPressed(int key, int scan, int mods) {
      if (this.activeBind != null) {
         if (TeiBind.maskFromCode(key) != 0) {
            this.pushModifier(key);
         } else {
            this.pushModifier(0);
            if (key != 256) {
               this.activeBind.setBind(this.activeBindOffset, TeiBind.key(key, this.activeModifiers));
            }

            this.activeBind = null;
         }

         return true;
      } else {
         for (TeiConfigScreen.Entry e : this.entries) {
            if (e.keyPressed(key, scan, mods)) {
               return true;
            }
         }

         return super.keyPressed(key, scan, mods);
      }
   }

   public boolean keyReleased(int key, int scan, int mods) {
      if (this.activeBind != null) {
         this.activeModifiers = this.activeModifiers & ~TeiBind.maskFromCode(key);
         if (key == this.lastModifier) {
            this.activeBind.setBind(this.activeBindOffset, TeiBind.key(key, this.activeModifiers));
            this.activeBind = null;
         }

         return true;
      } else {
         return super.keyReleased(key, scan, mods);
      }
   }

   public boolean charTyped(char c, int mods) {
      if (this.activeBind != null) {
         return true;
      } else {
         for (TeiConfigScreen.Entry e : this.entries) {
            if (e.charTyped(c, mods)) {
               return true;
            }
         }

         return super.charTyped(c, mods);
      }
   }

   private final class AlignRow extends TeiConfigScreen.Row {
      final Button horizontal;
      final Button vertical;

      AlignRow(Component name, @Nullable Component tooltip, TeiConfig.Sidebar sb) {
         super(name, tooltip);
         this.horizontal = Button.builder(
               TeiConfig.enumText(sb.horizontal()), b -> TeiConfigScreen.this.pickEnum(sb.horizontal(), h -> true, h -> sb.setAlign(h, sb.vertical()))
            )
            .size(106, 20)
            .build();
         this.vertical = Button.builder(
               TeiConfig.enumText(sb.vertical()), b -> TeiConfigScreen.this.pickEnum(sb.vertical(), v -> true, v -> sb.setAlign(sb.horizontal(), v))
            )
            .size(106, 20)
            .build();
      }

      @Override
      int controlWidth() {
         return 219;
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         this.horizontal.setPosition(this.right() - 106 - 106 - 7, y);
         this.vertical.setPosition(this.right() - 106, y);
         this.horizontal.render(g, mx, my, pt);
         this.vertical.render(g, mx, my, pt);
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         return this.horizontal.mouseClicked(mx, my, b) || this.vertical.mouseClicked(mx, my, b);
      }
   }

   private final class BindRow extends TeiConfigScreen.Row {
      final TeiBind bind;
      final List<Button> buttons = new ArrayList<>();

      BindRow(TeiBind bind, @Nullable Component tooltip) {
         super(Component.translatable(bind.translationKey), tooltip);
         this.bind = bind;
         this.rebuild();
      }

      void rebuild() {
         this.buttons.clear();
         List<TeiBind.ModifiedKey> keys = this.bind.boundKeys();

         for (int i = 0; i < keys.size(); i++) {
            int j = i;
            this.buttons
               .add(Button.builder(keys.get(i).getKeyText(ChatFormatting.RESET), b -> TeiConfigScreen.this.setActiveBind(this.bind, j)).size(200, 20).build());
         }
      }

      @Override
      int controlWidth() {
         return 224;
      }

      @Override
      int height() {
         List<TeiBind.ModifiedKey> keys = this.bind.boundKeys();
         int n = keys.size();
         int size = n * 24;
         if (n > 1 && keys.get(n - 1).isUnbound() && (TeiConfigScreen.this.activeBind != this.bind || TeiConfigScreen.this.activeBindOffset != n - 1)) {
            size -= 24;
         }

         return size - 4;
      }

      void layout(int y) {
         List<TeiBind.ModifiedKey> keys = this.bind.boundKeys();
         if (this.buttons.size() != keys.size()) {
            this.rebuild();
         }

         int h = 0;

         for (int i = 0; i < this.buttons.size(); i++) {
            Button button = this.buttons.get(i);
            button.setWidth(200);
            button.setPosition(this.right() - 224, y + h);
            if (TeiConfigScreen.this.activeBind == this.bind && TeiConfigScreen.this.activeBindOffset == i) {
               if (TeiConfigScreen.this.lastModifier == 0) {
                  button.setMessage(Component.literal("...").withStyle(ChatFormatting.YELLOW));
               } else {
                  button.setMessage(TeiBind.key(TeiConfigScreen.this.lastModifier, TeiConfigScreen.this.activeModifiers).getKeyText(ChatFormatting.YELLOW));
               }
            } else if (keys.get(i).isUnbound() && i > 0) {
               button.setWidth(20);
               button.setPosition(this.right() - 20, y);
               button.setMessage(Component.literal("+").withStyle(ChatFormatting.AQUA));
            } else {
               TeiBind.ModifiedKey k = keys.get(i);
               boolean conflict = k.key().getType() != Type.MOUSE && !TeiConfigScreen.conflicts(this.bind, k).isEmpty();
               button.setMessage(k.getKeyText(conflict ? ChatFormatting.RED : ChatFormatting.RESET));
            }

            h += 24;
         }
      }

      @Nullable
      @Override
      List<Component> tooltip(int mx, int my) {
         List<Component> out = new ArrayList<>();
         List<Component> base = super.tooltip(mx, my);
         if (base != null) {
            out.addAll(base);
         }

         for (TeiBind.ModifiedKey k : this.bind.boundKeys()) {
            if (!k.isUnbound()) {
               List<TeiBind> others = TeiConfigScreen.conflicts(this.bind, k);
               if (!others.isEmpty()) {
                  MutableComponent names = Component.empty();

                  for (int i = 0; i < others.size(); i++) {
                     if (i > 0) {
                        names.append(", ");
                     }

                     names.append(Component.translatable(others.get(i).translationKey));
                  }

                  out.add(
                     Component.translatable("tei.config.bind_conflict", new Object[]{k.getKeyText(ChatFormatting.RESET), names}).withStyle(ChatFormatting.GOLD)
                  );
               }
            }
         }

         out.add(Component.translatableWithFallback("tei.config.bind_hint", "Right click: unbind · Esc while binding: cancel").withStyle(ChatFormatting.DARK_GRAY));

         return out.isEmpty() ? null : out;
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         this.layout(y);

         for (Button b : this.buttons) {
            b.render(g, mx, my, pt);
         }
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         for (int i = 0; i < this.buttons.size(); i++) {
            Button button = this.buttons.get(i);
            if (b == 1 && button.visible && button.isMouseOver(mx, my)) {
               if (!this.bind.boundKeys().get(i).isUnbound()) {
                  TeiConfigScreen.this.click();
                  this.bind.setBind(i, TeiBind.UNBOUND);
               }

               return true;
            }

            if (button.mouseClicked(mx, my, b)) {
               return true;
            }
         }

         return false;
      }
   }

   private final class BoolRow extends TeiConfigScreen.Row {
      final Supplier<Boolean> get;
      final Button button;

      BoolRow(Component name, @Nullable Component tooltip, Supplier<Boolean> get, Consumer<Boolean> set) {
         super(name, tooltip);
         this.get = get;
         this.button = Button.builder(this.text(), b -> {
            set.accept(!get.get());
            b.setMessage(this.text());
         }).size(150, 20).build();
      }

      Component text() {
         return this.get.get() ? Component.literal("true").withStyle(ChatFormatting.GREEN) : Component.literal("false").withStyle(ChatFormatting.RED);
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         this.button.setPosition(this.right() - 150, y);
         this.button.render(g, mx, my, pt);
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         return this.button.mouseClicked(mx, my, b);
      }
   }

   private static record Choice(Component name, @Nullable Component tooltip, Runnable action) {
   }

   private abstract class Entry {
      final Component name;
      @Nullable
      final Component tooltip;
      @Nullable
      TeiConfigScreen.Group group;
      @Nullable
      TeiConfigScreen.Group sub;
      boolean endGroup;

      Entry(Component name, @Nullable Component tooltip) {
         this.name = name;
         this.tooltip = tooltip;
      }

      int height() {
         return 20;
      }

      abstract void render(GuiGraphics var1, int var2, int var3, int var4, int var5, int var6, float var7);

      boolean mouseClicked(double mx, double my, int button) {
         return false;
      }

      boolean keyPressed(int key, int scan, int mods) {
         return false;
      }

      boolean charTyped(char c, int mods) {
         return false;
      }

      void unfocus() {
      }

      @Nullable
      List<Component> tooltip(int mx, int my) {
         return this.tooltip == null ? null : List.of(this.tooltip);
      }
   }

   private final class EnumRow<E extends Enum<E>> extends TeiConfigScreen.Row {
      final Button button;

      EnumRow(Component name, @Nullable Component tooltip, Supplier<E> get, Consumer<E> set, Predicate<E> filter) {
         super(name, tooltip);
         this.button = Button.builder(TeiConfig.enumText(get.get()), b -> TeiConfigScreen.this.pickEnum(get.get(), filter, set)).size(150, 20).build();
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         this.button.setPosition(this.right() - 150, y);
         this.button.render(g, mx, my, pt);
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         return this.button.mouseClicked(mx, my, b);
      }
   }

   private final class Group extends TeiConfigScreen.Entry {
      final String id;
      final boolean subGroup;
      boolean collapsed;

      Group(String id, Component name, boolean subGroup) {
         super(name, null);
         this.id = id;
         this.subGroup = subGroup;
         this.collapsed = TeiConfigScreen.this.collapsedIds.contains(id);
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         boolean hovered = TeiConfigScreen.in((double)mx, (double)my, x, y, w, 20);
         if (this.subGroup) {
            g.drawString(TeiConfigScreen.this.font, this.name, x + 20, y + 6, -1);
            if (hovered || this.collapsed) {
               g.drawString(TeiConfigScreen.this.font, this.collapsed ? "[+]" : "[-]", x, y + 6, -1);
            }
         } else {
            g.drawCenteredString(TeiConfigScreen.this.font, this.name, x + w / 2, y + 6, -1);
            if (hovered || this.collapsed) {
               g.drawString(
                  TeiConfigScreen.this.font, this.collapsed ? "[+]" : "[-]", x + w / 2 - TeiConfigScreen.this.font.width(this.name) / 2 - 20, y + 6, -1
               );
            }
         }
      }

      @Override
      boolean mouseClicked(double mx, double my, int button) {
         this.collapsed = !this.collapsed;
         if (this.collapsed) {
            TeiConfigScreen.this.collapsedIds.add(this.id);
         } else {
            TeiConfigScreen.this.collapsedIds.remove(this.id);
         }

         TeiConfigScreen.this.click();
         return true;
      }
   }

   private interface IndexSetter {
      void set(int var1, int var2);
   }

   private final class IntEdit {
      final EditBox box;
      final IntSupplier get;
      final IntConsumer set;
      final int width;
      int x;
      int y;

      IntEdit(int width, IntSupplier get, IntConsumer set) {
         this.width = width;
         this.get = get;
         this.set = set;
         this.box = new EditBox(TeiConfigScreen.this.font, 0, 0, width - 14, 18, Component.empty());
         this.box.setValue(String.valueOf(get.getAsInt()));
         this.box.setFilter(s -> s.matches("-?[0-9]*"));
         this.box.setResponder(s -> {
            try {
               set.accept(s.isBlank() ? 0 : Integer.parseInt(s));
            } catch (NumberFormatException var3) {
            }
         });
      }

      void setPosition(int x, int y) {
         this.x = x;
         this.y = y;
         this.box.setPosition(x + 1, y + 1);
      }

      boolean contains(double mx, double my) {
         return TeiConfigScreen.in(mx, my, this.x, this.y, this.width, 20);
      }

      void render(GuiGraphics g, int mx, int my, float pt) {
         this.box.render(g, mx, my, pt);
         int bx = this.x + this.width - 12;
         TeiDraw.tex(g, TeiDraw.BUTTONS, bx, this.y, 232, 48 + (TeiConfigScreen.in((double)mx, (double)my, bx, this.y, 12, 10) ? 10 : 0), 12, 10);
         TeiDraw.tex(g, TeiDraw.BUTTONS, bx, this.y + 10, 244, 48 + (TeiConfigScreen.in((double)mx, (double)my, bx, this.y + 10, 12, 10) ? 10 : 0), 12, 10);
      }

      boolean mouseClicked(double mx, double my, int b) {
         int bx = this.x + this.width - 12;
         int inc = Screen.hasShiftDown() ? 10 : (Screen.hasControlDown() ? 5 : 1);
         if (TeiConfigScreen.in(mx, my, bx, this.y, 12, 10)) {
            this.step(inc);
            return true;
         } else if (TeiConfigScreen.in(mx, my, bx, this.y + 10, 12, 10)) {
            this.step(-inc);
            return true;
         } else {
            boolean over = this.box.isMouseOver(mx, my);
            this.box.setFocused(over);
            return over && this.box.mouseClicked(mx, my, b);
         }
      }

      void step(int d) {
         this.set.accept(this.get.getAsInt() + d);
         this.box.setValue(String.valueOf(this.get.getAsInt()));
         TeiConfigScreen.this.click();
      }

      boolean keyPressed(int key, int scan, int mods) {
         return this.box.isFocused() && this.box.keyPressed(key, scan, mods);
      }

      boolean charTyped(char c, int mods) {
         return this.box.isFocused() && this.box.charTyped(c, mods);
      }

      void unfocus() {
         this.box.setFocused(false);
      }
   }

   private final class IntGroupRow extends TeiConfigScreen.Row {
      final List<TeiConfigScreen.IntEdit> edits = new ArrayList<>();
      final List<Component> labels;

      IntGroupRow(Component name, @Nullable Component tooltip, List<Component> labels, IntUnaryOperator get, TeiConfigScreen.IndexSetter set) {
         super(name, tooltip);
         this.labels = labels;

         for (int i = 0; i < labels.size(); i++) {
            int f = i;
            this.edits.add(TeiConfigScreen.this.new IntEdit(this.editWidth(), () -> get.applyAsInt(f), v -> set.set(f, v)));
         }
      }

      int editWidth() {
         return this.labels.size() > 2 ? 40 : 99;
      }

      int spacing() {
         return this.labels.size() > 2 ? 19 : 20;
      }

      @Override
      int controlWidth() {
         return this.labels.size() * this.editWidth() + (this.labels.size() - 1) * this.spacing();
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         int es = this.edits.size();
         int ew = this.editWidth();
         int sp = this.spacing();

         for (int i = 0; i < es; i++) {
            int fromRight = es - i;
            int extra = es > 2 && i < 2 ? -1 : 0;
            this.edits.get(i).setPosition(this.right() - ew * fromRight - sp * (fromRight - 1) + extra, y);
            this.edits.get(i).render(g, mx, my, pt);
         }
      }

      @Nullable
      @Override
      List<Component> tooltip(int mx, int my) {
         for (int i = 0; i < this.edits.size(); i++) {
            if (this.edits.get(i).contains((double)mx, (double)my)) {
               return List.of(this.labels.get(i));
            }
         }

         return super.tooltip(mx, my);
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         for (TeiConfigScreen.IntEdit e : this.edits) {
            if (e.mouseClicked(mx, my, b)) {
               return true;
            }
         }

         return false;
      }

      @Override
      boolean keyPressed(int key, int scan, int mods) {
         for (TeiConfigScreen.IntEdit e : this.edits) {
            if (e.keyPressed(key, scan, mods)) {
               return true;
            }
         }

         return false;
      }

      @Override
      boolean charTyped(char c, int mods) {
         for (TeiConfigScreen.IntEdit e : this.edits) {
            if (e.charTyped(c, mods)) {
               return true;
            }
         }

         return false;
      }

      @Override
      void unfocus() {
         this.edits.forEach(TeiConfigScreen.IntEdit::unfocus);
      }
   }

   private final class IdListRow extends TeiConfigScreen.Row {
      final EditBox box;

      IdListRow(Component name, @Nullable Component tooltip, TeiConfigSpec.ConfigValue<List<? extends String>> value) {
         super(name, tooltip);
         this.box = new EditBox(TeiConfigScreen.this.font, 0, 0, 148, 18, Component.empty());
         this.box.setMaxLength(2048);
         this.box.setValue(String.join(", ", value.get()));
         this.box.setResponder(text -> {
            List<String> ids = new ArrayList<>();

            for (String part : text.split(",")) {
               String id = part.strip();
               if (!id.isEmpty() && net.minecraft.resources.ResourceLocation.tryParse(id) != null && !ids.contains(id)) {
                  ids.add(id);
               }
            }

            value.set(ids);
         });
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         this.box.setPosition(this.right() - 149, y + 1);
         this.box.render(g, mx, my, pt);
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         boolean over = this.box.isMouseOver(mx, my);
         this.box.setFocused(over);
         return over && this.box.mouseClicked(mx, my, b);
      }

      @Override
      boolean keyPressed(int key, int scan, int mods) {
         return this.box.isFocused() && this.box.keyPressed(key, scan, mods);
      }

      @Override
      boolean charTyped(char c, int mods) {
         return this.box.isFocused() && this.box.charTyped(c, mods);
      }

      @Override
      void unfocus() {
         this.box.setFocused(false);
      }
   }

   private final class IntRow extends TeiConfigScreen.Row {
      final TeiConfigScreen.IntEdit edit;

      IntRow(Component name, @Nullable Component tooltip, IntSupplier get, IntConsumer set) {
         super(name, tooltip);
         this.edit = TeiConfigScreen.this.new IntEdit(150, get, set);
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         this.edit.setPosition(this.right() - 150, y);
         this.edit.render(g, mx, my, pt);
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         return this.edit.mouseClicked(mx, my, b);
      }

      @Override
      boolean keyPressed(int key, int scan, int mods) {
         return this.edit.keyPressed(key, scan, mods);
      }

      @Override
      boolean charTyped(char c, int mods) {
         return this.edit.charTyped(c, mods);
      }

      @Override
      void unfocus() {
         this.edit.unfocus();
      }
   }

   private static record Jump(String id, int x, int y, int u, int v) {
   }

   private final class PagesRow extends TeiConfigScreen.Row {
      final List<Button> buttons = new ArrayList<>();
      final Button plus;

      PagesRow(Component name, @Nullable Component tooltip, TeiConfig.Sidebar sb) {
         super(name, tooltip);
         Predicate<TeiConfig.SidebarType> filter = t -> t != TeiConfig.SidebarType.CHESS || sb.canShowChess();
         List<TeiConfig.SidebarType> pages = sb.pageTypes();

         for (int i = 0; i < pages.size(); i++) {
            int j = i;
            TeiConfig.SidebarType type = pages.get(i);
            this.buttons.add(Button.builder(TeiConfig.enumText(type), b -> TeiConfigScreen.this.pickEnum(type, filter, t -> {
                  List<TeiConfig.SidebarType> p = sb.pageTypes();
                  if (j < p.size()) {
                     p.set(j, t);
                  }

                  sb.setPages(p);
               })).size(194, 20).build());
         }

         this.plus = Button.builder(Component.literal("+"), b -> TeiConfigScreen.this.pickEnum(TeiConfig.SidebarType.INDEX, filter, t -> {
               List<TeiConfig.SidebarType> p = sb.pageTypes();
               p.add(t);
               sb.setPages(p);
            })).size(20, 20).build();
      }

      @Override
      int controlWidth() {
         return 218;
      }

      @Override
      int height() {
         return this.buttons.isEmpty() ? 20 : this.buttons.size() * 24 - 4;
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         int h = 0;

         for (Button b : this.buttons) {
            b.setPosition(this.right() - 218, y + h);
            b.render(g, mx, my, pt);
            h += 24;
         }

         this.plus.setPosition(this.right() - 20, y);
         this.plus.render(g, mx, my, pt);
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         for (Button button : this.buttons) {
            if (button.mouseClicked(mx, my, b)) {
               return true;
            }
         }

         return this.plus.mouseClicked(mx, my, b);
      }
   }

   private static final class PickerScreen extends Screen {
      private final TeiConfigScreen parent;
      private final List<TeiConfigScreen.Choice> choices;
      private final List<Button> buttons = new ArrayList<>();
      private double scroll;

      PickerScreen(TeiConfigScreen parent, List<TeiConfigScreen.Choice> choices) {
         super(Component.translatable("tei.configuration.title"));
         this.parent = parent;
         this.choices = choices;
      }

      protected void init() {
         this.buttons.clear();

         for (TeiConfigScreen.Choice c : this.choices) {
            this.buttons.add(Button.builder(c.name(), b -> {
               c.action().run();
               this.onClose();
            }).size(200, 20).build());
         }

         this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).bounds(this.width / 2 - 100, this.height - 30, 200, 20).build()
         );
      }

      private int maxScroll() {
         return Math.max(0, this.choices.size() * 24 - (this.height - 80));
      }

      public void render(GuiGraphics g, int mx, int my, float pt) {
         super.render(g, mx, my, pt);
         TeiConfigScreen.drawTitle(g, this.font, this.width / 2, 16);
         this.scroll = Mth.clamp(this.scroll, 0.0, (double)this.maxScroll());
         boolean inList = my >= 40 && my < this.height - 40;
         g.enableScissor(0, 40, this.width, this.height - 40);
         int y = 44 - (int)this.scroll;
         TeiConfigScreen.Choice hovered = null;

         for (int i = 0; i < this.buttons.size(); i++) {
            Button b = this.buttons.get(i);
            b.setPosition(this.width / 2 - 100, y);
            b.render(g, inList ? mx : -1000, inList ? my : -1000, pt);
            if (inList && TeiConfigScreen.in((double)mx, (double)my, this.width / 2 - 100, y, 200, 20)) {
               hovered = this.choices.get(i);
            }

            y += 24;
         }

         g.disableScissor();
         if (hovered != null && hovered.tooltip() != null) {
            g.renderTooltip(this.font, hovered.tooltip(), mx, my);
         }
      }

      public boolean mouseClicked(double mx, double my, int button) {
         if (my >= 40.0 && my < (double)(this.height - 40)) {
            for (Button b : this.buttons) {
               if (b.mouseClicked(mx, my, button)) {
                  return true;
               }
            }
         }

         return super.mouseClicked(mx, my, button);
      }

      public boolean mouseScrolled(double mx, double my, double dx, double dy) {
         this.scroll = Mth.clamp(this.scroll - dy * 20.0, 0.0, (double)this.maxScroll());
         return true;
      }

      public void onClose() {
         this.minecraft.setScreen(this.parent);
      }
   }

   private static final class PresetScreen extends Screen {
      private final TeiConfigScreen parent;
      private Button resetButton;
      private double scroll;
      private final List<Object> rows = new ArrayList<>();
      private final List<TeiConfigPresets.Preset> presets = new ArrayList<>();

      PresetScreen(TeiConfigScreen parent) {
         super(Component.translatable("tei.config.presets"));
         this.parent = parent;
      }

      protected void init() {
         int w = Math.min(400, this.width - 40);
         int x = (this.width - w) / 2;
         this.resetButton = (Button)this.addRenderableWidget(Button.builder(Component.translatable("tei.config.revert", new Object[]{0}), b -> {
            this.parent.original.restore();
            this.updateChanges();
         }).bounds(x + 2, this.height - 30, w / 2 - 2, 20).build());
         this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).bounds(x + w / 2 + 2, this.height - 30, w / 2 - 2, 20).build());
         this.rows.clear();
         this.presets.clear();

         for (TeiConfigPresets.Preset p : TeiConfigPresets.ALL) {
            if (p.group() != null) {
               this.rows.add(Component.translatable("tei.config.presets." + p.group()));
               this.presets.add(null);
            }

            this.rows.add(Button.builder(Component.translatable("tei.config.presets." + p.id()), b -> {
               p.action().run();
               this.updateChanges();
            }).size(200, 20).build());
            this.presets.add(p);
         }

         this.updateChanges();
      }

      void updateChanges() {
         int changes = this.parent.original.changes();
         this.resetButton.active = changes > 0;
         this.resetButton.setMessage(Component.translatable("tei.config.revert", new Object[]{changes}));
      }

      private int maxScroll() {
         return Math.max(0, this.rows.size() * 24 - (this.height - 80) + 4);
      }

      public void render(GuiGraphics g, int mx, int my, float pt) {
         this.updateChanges();
         super.render(g, mx, my, pt);
         TeiConfigScreen.drawTitle(g, this.font, this.width / 2, 16);
         this.scroll = Mth.clamp(this.scroll, 0.0, (double)this.maxScroll());
         boolean inList = my >= 40 && my < this.height - 40;
         g.enableScissor(0, 40, this.width, this.height - 40);
         int y = 44 - (int)this.scroll;
         TeiConfigPresets.Preset hovered = null;

         for (int i = 0; i < this.rows.size(); i++) {
            Object row = this.rows.get(i);
            if (row instanceof Component c) {
               g.drawCenteredString(this.font, c, this.width / 2, y + 3, -1);
            } else if (row instanceof Button b) {
               b.setPosition(this.width / 2 - 100, y);
               b.render(g, inList ? mx : -1000, inList ? my : -1000, pt);
               if (inList && TeiConfigScreen.in((double)mx, (double)my, this.width / 2 - 100, y, 200, 20)) {
                  hovered = this.presets.get(i);
               }
            }

            y += 24;
         }

         g.disableScissor();
         if (hovered != null) {
            g.renderTooltip(this.font, this.parent.wrap(Component.translatable("tei.config.tooltip.presets." + hovered.id())), mx, my);
         }
      }

      public boolean mouseClicked(double mx, double my, int button) {
         if (my >= 40.0 && my < (double)(this.height - 40)) {
            for (Object row : this.rows) {
               if (row instanceof Button b && b.mouseClicked(mx, my, button)) {
                  return true;
               }
            }
         }

         return super.mouseClicked(mx, my, button);
      }

      public boolean mouseScrolled(double mx, double my, double dx, double dy) {
         this.scroll = Mth.clamp(this.scroll - dy * 20.0, 0.0, (double)this.maxScroll());
         return true;
      }

      public void onClose() {
         this.minecraft.setScreen(this.parent);
      }
   }

   private abstract class Row extends TeiConfigScreen.Entry {
      int cx;
      int cw;

      Row(Component name, @Nullable Component tooltip) {
         super(name, tooltip);
      }

      int controlWidth() {
         return 150;
      }

      void frame(GuiGraphics g, int x, int y, int w) {
         int h = this.height();
         if (this.sub != null) {
            g.fill(x + 4, y + h / 2 - 1, x + 10, y + h / 2 + 1, -1);
            if (this.endGroup) {
               g.fill(x + 2, y - 4, x + 4, y + h / 2 + 1, -1);
            } else {
               g.fill(x + 2, y - 4, x + 4, y + h, -1);
            }

            x += 10;
            w -= 10;
         }

         this.cx = x;
         this.cw = w;
         g.fill(x, y, x + w, y + h, 1711276032);
         TeiDraw.fit(g, TeiConfigScreen.this.font, this.name, x + 6, y + 6, w - this.controlWidth() - 12);
      }

      int right() {
         return this.cx + this.cw;
      }
   }

   private final class SubpanelsRow extends TeiConfigScreen.Row {
      final List<Button> buttons = new ArrayList<>();
      final List<TeiConfigScreen.IntEdit> edits = new ArrayList<>();
      final Button plus;

      SubpanelsRow(Component name, @Nullable Component tooltip, TeiConfig.Sidebar sb) {
         super(name, tooltip);
         Predicate<TeiConfig.SidebarType> filter = t -> t != TeiConfig.SidebarType.CHESS;
         List<TeiConfig.Sidebar.Subpanel> subs = sb.subpanelList();

         for (int i = 0; i < subs.size(); i++) {
            int j = i;
            TeiConfig.Sidebar.Subpanel sp = subs.get(i);
            this.buttons.add(Button.builder(TeiConfig.enumText(sp.type()), b -> TeiConfigScreen.this.pickEnum(sp.type(), filter, t -> {
                  List<TeiConfig.Sidebar.Subpanel> l = sb.subpanelList();
                  if (j < l.size()) {
                     l.set(j, new TeiConfig.Sidebar.Subpanel(t, l.get(j).rows()));
                  }

                  sb.setSubpanels(l);
               })).size(150, 20).build());
            this.edits.add(TeiConfigScreen.this.new IntEdit(40, () -> {
               List<TeiConfig.Sidebar.Subpanel> l = sb.subpanelList();
               return j < l.size() ? l.get(j).rows() : 1;
            }, v -> {
               List<TeiConfig.Sidebar.Subpanel> l = sb.subpanelList();
               if (j < l.size()) {
                  l.set(j, new TeiConfig.Sidebar.Subpanel(l.get(j).type(), Math.max(1, v)));
                  sb.setSubpanels(l);
               }
            }));
         }

         this.plus = Button.builder(Component.literal("+"), b -> TeiConfigScreen.this.pickEnum(TeiConfig.SidebarType.INDEX, filter, t -> {
               List<TeiConfig.Sidebar.Subpanel> l = sb.subpanelList();
               l.add(new TeiConfig.Sidebar.Subpanel(t, 1));
               sb.setSubpanels(l);
            })).size(20, 20).build();
      }

      @Override
      int controlWidth() {
         return 218;
      }

      @Override
      int height() {
         return this.buttons.isEmpty() ? 20 : this.buttons.size() * 24 - 4;
      }

      @Override
      void render(GuiGraphics g, int x, int y, int w, int mx, int my, float pt) {
         this.frame(g, x, y, w);
         int h = 0;

         for (int i = 0; i < this.buttons.size(); i++) {
            this.buttons.get(i).setPosition(this.right() - 174, y + h);
            this.buttons.get(i).render(g, mx, my, pt);
            this.edits.get(i).setPosition(this.right() - 218, y + h);
            this.edits.get(i).render(g, mx, my, pt);
            h += 24;
         }

         this.plus.setPosition(this.right() - 20, y);
         this.plus.render(g, mx, my, pt);
      }

      @Nullable
      @Override
      List<Component> tooltip(int mx, int my) {
         for (TeiConfigScreen.IntEdit e : this.edits) {
            if (e.contains((double)mx, (double)my)) {
               return List.of(Component.translatable("tei.config.sidebar.size.rows"));
            }
         }

         return super.tooltip(mx, my);
      }

      @Override
      boolean mouseClicked(double mx, double my, int b) {
         for (TeiConfigScreen.IntEdit e : this.edits) {
            if (e.mouseClicked(mx, my, b)) {
               return true;
            }
         }

         for (Button button : this.buttons) {
            if (button.mouseClicked(mx, my, b)) {
               return true;
            }
         }

         return this.plus.mouseClicked(mx, my, b);
      }

      @Override
      boolean keyPressed(int key, int scan, int mods) {
         for (TeiConfigScreen.IntEdit e : this.edits) {
            if (e.keyPressed(key, scan, mods)) {
               return true;
            }
         }

         return false;
      }

      @Override
      boolean charTyped(char c, int mods) {
         for (TeiConfigScreen.IntEdit e : this.edits) {
            if (e.charTyped(c, mods)) {
               return true;
            }
         }

         return false;
      }

      @Override
      void unfocus() {
         this.edits.forEach(TeiConfigScreen.IntEdit::unfocus);
      }
   }
}
