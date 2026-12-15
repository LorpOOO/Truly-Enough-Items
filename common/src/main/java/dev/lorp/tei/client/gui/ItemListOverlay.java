package dev.lorp.tei.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.Calculator;
import dev.lorp.tei.client.Cheats;
import dev.lorp.tei.client.Craftables;
import dev.lorp.tei.client.ExclusionAreas;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.HiddenStacks;
import dev.lorp.tei.client.History;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.PinnedRecipes;
import dev.lorp.tei.client.RecipeTooltip;
import dev.lorp.tei.client.TagTooltip;
import dev.lorp.tei.client.TeiBind;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiGroups;
import dev.lorp.tei.client.TeiKeys;
import dev.lorp.tei.client.DefaultRecipes;
import dev.lorp.tei.client.transfer.CraftBinds;
import dev.lorp.tei.core.SearchIndex;
import dev.lorp.tei.core.StackIdentity;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import dev.lorp.tei.client.effect.EffectIngredients;
import dev.lorp.tei.client.transfer.GhostDrop;
import dev.lorp.tei.client.transfer.SyntheticFavorites;
import dev.lorp.tei.compat.ldlib2.LdLib2Screens;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientServices;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.external.CatalogHandlers;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenCustomHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Predicate;
import java.util.function.Supplier;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

public final class ItemListOverlay {
   public static final ItemListOverlay INSTANCE = new ItemListOverlay();
   private static final int ENTRY = 18;
   private static final int SUBPANEL_SEPARATOR = 3;
   private static final ResourceLocation EFFECT_BG_LARGE = ResourceLocation.withDefaultNamespace("container/inventory/effect_background_large");
   private static final ResourceLocation EFFECT_BG_SMALL = ResourceLocation.withDefaultNamespace("container/inventory/effect_background_small");
   private static final byte NORMAL = 0;
   private static final byte HEAD = 1;
   private static final byte MEMBER = 2;
   private static final ItemListOverlay.Source EMPTY_SOURCE = new ItemListOverlay.Source() {
      @Override
      public int size() {
         return 0;
      }

      @Override
      public Favorites.Entry get(int i) {
         throw new IndexOutOfBoundsException();
      }
   };
   private final ItemListOverlay.Panel leftPanel = new ItemListOverlay.Panel(TeiConfig.SidebarSide.LEFT, TeiConfig.LEFT_SIDEBAR);
   private final ItemListOverlay.Panel rightPanel = new ItemListOverlay.Panel(TeiConfig.SidebarSide.RIGHT, TeiConfig.RIGHT_SIDEBAR);
   private final ItemListOverlay.Panel topPanel = new ItemListOverlay.Panel(TeiConfig.SidebarSide.TOP, TeiConfig.TOP_SIDEBAR);
   private final ItemListOverlay.Panel bottomPanel = new ItemListOverlay.Panel(TeiConfig.SidebarSide.BOTTOM, TeiConfig.BOTTOM_SIDEBAR);
   private final List<ItemListOverlay.Panel> panels = List.of(this.leftPanel, this.rightPanel, this.topPanel, this.bottomPanel);
   private boolean hidden;
   private String query = "";
   private Screen screen;
   private boolean active;
   @Nullable
   private EditBox search;
   private boolean highlight;
   private long lastSearchClick;
   private final List<String> searchHistory = new ArrayList<>();
   private int searchHistoryIndex;
   private int configX = 2;
   private int treeX = 24;
   private int treeY;
   private List<ExclusionAreas.Rect> exclusions = List.of();
   @Nullable
   private String calcResult;
   private boolean layoutDirty = true;
   private int layoutW;
   private int layoutH;
   @Nullable
   private List<ExclusionAreas.Rect> layoutExcl;
   private Object[] layoutConfig = new Object[0];
   private Object[] layoutConfigScratch = new Object[0];
   private RecipeIndex baseFor;
   private Object baseKey;
   private int[] base = new int[0];
   private int visibleHiddenVersion = -1;
   private int[] visible = new int[0];
   private int[] baseVisibleFor;
   private Object[] groupKey = new Object[0];
   private RecipeIndex groupsFor;
   private static final Set<Object> EXPANDED = new HashSet<>();
   /** Group id -> id of the container group it sits in (one level of nesting). */
   private final Map<Object, Object> parentOf = new HashMap<>();
   private int expandedVersion;
   private final Map<String, ItemListOverlay.IndexView> viewCache = new HashMap<>();
   private int searchedTipVersion = -1;
   private int[] viewCacheVisible;
   private int viewCacheExpanded = -1;
   private String searchedFor;
   private int[] searchMatches;
   private RecipeIndex searchedIndex;
   private boolean groupsCollapse = true;
   private int groupsVersion = -1;
   private final Map<Object, Component> groupNames = new HashMap<>();
   private final Map<Object, Predicate<ItemStack>> groupIcons = new HashMap<>();
   private String matcherFor;
   private Predicate<ItemStack> matcher = s -> true;
   @Nullable
   private RecipeIndex matcherIndex;
   private final Object2BooleanOpenCustomHashMap<ItemStack> highlightCache = new Object2BooleanOpenCustomHashMap(ItemStackLinkedSet.TYPE_AND_TAG);
   private final Map<TeiConfig.SidebarType, Object[]> filteredCache = new HashMap<>();
   private long frame;
   private boolean rendering;
   private ItemListOverlay.Source[] frameSources;
   private long[] frameSourcesAt;
   @Nullable
   private Favorites.Entry pressEntry;
   @Nullable
   private ItemListOverlay.Space pressSpace;
   private int pressIndex;
   private double pressX;
   private double pressY;
   private boolean dragging;
   private final List<ItemListOverlay.OpenRecipe> openRecipes = new ArrayList<>();
   @Nullable
   private ItemStack openHover;
   @Nullable
   private List<ItemListOverlay.FavoritePage> favPages;
   @Nullable
   private ItemListOverlay.Panel favPagesPanel;
   private long favPagesFrame = -1L;
   private final Map<TeiDisplay, List<RecipeScreen.ButtonType>> frameButtons = new IdentityHashMap<>();
   private long frameButtonsAt = -1L;
   private static final int PIN_BUTTONS_W = 15;
   @Nullable
   private DisplayRenderer.Hover openHoverInfo;
   @Nullable
   private List<Component> openButtonTip;
   @Nullable
   private ItemListOverlay.OpenRecipe openDrag;
   private double openDragX;
   private double openDragY;
   private final ItemBatch batch = new ItemBatch();
   private static final int OV_INDEX = 1;
   private static final int OV_EDIT = 2;
   private static final int OV_HEAD = 4;
   private static final int OV_RECIPE = 8;
   private static final int OV_HOVER = 16;
   private ItemStack[] ovStacks = new ItemStack[256];
   private int[] ovPos = new int[512];
   private int[] ovFlags = new int[256];
   private Favorites.Entry[] ovEntries = new Favorites.Entry[256];
   private int ovCount;
   private boolean noResults;
   @Nullable
   private MobEffectInstance topHoveredEffect;
   private double scrollAcc;
   /** Search completion popup (JEI's SearchCompletionOverlay): suggestions for the word at the cursor. */
   private List<SearchIndex.Completion> completions = List.of();
   private int completionSel;
   private int completionStart;
   private int completionEnd;
   @Nullable
   private String completionFor;
   @Nullable
   private String completionDismissed;
   private int[] completionBox;
   /** The "add time / weather / game mode" menu of the favorites header, or null when closed. */
   @Nullable
   private int[] specialMenu;
   @Nullable
   private ItemStack showCraftStack;
   @Nullable
   private TeiDisplay showCraftRecipe;
   @Nullable
   private RecipeIndex showCraftIndex;
   private long showCraftAt;
   private String pendingHistoryText = "";
   @Nullable
   private List<Entry<Class<?>, IGuiContainerHandler<?>>> jeiMatchFor;
   @Nullable
   private Class<?> jeiMatchClass;
   private List<IGuiContainerHandler<?>> jeiMatch = List.of();
   @Nullable
   private List<ItemStack> wrapCraftSrc;
   @Nullable
   private List<Favorites.Entry> wrapCraftOut;
   @Nullable
   private List<Favorites.Entry> wrapLookupOut;
   private int wrapLookupVer;
   @Nullable
   private List<Favorites.Entry> wrapCraftHistOut;
   private int wrapCraftHistVer;
   @Nullable
   private static List<Favorites.Entry> favItemsCache;
   private static int favItemsVersion;
   private static int favTreeVersion;

   private static ItemListOverlay.Source listSource(final List<Favorites.Entry> list) {
      return new ItemListOverlay.Source() {
         @Override
         public int size() {
            return list.size();
         }

         @Override
         public Favorites.Entry get(int i) {
            return list.get(i);
         }
      };
   }

   private ItemListOverlay() {
   }

   public static boolean supports(Screen screen) {
      return screen instanceof AbstractContainerScreen || screen instanceof RecipeScreen;
   }

   @Nullable
   private static ExclusionAreas.Rect baseBounds(Screen screen) {
      ExclusionAreas.Rect provided = ExclusionAreas.screenBounds(screen);
      if (provided != null) {
         return provided;
      } else {
         // Like EMI: a container screen's own leftPos/imageWidth come first (LDLib2 sets them to its UI size), with the
         // pieces sticking out reported as exclusion areas by the mod's EMI/JEI plugin. The LDLib2 layout walk is only
         // a fallback for UIs that claim the whole screen; preferring it put TEI's panels over machine UIs.
         ExclusionAreas.Rect ldlib = sensibleContainer(screen) ? null : LdLib2Screens.bounds(screen);
         if (ldlib != null) {
            return ldlib;
         } else if (screen instanceof AbstractContainerScreen<?> s) {
            int extra = 0;
            if (s instanceof RecipeUpdateListener rul) {
               try {
                  if (rul.getRecipeBookComponent().isVisible()) {
                     extra = 177;
                  }
               } catch (Throwable var7) {
               }
            }

            return new ExclusionAreas.Rect(s.leftPos - extra, s.topPos, s.imageWidth + extra, s.imageHeight);
         } else if (screen instanceof RecipeScreen s) {
            int bh = Math.min(TeiConfig.MAXIMUM_RECIPE_SCREEN_HEIGHT.get(), screen.height - 52 - TeiConfig.VERTICAL_MARGIN.get());
            int top = (screen.height - bh) / 2 + 1 - 26;
            return new ExclusionAreas.Rect(s.panelLeft(), top, s.panelRight() - s.panelLeft(), bh + 52);
         } else {
            return null;
         }
      }
   }

   /** A container screen whose declared box leaves room beside it (not a full-screen UI). */
   private static boolean sensibleContainer(Screen screen) {
      return screen instanceof AbstractContainerScreen<?> s
         && s.imageWidth > 0
         && s.imageHeight > 0
         && s.imageWidth < screen.width - 40
         && s.leftPos >= 0
         && s.leftPos + s.imageWidth <= screen.width;
   }

   /**
    * Drops everything that points into the world being left: the last screen (and through it the player, level and
    * registries) and every per-index cache. All of it is rebuilt by the next {@link #init(Screen)} / frame.
    */
   public void reset() {
      this.screen = null;
      this.active = false;
      this.search = null;
      this.layoutDirty = true;
      this.layoutExcl = null;
      this.exclusions = List.of();
      this.baseFor = null;
      this.baseKey = null;
      this.base = new int[0];
      this.visible = new int[0];
      this.visibleHiddenVersion = -1;
      this.baseVisibleFor = null;
      this.groupKey = new Object[0];
      this.groupsFor = null;
      this.groupsVersion = -1;
      this.groupNames.clear();
      this.groupIcons.clear();
      this.viewCache.clear();
      this.viewCacheVisible = null;
      this.searchedFor = null;
      this.searchMatches = null;
      this.searchedIndex = null;
      this.matcherFor = null;
      this.matcher = s -> true;
      this.matcherIndex = null;
      this.highlightCache.clear();
      this.filteredCache.clear();
      this.frameSources = null;
      this.frameSourcesAt = null;
      this.pressEntry = null;
      this.pressSpace = null;
      this.dragging = false;
      this.openRecipes.clear();
      this.openHover = null;
      this.openHoverInfo = null;
      this.openButtonTip = null;
      this.frameButtons.clear();
      this.frameButtonsAt = -1L;
      this.wrapCraftSrc = null;
      this.jeiMatchFor = null;
      this.jeiMatchClass = null;
      this.jeiMatch = List.of();
      this.wrapCraftOut = null;
      this.wrapLookupOut = null;
      this.wrapCraftHistOut = null;
      favItemsCache = null;
      this.completions = List.of();
      this.completionFor = null;
      this.completionBox = null;
      this.specialMenu = null;
      this.showCraftStack = null;
      this.showCraftRecipe = null;
      this.showCraftIndex = null;

      for (ItemListOverlay.Panel p : this.panels) {
         p.space = null;
         p.spaces = List.of();
      }
   }

   public void init(Screen screen) {
      this.screen = screen;
      this.active = false;
      this.search = null;
      this.layoutDirty = true;

      for (ItemListOverlay.Panel p : this.panels) {
         p.space = null;
         p.spaces = List.of();
      }

      if (baseBounds(screen) != null && TeiConfig.SHOW_ITEM_LIST.get()) {
         this.active = true;
         Font font = Minecraft.getInstance().font;
         this.search = new EditBox(font, (screen.width - 160) / 2, screen.height - 21, 160, 18, Component.translatable("tei.search"));
         this.search.setMaxLength(256);
         this.search.setValue(this.query);
         this.search.setHint(Component.translatable("tei.search.placeholder").withStyle(ChatFormatting.DARK_GRAY));
         this.search.setFormatter(ItemListOverlay::colorQuery);
         this.search.setResponder(this::setQuery);
         this.search.setVisible(TeiConfig.SEARCH_SIDEBAR.get() != TeiConfig.SidebarSide.NONE);
         this.treeY = screen.height - 22;
         this.relayout();
         this.updateSearchSidebar();
      }
   }

   private void setQuery(String q) {
      if (!q.equals(this.query)) {
         this.query = q;
         this.calcResult = Calculator.evaluate(q);
         ItemListOverlay.Panel sp = this.searchPanel();
         if (sp != null) {
            sp.page = 0;
            sp.scroll = sp.scrollTarget = 0.0;
         }

         this.updateSearchSidebar();
      }
   }

   private String effectiveQuery() {
      return this.calcResult != null ? "" : this.query;
   }

   @Nullable
   private ItemListOverlay.Panel searchPanel() {
      for (ItemListOverlay.Panel p : this.panels) {
         if (p.isSearch()) {
            return p;
         }
      }

      return null;
   }

   private void updateSearchSidebar() {
      ItemListOverlay.Panel sp = this.searchPanel();
      if (sp != null) {
         boolean searching = this.search != null && this.search.isFocused() || !this.query.isEmpty();
         TeiConfig.SidebarType t = searching ? TeiConfig.SEARCH_SIDEBAR_FOCUS.get() : TeiConfig.EMPTY_SEARCH_SIDEBAR_FOCUS.get();
         if (t != TeiConfig.SidebarType.NONE && sp.supports(t)) {
            sp.setType(t);
         }
      }
   }

   private List<ExclusionAreas.Rect> computeExclusions(ExclusionAreas.Rect base) {
      List<ExclusionAreas.Rect> list = new ArrayList<>();
      list.add(base);
      list.add(new ExclusionAreas.Rect(0, this.screen.height - 22, base.x(), 22));
      if (this.search != null && this.search.isVisible()) {
         list.add(new ExclusionAreas.Rect(this.search.getX() - 1, this.search.getY() - 1, this.search.getWidth() + 2, this.search.getHeight() + 2));
      }

      list.addAll(ExclusionAreas.of(this.screen));
      this.builtinExclusions(list);
      return list;
   }

   private void jeiExclusions(List<ExclusionAreas.Rect> list) {
      try {
         if (this.screen instanceof AbstractContainerScreen<?> acs) {
            List<Entry<Class<?>, IGuiContainerHandler<?>>> all = CatalogHandlers.containers;
            if (all != this.jeiMatchFor || acs.getClass() != this.jeiMatchClass) {
               // The handler list is swapped as a whole, so (list, screen class) fully decides which handlers apply.
               List<IGuiContainerHandler<?>> match = new ArrayList<>();

               for (Entry<Class<?>, IGuiContainerHandler<?>> e : all) {
                  if (e.getKey().isInstance(acs)) {
                     match.add(e.getValue());
                  }
               }

               this.jeiMatch = match;
               this.jeiMatchFor = all;
               this.jeiMatchClass = acs.getClass();
            }

            for (IGuiContainerHandler<?> handler : this.jeiMatch) {
               try {
                  for (Object r : ((IGuiContainerHandler<AbstractContainerScreen<?>>)handler).getGuiExtraAreas(acs)) {
                     if (r instanceof Rect2i rect) {
                        addValid(list, ExclusionAreas.of(rect));
                     }
                  }
               } catch (Throwable var9) {
               }
            }
         }

         for (IGlobalGuiHandler g : CatalogHandlers.global) {
            try {
               for (Rect2i rx : g.getGuiExtraAreas()) {
                  addValid(list, ExclusionAreas.of(rx));
               }
            } catch (Throwable var8) {
            }
         }
      } catch (Throwable var10) {
      }
   }

   private static void addValid(List<ExclusionAreas.Rect> list, ExclusionAreas.Rect r) {
      if (!r.empty() && r.right() > r.x() && r.bottom() > r.y()) {
         list.add(r);
      }
   }

   private void builtinExclusions(List<ExclusionAreas.Rect> list) {
      this.jeiExclusions(list);
      if (!sensibleContainer(this.screen)) {
         // With a sane container box the LDLib2 EMI plugin already reports the parts outside it.
         list.addAll(LdLib2Screens.extraAreas(this.screen));
      }
      if (this.screen instanceof CreativeModeInventoryScreen cs) {
         list.add(new ExclusionAreas.Rect(cs.leftPos, cs.topPos - 28, cs.imageWidth, 28));
         list.add(new ExclusionAreas.Rect(cs.leftPos, cs.topPos + cs.imageHeight, cs.imageWidth, 28));
      }

      TeiConfig.EffectLocation loc = TeiConfig.EFFECT_LOCATION.get();
      Minecraft mc = Minecraft.getInstance();
      if (loc != TeiConfig.EffectLocation.HIDDEN && this.screen instanceof EffectRenderingInventoryScreen<?> inv && mc.player != null) {
         Collection<MobEffectInstance> effects = mc.player.getActiveEffects();
         if (effects.isEmpty()) {
            return;
         }

         int k = effects.size() > 5 ? 132 / (effects.size() - 1) : 33;
         int right = inv.leftPos + inv.imageWidth + 2;
         if (inv.width - right < 32) {
            return;
         }

         int top = inv.topPos;
         int height = (effects.size() - 1) * k + 32;
         int left;
         int width;
         if (loc == TeiConfig.EffectLocation.TOP) {
            int size = effects.size();
            top = inv.topPos - 34;
            if (inv instanceof CreativeModeInventoryScreen) {
               top -= 50;
            }

            int xOff = size == 1 ? 122 : (size > 5 ? (inv.imageWidth - 32) / (size - 1) : 34);
            width = Math.max(122, (size - 1) * xOff + 32);
            left = inv.leftPos + (inv.imageWidth - width) / 2;
            height = 32;
         } else {
            left = switch (loc) {
               case LEFT_COMPRESSED -> inv.leftPos - 2 - 32;
               case LEFT -> inv.leftPos - 2 - 120;
               default -> right;
            };
            width = loc != TeiConfig.EffectLocation.LEFT && loc != TeiConfig.EffectLocation.RIGHT ? 32 : 120;
         }

         list.add(new ExclusionAreas.Rect(left, top, width, height));
      }
   }

   private boolean layoutConfigChanged() {
      List<TeiConfig.Sidebar> sidebars = TeiConfig.sidebars();
      int n = 4 + sidebars.size() * 7;
      if (this.layoutConfigScratch.length != n) {
         this.layoutConfigScratch = new Object[n];
      }

      Object[] c = this.layoutConfigScratch;
      int k = 0;
      c[k++] = TeiConfig.SEARCH_SIDEBAR.get();
      c[k++] = TeiConfig.CENTER_SEARCH_BAR.get();
      c[k++] = TeiConfig.SHOW_FAVORITES.get();
      c[k++] = TeiConfig.MAX_COLUMNS.get();

      for (TeiConfig.Sidebar s : sidebars) {
         c[k++] = s.pages.get();
         c[k++] = s.subpanels.get();
         c[k++] = s.size.get();
         c[k++] = s.margins.get();
         c[k++] = s.align.get();
         c[k++] = s.header.get();
         c[k++] = s.theme.get();
      }

      return !Arrays.equals(c, this.layoutConfig);
   }

   private void relayout() {
      if (this.active && this.screen != null) {
         ExclusionAreas.Rect base = baseBounds(this.screen);
         if (base != null) {
            List<ExclusionAreas.Rect> excl = this.computeExclusions(base);
            boolean configChanged = this.layoutConfigChanged();
            if (this.layoutDirty || configChanged || this.screen.width != this.layoutW || this.screen.height != this.layoutH || !excl.equals(this.layoutExcl)) {
               this.layoutDirty = false;
               this.layoutW = this.screen.width;
               this.layoutH = this.screen.height;
               this.layoutExcl = excl;
               this.layoutConfig = (Object[])this.layoutConfigScratch.clone();
               this.exclusions = excl;
               int w = this.screen.width;
               int h = this.screen.height;
               int left = Math.max(36, base.x());
               int right = Math.min(w - 36, base.right());
               int top = base.y();
               int bottom = base.bottom();
               this.createSpace(this.leftPanel, excl, false, new ExclusionAreas.Rect(0, 0, left, h));
               this.createSpace(this.rightPanel, excl, true, new ExclusionAreas.Rect(right, 0, w - right, h));
               List<ExclusionAreas.Rect> spaceExclusion = new ArrayList<>();
               if (this.leftPanel.visible()) {
                  spaceExclusion.add(this.leftPanel.bounds());
               }

               if (this.rightPanel.visible()) {
                  spaceExclusion.add(this.rightPanel.bounds());
               }

               spaceExclusion.addAll(excl);
               TeiConfig.Sidebar ts = TeiConfig.TOP_SIDEBAR;
               int topCenter = ts.columns() * 18 / 2 + padding(ts.theme.get());

               int topSpaceBottom = switch (ts.horizontal()) {
                  case LEFT -> verticalConstraint(this.leftPanel, ts.marginValues()[3] + topCenter, top, h, true);
                  case CENTER -> top;
                  case RIGHT -> verticalConstraint(this.rightPanel, right - ts.marginValues()[1] + topCenter, top, h, true);
               };
               this.createSpace(this.topPanel, spaceExclusion, ts.horizontal() == TeiConfig.Horizontal.RIGHT, new ExclusionAreas.Rect(0, 0, w, topSpaceBottom));
               TeiConfig.Sidebar bs = TeiConfig.BOTTOM_SIDEBAR;
               int bottomCenter = bs.columns() * 18 / 2 + padding(bs.theme.get());

               int bottomSpaceTop = switch (bs.horizontal()) {
                  case LEFT -> verticalConstraint(this.leftPanel, bs.marginValues()[3] + bottomCenter, bottom, 0, false);
                  case CENTER -> bottom;
                  case RIGHT -> verticalConstraint(this.rightPanel, bs.marginValues()[1] + bottomCenter, bottom, 0, false);
               };
               this.createSpace(
                  this.bottomPanel,
                  spaceExclusion,
                  bs.horizontal() == TeiConfig.Horizontal.RIGHT,
                  new ExclusionAreas.Rect(0, bottomSpaceTop, w, h - bottomSpaceTop)
               );
               if (this.search != null) {
                  int sx = (w - 160) / 2;
                  int sy = h - 21;
                  int sw = 160;
                  if (!TeiConfig.CENTER_SEARCH_BAR.get() && this.leftPanel.space != null && this.rightPanel.space != null) {
                     if (TeiConfig.SEARCH_SIDEBAR.get() == TeiConfig.SidebarSide.RIGHT) {
                        sx = this.rightPanel.space.tx;
                        sw = Math.max(36, this.rightPanel.space.tw * 18);
                     } else {
                        sx = this.leftPanel.space.tx;
                        sy = h - 42;
                        sw = Math.max(36, this.leftPanel.space.tw * 18);
                     }
                  }

                  if (this.search.getX() != sx || this.search.getY() != sy || this.search.getWidth() != sw) {
                     this.search.setX(sx);
                     this.search.setY(sy);
                     this.search.setWidth(sw);
                     this.layoutDirty = true;
                  }

                  this.search.setVisible(TeiConfig.SEARCH_SIDEBAR.get() != TeiConfig.SidebarSide.NONE);
               }

               this.treeY = h - 22;
            }
         }
      }
   }

   private static int padding(TeiConfig.SidebarTheme theme) {
      return theme == TeiConfig.SidebarTheme.VANILLA ? 9 : 0;
   }

   private static int verticalConstraint(ItemListOverlay.Panel panel, int cx, int def, int max, boolean top) {
      if (panel.visible()) {
         ExclusionAreas.Rect b = panel.bounds();
         if (b.x() <= cx && b.right() >= cx) {
            return top ? Math.max(def, b.y()) : Math.min(def, b.bottom());
         }
      }

      return max;
   }

   private void createSpace(ItemListOverlay.Panel panel, List<ExclusionAreas.Rect> exclusion, boolean rtl, ExclusionAreas.Rect bounds) {
      TeiConfig.Sidebar cfg = panel.cfg;
      int[] m = cfg.marginValues();
      TeiConfig.SidebarTheme theme = cfg.theme.get();
      boolean header = cfg.header.get() == TeiConfig.HeaderType.VISIBLE;
      int pad = padding(theme);
      int maxWidth = cfg.columns();
      int maxHeight = cfg.rows();
      List<TeiConfig.Sidebar.Subpanel> subs = new ArrayList<>();

      for (TeiConfig.Sidebar.Subpanel s : cfg.subpanelList()) {
         if (s.type() != TeiConfig.SidebarType.CHESS && s.type() != TeiConfig.SidebarType.NONE) {
            subs.add(s);
         }
      }

      int subpanelHeight = 0;

      for (TeiConfig.Sidebar.Subpanel sx : subs) {
         subpanelHeight += sx.rows() * 18 + 3;
         maxHeight -= sx.rows();
      }

      int cx = bounds.x() + bounds.w() / 2;
      int cy = bounds.y() + bounds.h() / 2;
      int headerOffset = header ? 18 : 0;
      int idealWidth = Math.min(maxWidth * 18 + m[3] + m[1] + pad * 2, bounds.w());
      int idealHeight = Math.min(Math.max(0, maxHeight) * 18 + m[0] + m[2] + pad * 2 + headerOffset + subpanelHeight, bounds.h());

      int idealX = switch (cfg.horizontal()) {
         case LEFT -> bounds.x();
         case CENTER -> bounds.x() + bounds.w() / 2 - idealWidth / 2;
         case RIGHT -> bounds.right() - idealWidth;
      };

      int idealY = switch (cfg.vertical()) {
         case TOP -> bounds.y();
         case CENTER -> bounds.y() + bounds.h() / 2 - idealHeight / 2;
         case BOTTOM -> bounds.bottom() - idealHeight;
      };
      ExclusionAreas.Rect ideal = constrain(exclusion, new ExclusionAreas.Rect(idealX, idealY, idealWidth, idealHeight), cfg, headerOffset);
      ExclusionAreas.Rect b = constrain(exclusion, bounds, cfg, headerOffset);
      if (Math.min(idealWidth, ideal.w()) * Math.min(idealHeight, ideal.h()) > Math.min(idealWidth, b.w()) * Math.min(idealHeight, b.h())) {
         b = ideal;
      }

      int xMin = b.x() + m[3] + pad;
      int xMax = b.right() - m[1] - pad;
      int yMin = b.y() + m[0] + pad;
      int yMax = b.bottom() - m[2] - pad;
      int tw = Math.max(0, Math.min((xMax - xMin) / 18, maxWidth));
      int th = Math.max(0, Math.min((yMax - yMin - headerOffset - subpanelHeight) / 18, Math.max(0, maxHeight)));
      int hr = xMax - tw * 18;

      int tx = switch (cfg.horizontal()) {
         case LEFT -> xMin;
         case CENTER -> clamp(cx - tw * 18 / 2, xMin, hr);
         case RIGHT -> hr;
      };
      int vt = yMin + headerOffset;
      int vb = yMax - th * 18 - subpanelHeight;

      int ty = switch (cfg.vertical()) {
         case TOP -> vt;
         case CENTER -> clamp(cy - (th * 18 - headerOffset + subpanelHeight + pad / 2) / 2, vt, vb);
         case BOTTOM -> vb;
      };
      panel.header = header;
      panel.theme = theme;
      ItemListOverlay.Space main = new ItemListOverlay.Space(panel, tx, ty, tw, th, rtl, exclusion, true, TeiConfig.SidebarType.NONE);
      List<ItemListOverlay.Space> all = new ArrayList<>();
      all.add(main);

      for (TeiConfig.Sidebar.Subpanel sx : subs) {
         ty += th * 18 + 3;
         th = sx.rows();
         all.add(new ItemListOverlay.Space(panel, tx, ty, tw, th, rtl, exclusion, false, sx.type()));
      }

      panel.space = main;
      panel.spaces = List.copyOf(all);
   }

   private static int clamp(int v, int lo, int hi) {
      return hi < lo ? lo : Math.max(lo, Math.min(hi, v));
   }

   private static ExclusionAreas.Rect constrain(List<ExclusionAreas.Rect> exclusion, ExclusionAreas.Rect bounds, TeiConfig.Sidebar cfg, int headerOffset) {
      for (int i = 0; i < exclusion.size(); i++) {
         ExclusionAreas.Rect overlap = exclusion.get(i).overlap(bounds);
         if (!overlap.empty()
            && !bounds.empty()
            && (overlap.y() < bounds.y() + 18 + headerOffset || overlap.w() >= bounds.w() * 2 / 3 || overlap.h() >= bounds.h() / 3)) {
            int widthFactor = overlap.w() * 10 / bounds.w();
            int heightFactor = overlap.h() * 10 / bounds.h();
            if (heightFactor < widthFactor) {
               int cy = bounds.y() + bounds.h() / 2;
               int ocy = overlap.y() + overlap.h() / 2;

               cy += switch (cfg.vertical()) {
                  case TOP -> -bounds.h() / 4;
                  case CENTER -> 0;
                  case BOTTOM -> bounds.h() / 4;
               };
               bounds = cy < ocy
                  ? new ExclusionAreas.Rect(bounds.x(), bounds.y(), bounds.w(), overlap.y() - bounds.y())
                  : new ExclusionAreas.Rect(bounds.x(), overlap.bottom(), bounds.w(), bounds.bottom() - overlap.bottom());
            } else {
               int cx = bounds.x() + bounds.w() / 2;
               int ocx = overlap.x() + overlap.w() / 2;

               cx += switch (cfg.horizontal()) {
                  case LEFT -> -bounds.w() / 4;
                  case CENTER -> 0;
                  case RIGHT -> bounds.w() / 4;
               };
               bounds = cx < ocx
                  ? new ExclusionAreas.Rect(bounds.x(), bounds.y(), overlap.x() - bounds.x(), bounds.h())
                  : new ExclusionAreas.Rect(overlap.right(), bounds.y(), bounds.right() - overlap.right(), bounds.h());
            }

            i = -1;
         }
      }

      return bounds.empty() ? new ExclusionAreas.Rect(0, 0, 0, 0) : bounds;
   }

   private int[] base() {
      RecipeIndex index = IndexManager.get();
      Object key = List.of(TeiConfig.INDEX_SOURCE.get(), TeiConfig.ITEM_LIST_SORT.get(), TeiConfig.ITEM_LIST_SORT_DESCENDING.get());
      if (index == this.baseFor && key.equals(this.baseKey)) {
         return this.base;
      } else {
         this.baseFor = index;
         this.baseKey = key;
         List<ItemStack> items = index.itemList();
         List<Integer> order = new ArrayList<>();
         switch ((TeiConfig.IndexSource)TeiConfig.INDEX_SOURCE.get()) {
            case CREATIVE:
               Set<ItemListOverlay.StackKey> creative = new HashSet<>();

               try {
                  for (ItemStack s : CreativeModeTabs.searchTab().getDisplayItems()) {
                     creative.add(new ItemListOverlay.StackKey(s));
                  }
               } catch (Throwable var11) {
               }

               for (int ixx = 0; ixx < items.size(); ixx++) {
                  if (creative.isEmpty() || creative.contains(new ItemListOverlay.StackKey(items.get(ixx))) || ModIngredientStacks.isCarrier(items.get(ixx))) {
                     order.add(ixx);
                  }
               }
               break;
            case REGISTERED:
               Map<Item, Integer> first = new HashMap<>();

               for (int i = 0; i < items.size(); i++) {
                  ItemStack s = items.get(i);
                  Integer cur = first.get(s.getItem());
                  if (cur == null || !items.get(cur).getComponentsPatch().isEmpty() && s.getComponentsPatch().isEmpty()) {
                     first.put(s.getItem(), i);
                  }
               }

               for (Item item : BuiltInRegistries.ITEM) {
                  if (item != ModIngredientStacks.CARRIER) {
                     Integer ix = first.get(item);
                     if (ix != null) {
                        order.add(ix);
                     }
                  }
               }

               for (int ix = 0; ix < items.size(); ix++) {
                  if (ModIngredientStacks.isCarrier(items.get(ix))) {
                     order.add(ix);
                  }
               }
               break;
            default:
               for (int i = 0; i < items.size(); i++) {
                  order.add(i);
               }
         }

         placeModIngredients(order, items);
         switch ((TeiConfig.ItemListSort)TeiConfig.ITEM_LIST_SORT.get()) {
            case NAME:
               // Sort keys are computed once per stack (indexed by item position) instead of inside the comparator; List.sort stays stable.
               String[] names = new String[items.size()];

               for (int ixxx : order) {
                  String n;
                  try {
                     n = ModIngredientStacks.hoverName(items.get(ixxx)).getString();
                  } catch (Throwable var10) {
                     n = "";
                  }

                  names[ixxx] = n;
               }

               order.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(names[a], names[b]));
               break;
            case MOD:
               Map<String, String> mods = new HashMap<>();
               String[] modKeys = new String[items.size()];

               for (int ixxx : order) {
                  if (modKeys[ixxx] == null) {
                     modKeys[ixxx] = mods.computeIfAbsent(ModIngredientStacks.namespace(items.get(ixxx)), ItemListOverlay::modSortKey);
                  }
               }

               order.sort((a, b) -> modKeys[a].compareTo(modKeys[b]));
               break;
            case ID:
               String[] idKeys = new String[items.size()];

               for (int ixxx : order) {
                  if (idKeys[ixxx] == null) {
                     idKeys[ixxx] = BuiltInRegistries.ITEM.getKey(items.get(ixxx).getItem()).toString();
                  }
               }

               order.sort((a, b) -> idKeys[a].compareTo(idKeys[b]));
         }

         if (TeiConfig.ITEM_LIST_SORT_DESCENDING.get()) {
            java.util.Collections.reverse(order);
         }

         this.base = order.stream().mapToInt(Integer::intValue).toArray();
         this.baseVisibleFor = null;
         return this.base;
      }
   }

   private static void placeModIngredients(List<Integer> order, List<ItemStack> items) {
      Map<String, List<Integer>> fluids = new LinkedHashMap<>();
      Map<String, List<Integer>> others = new LinkedHashMap<>();
      List<Integer> rest = new ArrayList<>(order.size());

      for (int i : order) {
         ItemStack s = items.get(i);
         if (FluidIngredients.fluidOf(s) != null) {
            fluids.computeIfAbsent(ModIngredientStacks.namespace(s), k -> new ArrayList<>()).add(i);
         } else if (ModIngredientStacks.isCarrier(s)) {
            others.computeIfAbsent(ModIngredientStacks.namespace(s), k -> new ArrayList<>()).add(i);
         } else {
            Item tail = s.getItem();
            if (tail instanceof BucketItem) {
               BucketItem bucket = (BucketItem)tail;
               if (bucket.content != Fluids.EMPTY) {
                  fluids.computeIfAbsent(BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace(), k -> new ArrayList<>()).add(i);
                  continue;
               }
            }

            rest.add(i);
         }
      }

      if (!fluids.isEmpty() || !others.isEmpty()) {
         Map<String, List<Integer>> byMod = new LinkedHashMap<>();

         for (Entry<String, List<Integer>> e : fluids.entrySet()) {
            byMod.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).addAll(e.getValue());
         }

         for (Entry<String, List<Integer>> e : others.entrySet()) {
            byMod.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).addAll(e.getValue());
         }

         Map<String, Integer> last = new HashMap<>();
         Map<String, Integer> bestLen = new HashMap<>();
         int p = 0;

         while (p < rest.size()) {
            String ns = BuiltInRegistries.ITEM.getKey(items.get(rest.get(p)).getItem()).getNamespace();
            int q = p;

            while (q + 1 < rest.size() && BuiltInRegistries.ITEM.getKey(items.get(rest.get(q + 1)).getItem()).getNamespace().equals(ns)) {
               q++;
            }

            int len = q - p + 1;
            if (len > bestLen.getOrDefault(ns, 0)) {
               bestLen.put(ns, len);
               last.put(ns, q);
            }

            p = q + 1;
         }

         Map<Integer, List<Integer>> after = new HashMap<>();
         List<Integer> tail = new ArrayList<>();

         for (Entry<String, List<Integer>> e : byMod.entrySet()) {
            Integer px = last.get(e.getKey());
            if (px == null) {
               tail.addAll(e.getValue());
            } else {
               after.computeIfAbsent(px, k -> new ArrayList<>()).addAll(e.getValue());
            }
         }

         order.clear();

         for (int px = 0; px < rest.size(); px++) {
            order.add(rest.get(px));
            List<Integer> extra = after.get(px);
            if (extra != null) {
               order.addAll(extra);
            }
         }

         order.addAll(tail);
      }
   }

   private static String modSortKey(String ns) {
      return ns.equals("minecraft") ? "" : Services.PLATFORM.modName(ns).orElse(ns).toLowerCase(Locale.ROOT);
   }

   private int[] visibleBase() {
      int[] b = this.base();
      int hv = HiddenStacks.version();
      if (b == this.baseVisibleFor && hv == this.visibleHiddenVersion) {
         return this.visible;
      } else {
         List<ItemStack> items = IndexManager.get().itemList();
         IntArrayList out = new IntArrayList(b.length);

         for (int i : b) {
            ItemStack s = items.get(i);
            if (!HiddenStacks.isDisabled(s)
               && (!s.is(ModIngredientStacks.CARRIER) || !ModIngredientStacks.isCarrier(s) || ModIngredientStacks.entry(s) != null)
               ) {
               out.add(i);
            }
         }

         this.visible = out.toIntArray();
         this.baseVisibleFor = b;
         this.visibleHiddenVersion = hv;
         return this.visible;
      }
   }

   private void ensureGroups() {
      RecipeIndex index = IndexManager.get();
      if (index != this.groupsFor && !index.itemList().isEmpty()) {
         TeiGroups.ensureDefaultFile(index.itemList());
      }

      boolean collapse = TeiConfig.COLLAPSE_STACKS.get();
      int gv = TeiGroups.version();
      if (index != this.groupsFor || collapse != this.groupsCollapse || gv != this.groupsVersion) {
         this.groupsFor = index;
         this.groupsCollapse = collapse;
         this.groupsVersion = gv;
         List<ItemStack> items = index.itemList();
         Map<Item, Integer> counts = new HashMap<>();

         for (ItemStack st : items) {
            counts.merge(st.getItem(), 1, Integer::sum);
         }

         this.groupKey = new Object[items.size()];
         this.groupNames.clear();
         this.groupIcons.clear();
         List<TeiGroups.Group> custom = collapse ? TeiGroups.resolve() : List.of();

         this.parentOf.clear();

         for (TeiGroups.Group g : custom) {
            this.groupNames.put(g.id(), g.name());
            if (g.icon() != null) {
               this.groupIcons.put(g.id(), g.icon());
            }

            for (net.minecraft.resources.ResourceLocation sub : g.subgroups()) {
               if (!sub.equals(g.id())) {
                  this.parentOf.putIfAbsent(sub, g.id());
               }
            }
         }


         label73:
         for (int i = 0; i < items.size(); i++) {
            if (collapse) {
               ItemStack st = items.get(i);
               Item item = st.getItem();
               Iterator var10 = custom.iterator();

               while (true) {
                  TeiGroups.Group gx;
                  while (true) {
                     if (!var10.hasNext()) {
                        continue label73;
                     }

                     gx = (TeiGroups.Group)var10.next();

                     try {
                        if (!gx.matcher().test(st)) {
                           continue;
                        }
                        break;
                     } catch (Throwable var13) {
                     }
                  }

                  if (!gx.perItem()) {
                     this.groupKey[i] = gx.id();
                     break;
                  }

                  if (counts.get(item) > 1 && !TeiGroups.defaultRemoved(BuiltInRegistries.ITEM.getKey(item))) {
                     this.groupKey[i] = item;
                     break;
                  }
               }
            }
         }

         this.viewCache.clear();
      }
   }

   private ItemListOverlay.IndexView indexView(String q) {
      this.ensureGroups();
      int[] vis = this.visibleBase();
      if (vis != this.viewCacheVisible || this.viewCacheExpanded != this.expandedVersion) {
         this.viewCache.clear();
         this.viewCacheVisible = vis;
         this.viewCacheExpanded = this.expandedVersion;
      }

      RecipeIndex index = IndexManager.get();
      ItemListOverlay.IndexView cached = this.viewCache.get(q);
      int tipVersion = index.search().tooltipVersion();
      boolean fresh = index == this.searchedIndex && q.equals(this.searchedFor) && tipVersion == this.searchedTipVersion;
      if (cached == null || !q.isEmpty() && !fresh) {
         int[] f = vis;
         if (!q.isBlank()) {
            if (!fresh) {
               this.searchMatches = index.search().query(q);
               this.searchedFor = q;
               this.searchedIndex = index;
               this.searchedTipVersion = tipVersion;
               this.viewCache.keySet().removeIf(k -> !k.isEmpty());
            }

            boolean[] mask = new boolean[index.itemList().size()];

            for (int i : this.searchMatches) {
               mask[i] = true;
            }

            IntArrayList out = new IntArrayList();

            for (int i : vis) {
               if (mask[i]) {
                  out.add(i);
               }
            }

            f = out.toIntArray();
         }

         // Only looked up by key (never iterated), and kept as primitive lists.
         Map<Object, IntArrayList> members = new HashMap<>();
         Map<Object, IntArrayList> parentMembers = new HashMap<>();

         for (int idx : f) {
            Object leaf = this.groupKey[idx];
            if (leaf != null) {
               members.computeIfAbsent(leaf, k -> new IntArrayList()).add(idx);
               Object parent = this.parentOf.get(leaf);
               if (parent != null) {
                  parentMembers.computeIfAbsent(parent, k -> new IntArrayList()).add(idx);
               }
            }
         }

         IntArrayList items = new IntArrayList();
         ByteArrayList kinds = new ByteArrayList();
         IntArrayList sizes = new IntArrayList();
         List<Object> groups = new ArrayList<>();
         Set<Object> done = new HashSet<>();

         for (int idxx : f) {
            Object key = this.groupKey[idxx];
            Object parent = key == null ? null : this.parentOf.get(key);
            IntArrayList pm = parent == null ? null : parentMembers.get(parent);
            if (pm != null && pm.size() >= 2 && !EXPANDED.contains(parent)) {
               // Collapsed container: one stack for every subgroup inside it.
               if (done.add(parent)) {
                  int head = idxx;
                  Predicate<ItemStack> icon = this.groupIcons.get(parent);
                  if (icon != null) {
                     List<ItemStack> all = index.itemList();

                     for (int mk = 0; mk < pm.size(); mk++) {
                        if (icon.test(all.get(pm.getInt(mk)))) {
                           head = pm.getInt(mk);
                           break;
                        }
                     }
                  }

                  items.add(head);
                  kinds.add((byte)1);
                  sizes.add(pm.size());
                  groups.add(parent);
               }

               continue;
            }

            IntArrayList m = key == null ? null : members.get(key);
            if (m != null && m.size() < 2 && pm != null) {
               // A lone item of a subgroup inside an expanded container: shown as a member of the container.
               items.add(idxx);
               kinds.add((byte)2);
               sizes.add(pm.size());
               groups.add(parent);
            } else if (m != null && m.size() >= 2) {
               if (done.add(key)) {
                  if (EXPANDED.contains(key)) {
                     for (int mk = 0; mk < m.size(); mk++) {
                        int mi = m.getInt(mk);
                        items.add(mi);
                        kinds.add((byte)2);
                        sizes.add(m.size());
                        groups.add(key);
                     }
                  } else {
                     Predicate<ItemStack> icon = this.groupIcons.get(key);
                     if (icon != null) {
                        List<ItemStack> all = index.itemList();

                        for (int mk = 0; mk < m.size(); mk++) {
                           int mi = m.getInt(mk);
                           if (icon.test(all.get(mi))) {
                              idxx = mi;
                              break;
                           }
                        }
                     }

                     items.add(idxx);
                     kinds.add((byte)1);
                     sizes.add(m.size());
                     groups.add(key);
                  }
               }
            } else {
               items.add(idxx);
               kinds.add((byte)0);
               sizes.add(1);
               groups.add(null);
            }
         }

         ItemListOverlay.IndexView v = new ItemListOverlay.IndexView(items.toIntArray(), kinds.toByteArray(), sizes.toIntArray(), groups.toArray());
         this.viewCache.put(q, v);
         return v;
      } else {
         return cached;
      }
   }

   private void toggleGroup(Object key) {
      if (!EXPANDED.remove(key)) {
         EXPANDED.add(key);
      }

      this.expandedVersion++;
      this.click();
   }

   private Predicate<ItemStack> matcher() {
      String q = this.effectiveQuery();
      RecipeIndex index = IndexManager.get();
      if (!q.equals(this.matcherFor) || index != this.matcherIndex) {
         this.matcherFor = q;
         this.matcherIndex = index;
         this.matcher = q.isBlank() ? s -> true : index.search().matcher(q);
         this.highlightCache.clear();
      }

      return this.matcher;
   }

   private boolean highlightMatches(Predicate<ItemStack> m, ItemStack stack) {
      if (stack.isEmpty()) {
         return m.test(stack);
      } else if (this.highlightCache.containsKey(stack)) {
         return this.highlightCache.getBoolean(stack);
      } else {
         boolean r = m.test(stack);
         if (this.highlightCache.size() > 4096) {
            this.highlightCache.clear();
         }

         this.highlightCache.put(stack.copyWithCount(1), r);
         return r;
      }
   }

   private ItemListOverlay.Source sourceFor(TeiConfig.SidebarType type, boolean searched) {
      if (!this.rendering) {
         return this.buildSource(type, searched);
      } else {
         int k = type.ordinal() * 2 + (searched ? 1 : 0);
         if (this.frameSources == null || this.frameSources.length <= k) {
            this.frameSources = new ItemListOverlay.Source[TeiConfig.SidebarType.values().length * 2];
            this.frameSourcesAt = new long[this.frameSources.length];
            Arrays.fill(this.frameSourcesAt, -1L);
         }

         if (this.frameSourcesAt[k] == this.frame && this.frameSources[k] != null) {
            return this.frameSources[k];
         } else {
            ItemListOverlay.Source s = this.buildSource(type, searched);
            this.frameSources[k] = s;
            this.frameSourcesAt[k] = this.frame;
            return s;
         }
      }
   }

   private ItemListOverlay.Source buildSource(TeiConfig.SidebarType type, boolean searched) {
      String q = searched ? this.effectiveQuery() : "";

      return (ItemListOverlay.Source)(switch (type) {
         case INDEX -> this.indexView(q);
         case CRAFTABLES -> this.filtered(type, q, this::wrappedCraftables);
         case FAVORITES -> this.filtered(type, q, ItemListOverlay::favoriteItems);
         case LOOKUP_HISTORY -> this.filtered(type, q, () -> this.wrappedHistory(false));
         case CRAFT_HISTORY -> this.filtered(type, q, () -> this.wrappedHistory(true));
         default -> EMPTY_SOURCE;
      });
   }

   private List<Favorites.Entry> wrappedCraftables() {
      List<ItemStack> src = Craftables.get(this.screen);
      if (src != this.wrapCraftSrc || this.wrapCraftOut == null) {
         this.wrapCraftOut = wrap(src);
         this.wrapCraftSrc = src;
      }

      return this.wrapCraftOut;
   }

   private List<Favorites.Entry> wrappedHistory(boolean crafts) {
      int v = History.version();
      if (crafts) {
         if (this.wrapCraftHistOut == null || this.wrapCraftHistVer != v) {
            this.wrapCraftHistOut = wrap(History.crafts());
            this.wrapCraftHistVer = v;
         }

         return this.wrapCraftHistOut;
      } else {
         if (this.wrapLookupOut == null || this.wrapLookupVer != v) {
            this.wrapLookupOut = wrap(History.lookups());
            this.wrapLookupVer = v;
         }

         return this.wrapLookupOut;
      }
   }

   private static List<Favorites.Entry> wrap(List<ItemStack> stacks) {
      List<Favorites.Entry> out = new ArrayList<>(stacks.size());

      for (ItemStack s : stacks) {
         out.add(new Favorites.Entry(s, null));
      }

      return out;
   }

   private ItemListOverlay.Source filtered(TeiConfig.SidebarType type, String q, Supplier<List<Favorites.Entry>> all) {
      List<Favorites.Entry> list = all.get();
      if (q.isBlank()) {
         return listSource(list);
      } else {
         Object[] c = this.filteredCache.get(type);
         if (c != null && c[0].equals(q) && c[1].equals(list)) {
            return listSource(castEntries(c[2]));
         } else {
            Predicate<ItemStack> m = this.matcher();
            List<Favorites.Entry> out = new ArrayList<>();

            for (Favorites.Entry e : list) {
               if (m.test(e.stack())) {
                  out.add(e);
               }
            }

            this.filteredCache.put(type, new Object[]{q, list, out});
            return listSource(out);
         }
      }
   }

   private static List<Favorites.Entry> castEntries(Object o) {
      return (List<Favorites.Entry>)o;
   }

   public void beginDrag(Favorites.Entry entry) {
      this.pressEntry = entry;
      this.pressSpace = null;
      this.dragging = true;
   }

   public boolean isDragging() {
      return this.dragging && this.pressEntry != null;
   }

   public boolean mouseDragged(double mx, double my) {
      if (this.openDrag != null) {
         ItemListOverlay.OpenRecipe r = this.openDrag;
         r.display()
            .mouseDragged(
               (mx - (double)r.x()) / (double)r.scale(),
               (my - (double)r.y()) / (double)r.scale(),
               0,
               (mx - this.openDragX) / (double)r.scale(),
               (my - this.openDragY) / (double)r.scale()
            );
         this.openDragX = mx;
         this.openDragY = my;
         return true;
      } else {
         for (ItemListOverlay.Panel p : this.panels) {
            if (p.draggingBar) {
               this.dragBar(p, my);
               return true;
            }
         }

         if (this.pressEntry == null) {
            return false;
         } else {
            if (!this.dragging && Math.abs(mx - this.pressX) + Math.abs(my - this.pressY) > 3.0) {
               this.dragging = true;
            }

            return true;
         }
      }
   }

   private void dragBar(ItemListOverlay.Panel p, double my) {
      if (p.space != null) {
         double frac = (my - (double)p.space.ty) / (double)Math.max(1, p.space.th * 18);
         p.scrollTarget = p.scroll = Math.max(
            0.0, Math.min((double)p.maxScroll(), (double)(Math.round(frac * (double)p.rows()) * 18L) - (double)(p.space.th * 18) / 2.0)
         );
         if (!TeiConfig.SMOOTH_SCROLLING.get()) {
            p.scrollTarget = p.scroll = (double)(Math.round(p.scrollTarget / 18.0) * 18L);
         }
      }
   }

   @Nullable
   private ItemListOverlay.Space favoritesSpaceAt(double mx, double my) {
      for (ItemListOverlay.Panel p : this.panels) {
         if (p.visible() && p.type() == TeiConfig.SidebarType.FAVORITES && p.bounds().contains((int)mx, (int)my)) {
            return p.space;
         }
      }

      return null;
   }

   @Nullable
   private ItemListOverlay.Space anyFavoritesSpace() {
      for (ItemListOverlay.Panel p : this.panels) {
         if (p.visible() && p.type() == TeiConfig.SidebarType.FAVORITES) {
            return p.space;
         }
      }

      return null;
   }

   private int favoriteIndexAt(ItemListOverlay.Space s, double mx, double my) {
      List<Favorites.Entry> items = favoriteItems();
      int idx = s.startIndex() + s.closestEdge(mx, my);
      idx = Math.max(0, Math.min(items.size(), idx));
      return idx >= items.size() ? Favorites.entries().size() : Math.max(0, Favorites.entries().indexOf(items.get(idx)));
   }

   public boolean mouseReleased(Screen screen, double mx, double my, int button) {
      if (this.openDrag != null) {
         this.openDrag = null;
         return true;
      } else {
         boolean wasBar = false;

         for (ItemListOverlay.Panel p : this.panels) {
            wasBar |= p.draggingBar;
            p.draggingBar = false;
         }

         if (wasBar) {
            return true;
         } else if (this.pressEntry == null) {
            return false;
         } else {
            Favorites.Entry e = this.pressEntry;
            ItemListOverlay.Space from = this.pressSpace;
            int fromIndex = this.pressIndex;
            boolean wasDragging = this.dragging;
            this.pressEntry = null;
            this.pressSpace = null;
            this.dragging = false;
            boolean fromFavorites = from != null && from.type() == TeiConfig.SidebarType.FAVORITES;
            if (wasDragging) {
               ItemListOverlay.Space fav = this.favoritesSpaceAt(mx, my);
               if (fav == null && Favorites.actionOf(e.stack()) == null && GhostDrop.tryDrop(screen, e.stack(), mx, my)) {
                  return true;
               } else {
                  if (fav != null) {
                     int to = this.favoriteIndexAt(fav, mx, my);
                     if (fromFavorites) {
                        Favorites.move(e, to);
                     } else {
                        Favorites.insert(e, to);
                     }
                  } else if (fromFavorites) {
                     Favorites.remove(e);
                  }

                  return true;
               }
            } else {
               if (from != null && from.type() == TeiConfig.SidebarType.INDEX) {
                  ItemListOverlay.Source src = from.source();
                  if (fromIndex < src.size()) {
                     byte kind = src.kind(fromIndex);
                     if (kind == 1 || kind == 2 && Screen.hasControlDown()) {
                        Object g = src.group(fromIndex);
                        if (g != null) {
                           Object parent = this.parentOf.get(g);
                           if (kind == 1 && Screen.hasControlDown() && parent != null && EXPANDED.contains(parent)) {
                              g = parent;
                           }

                           this.toggleGroup(g);
                           return true;
                        }
                     }
                  }
               }

               String action = Favorites.actionOf(e.stack());
               if (action != null) {
                  if (!Favorites.runSpecial(action)) {
                     Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("tei.favorites.special.no_permission"), false);
                  }
               } else if (e.recipe() != null) {
                  RecipeScreen.openPinned(e.recipe(), e.stack());
               } else if (TeiConfig.LEFT_CLICK_SHOWS_RECIPES.get() && TeiKeys.matchesMouse(TeiKeys.VIEW_RECIPES, 0)) {
                  openRecipes(e.stack(), false);
               }

               return true;
            }
         }
      }
   }

   public static boolean openRecipes(ItemStack stack, boolean uses) {
      boolean ok = RecipeScreen.open(stack, uses);
      if (ok) {
         History.addLookup(stack);
      }

      return ok;
   }

   private static FormattedCharSequence colorQuery(String visible, Integer start) {
      String full = INSTANCE.search != null ? INSTANCE.search.getValue() : visible;
      int[] colors = new int[full.length()];
      Arrays.fill(colors, 16777215);
      if (INSTANCE.noResults) {
         Arrays.fill(colors, 16733525);
      } else if (INSTANCE.calcResult == null) {
         int pos = 0;

         for (String tok : tokens(full)) {
            int i = full.indexOf(tok, pos);
            if (i < 0) {
               break;
            }

            int end = i + tok.length();
            pos = end;
            int j = i;
            if (full.charAt(i) == '-' && tok.length() > 1) {
               j = i + 1;
               colors[i] = 16733525;
            }

            int c = 16777215;
            if (j < end) {
               char p = full.charAt(j);
               if (p == '@') {
                  c = 5592575;
               } else if (p == '#') {
                  c = 5635925;
               } else if (p == '$') {
                  c = 16777045;
               } else if (p == '&') {
                  // & item id, % creative tab
                  c = 16755455;
               } else if (p == '%') {
                  c = 5636095;
               }
            }

            int prefixEnd = j + (c == 16777215 ? 0 : 1);
            boolean regex = end - prefixEnd > 1 && full.charAt(prefixEnd) == '/' && full.charAt(end - 1) == '/';

            for (int k = j; k < end; k++) {
               colors[k] = c;
            }

            if (regex) {
               int rc = switch (c) {
                  case 5592575 -> 10181851;
                  case 5635925 -> 4319950;
                  case 16777045 -> 12448902;
                  case 16755455 -> 13395660;
                  case 5636095 -> 4500172;
                  default -> 16733525;
               };

               for (int k = prefixEnd + 1; k < end - 1; k++) {
                  colors[k] = rc;
               }
            }
         }
      }

      List<FormattedCharSequence> parts = new ArrayList<>();

      for (int k = 0; k < visible.length(); k++) {
         int idx = start + k;
         int color = idx < colors.length ? colors[idx] : 16777215;
         parts.add(FormattedCharSequence.forward(String.valueOf(visible.charAt(k)), Style.EMPTY.withColor(color)));
      }

      return FormattedCharSequence.composite(parts);
   }

   private static List<String> tokens(String q) {
      List<String> out = new ArrayList<>();
      int i = 0;
      int n = q.length();

      while (i < n) {
         while (i < n && q.charAt(i) == ' ') {
            i++;
         }

         if (i >= n) {
            break;
         }

         int s = i;
         int j = i;
         if (i < n && q.charAt(i) == '-') {
            j = i + 1;
         }

         if (j < n && "@#$%&".indexOf(q.charAt(j)) >= 0) {
            j++;
         }

         if (j < n && (q.charAt(j) == '/' || q.charAt(j) == '"')) {
            char close = q.charAt(j);
            int k = j + 1;

            while (k < n && q.charAt(k) != close) {
               k += close == '/' && q.charAt(k) == '\\' && k + 1 < n ? 2 : 1;
            }

            if (k < n) {
               out.add(q.substring(i, k + 1));
               i = k + 1;
               continue;
            }
         }

         while (i < n && q.charAt(i) != ' ') {
            i++;
         }

         out.add(q.substring(s, i));
      }

      return out;
   }

   private static List<Favorites.Entry> favoriteItems() {
      int v = Favorites.version();
      int tv = dev.lorp.tei.client.TreeProgress.version();
      List<Favorites.Entry> cached = favItemsCache;
      if (cached != null && favItemsVersion == v && favTreeVersion == tv) {
         return cached;
      }

      List<Favorites.Entry> out = new ArrayList<>(dev.lorp.tei.client.TreeProgress.entries());
      favTreeVersion = tv;

      for (Favorites.Entry e : Favorites.entries()) {
         if (!e.display()) {
            out.add(e);
         }
      }

      favItemsCache = out;
      favItemsVersion = v;
      return out;
   }

   private static List<Favorites.Entry> favoriteDisplays() {
      List<Favorites.Entry> out = new ArrayList<>();

      for (Favorites.Entry e : Favorites.entries()) {
         if (e.display() && e.recipe() != null) {
            out.add(e);
         }
      }

      return out;
   }

   private void layoutOpenRecipes() {
      this.openRecipes.clear();

      for (ItemListOverlay.Panel p : this.panels) {
         if (p.space != null) {
            p.space.rowShift = 0;
            p.space.itemStart = -1;
         }
      }

      for (ItemListOverlay.Panel px : this.panels) {
         if (px.visible() && px.type() == TeiConfig.SidebarType.FAVORITES && px.space != null) {
            List<ItemListOverlay.FavoritePage> pages = this.favoritePages(px);
            if (pages.isEmpty()) {
               return;
            }

            ItemListOverlay.FavoritePage page = pages.get(Math.floorMod(px.page, pages.size()));
            this.openRecipes.addAll(page.recipes());
            px.space.rowShift = page.rowShift();
            px.space.itemStart = page.itemStart();
            return;
         }
      }
   }

   private List<ItemListOverlay.FavoritePage> favoritePages(ItemListOverlay.Panel p) {
      if (!this.rendering) {
         return this.buildFavoritePages(p);
      } else if (this.favPagesFrame == this.frame && this.favPagesPanel == p && this.favPages != null) {
         return this.favPages;
      } else {
         List<ItemListOverlay.FavoritePage> pages = this.buildFavoritePages(p);
         this.favPages = pages;
         this.favPagesPanel = p;
         this.favPagesFrame = this.frame;
         return pages;
      }
   }

   private List<RecipeScreen.ButtonType> pinnedButtons(TeiDisplay d) {
      if (!this.rendering) {
         return RecipeScreen.pinnedButtons(d);
      } else {
         if (this.frameButtonsAt != this.frame) {
            this.frameButtons.clear();
            this.frameButtonsAt = this.frame;
         }

         return this.frameButtons.computeIfAbsent(d, RecipeScreen::pinnedButtons);
      }
   }

   private List<ItemListOverlay.FavoritePage> buildFavoritePages(ItemListOverlay.Panel p) {
      List<ItemListOverlay.FavoritePage> pages = new ArrayList<>();
      ItemListOverlay.Space s = p.space;
      if (s != null && s.tw > 0 && s.pageSize > 0) {
         List<Favorites.Entry> displays = favoriteDisplays();
         int itemCount = p.isSearch() ? s.source().size() : favoriteItems().size();
         int width = s.tw * 18;
         int limit = s.ty + s.th * 18;
         int ri = 0;
         int ii = 0;
         boolean single = TeiConfig.RECIPE_PAGE_MODE.get() == TeiConfig.RecipePageMode.SINGLE;
         if (single) {
            return this.buildSingleFavoritePages(s, displays, itemCount, width);
         }

         favRecipeCount = 0;

         for (int page = 0; page < 200; page++) {
            int y = s.ty;
            List<ItemListOverlay.OpenRecipe> cur = new ArrayList<>();

            while (ri < displays.size()) {
               Favorites.Entry e = displays.get(ri);
               TeiDisplay d = IndexManager.get().byRecipeId(e.recipe());
               if (d == null) {
                  ri++;
               } else {
                  int buttonCount = this.pinnedButtons(d).size();
                  int buttons = buttonCount == 0 ? 0 : 15;
                  int[] b = d.bounds();
                  float scale = Math.min(1.0F, (float)(width - 8 - buttons) / (float)(b[2] + 8));
                  // The button column beside a short recipe reaches below its frame: keep the next row under both.
                  int h = Math.max((int)((float)(b[3] + 8) * scale), buttonColumnHeight(buttonCount));
                  if (y + h > limit && !cur.isEmpty()) {
                     break;
                  }

                  cur.add(placed(e, d, s.tx, y, scale));
                  y += h + 4;
                  ri++;
               }
            }

            int shift = cur.isEmpty() ? 0 : Math.min(s.th, (y - s.ty + 18 - 1) / 18);
            int cap = 0;

            for (int r = shift; r < s.th; r++) {
               cap += s.widths[r];
            }

            int start = ii;
            ii += Math.max(0, Math.min(cap, itemCount - ii));
            pages.add(new ItemListOverlay.FavoritePage(cur, shift, start));
            if (ri >= displays.size() && ii >= itemCount || cur.isEmpty() && cap == 0) {
               break;
            }
         }

         return pages;
      } else {
         return pages;
      }
   }

   /** In "one recipe per page" mode the bookmarked recipes have their own index, switched by the arrows beside the recipe. */
   private static int favRecipeIndex;
   private static int favRecipeCount;
   @Nullable
   private static java.util.Set<Favorites.Entry> favSeen;

   /** Statics holding stacks of the world being left. */
   public static void resetStatics() {
      favSeen = null;
   }
   private static final int SINGLE_ARROW = 12;

   /**
    * One bookmarked recipe at a time: it stays on top of every page and the side arrows switch it, while the panel's
    * own page arrows keep paging the favourite items below it.
    */
   private List<ItemListOverlay.FavoritePage> buildSingleFavoritePages(ItemListOverlay.Space s, List<Favorites.Entry> displays, int itemCount, int width) {
      List<ItemListOverlay.FavoritePage> pages = new ArrayList<>();
      List<Favorites.Entry> valid = new ArrayList<>();
      List<TeiDisplay> ds = new ArrayList<>();

      for (Favorites.Entry e : displays) {
         TeiDisplay d = IndexManager.get().byRecipeId(e.recipe());
         if (d != null) {
            valid.add(e);
            ds.add(d);
         }
      }

      favRecipeCount = valid.size();
      // A recipe bookmarked since the last layout is shown right away.
      if (favSeen != null) {
         for (int k = valid.size() - 1; k >= 0; k--) {
            if (!favSeen.contains(valid.get(k))) {
               favRecipeIndex = k;
               break;
            }
         }
      }

      favSeen = new java.util.HashSet<>(valid);
      List<ItemListOverlay.OpenRecipe> cur = new ArrayList<>();
      int y = s.ty;
      if (!valid.isEmpty()) {
         int i = Math.floorMod(favRecipeIndex, valid.size());
         TeiDisplay d = ds.get(i);
         boolean hasButtons = !this.pinnedButtons(d).isEmpty();
         boolean multi = valid.size() > 1;
         // Room inside the panel for the arrows (left of the window, right of its buttons) and the "1/N" counter on top.
         int padL = multi ? SINGLE_ARROW + 3 : 0;
         int padR = (hasButtons ? 15 : 0) + (multi ? SINGLE_ARROW + 3 : 0);
         int padY = multi ? 11 : 0;
         int[] b = d.bounds();
         float scale = Math.min(1.0F, (float)(width - padL - padR) / (float)(b[2] + 8));
         y += padY;
         cur.add(placed(valid.get(i), d, s.tx + padL, y, scale));
         y += Math.max((int)((float)(b[3] + 8) * scale), buttonColumnHeight(this.pinnedButtons(d).size())) + 4;
      }

      int shift = cur.isEmpty() ? 0 : Math.min(s.th, (y - s.ty + 18 - 1) / 18);
      int cap = 0;

      for (int r = shift; r < s.th; r++) {
         cap += s.widths[r];
      }

      int ii = 0;

      for (int page = 0; page < 200; page++) {
         int start = ii;
         ii += Math.max(0, Math.min(cap, itemCount - ii));
         pages.add(new ItemListOverlay.FavoritePage(List.copyOf(cur), shift, start));
         if (ii >= itemCount || cap == 0) {
            break;
         }
      }

      return pages;
   }

   /** Left and right switch arrows {x, y} beside the single bookmarked recipe, or null when there is nothing to switch. */
   @Nullable
   private int[][] singleArrows() {
      if (favRecipeCount < 2 || this.openRecipes.size() != 1 || TeiConfig.RECIPE_PAGE_MODE.get() != TeiConfig.RecipePageMode.SINGLE) {
         return null;
      }

      ItemListOverlay.OpenRecipe r = this.openRecipes.getFirst();
      int left = r.left();
      int top = r.top();
      int h = r.bottom() - top;
      int size = SINGLE_ARROW;
      int right = this.pinnedButtons(r.display()).isEmpty() ? r.right() + 3 : pinButtonPos(r, 0)[0] + 15;
      // Both arrows sit at the vertical centre of the recipe window itself.
      int ay = top + (h - size) / 2;

      return new int[][]{{Math.max(1, left - size - 3), ay}, {right, ay}};
   }

   /** Height of the column of {@link #pinButtonPos} buttons: 12px buttons, 13px apart. */
   private static int buttonColumnHeight(int count) {
      return count <= 0 ? 0 : (count - 1) * 13 + 12;
   }

   private static int[] pinButtonPos(ItemListOverlay.OpenRecipe r, int i) {
      return new int[]{r.right() + 2, r.top() + i * 13};
   }

   /**
    * A bookmarked recipe whose frame (drawn around {@link TeiDisplay#bounds()}, which can be larger than the display's
    * width and height, e.g. Ad Astra machines) starts at frameX, frameY.
    */
   private static ItemListOverlay.OpenRecipe placed(Favorites.Entry e, TeiDisplay d, int frameX, int frameY, float scale) {
      int[] b = d.bounds();
      return new ItemListOverlay.OpenRecipe(
         e, d, frameX - (int)Math.floor((double)((float)(b[0] - 4) * scale)), frameY - (int)Math.floor((double)((float)(b[1] - 4) * scale)), scale
      );
   }

   private void renderOpenRecipes(GuiGraphics g, int mx, int my) {
      this.openHover = null;
      this.openHoverInfo = null;
      this.openButtonTip = null;
      long tick = System.currentTimeMillis() / 50L;

      for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
         DisplayRenderer.Hover h = DisplayRenderer.renderScaled(g, r.display(), r.x(), r.y(), r.scale(), mx, my, tick);
         if (h != null) {
            this.openHoverInfo = h;
            if (h.stack() != null) {
               this.openHover = h.stack();
            }
         }

         List<RecipeScreen.ButtonType> buttons = this.pinnedButtons(r.display());

         for (int i = 0; i < buttons.size(); i++) {
            int[] p = pinButtonPos(r, i);
            List<Component> tip = RecipeScreen.drawPinnedButton(g, buttons.get(i), r.display(), r.x(), r.y(), p[0], p[1], mx, my);
            if (tip != null) {
               this.openButtonTip = tip;
            }
         }
      }

      int[][] arrows = this.singleArrows();
      if (arrows != null) {
         int n = SINGLE_ARROW;

         for (int k = 0; k < 2; k++) {
            int ax = arrows[k][0];
            int ay = arrows[k][1];
            boolean over = mx >= ax && mx < ax + n && my >= ay && my < ay + n;
            // The 12px page arrow, drawn a bit larger.
            TeiDraw.tex(g, TeiDraw.BUTTONS, ax, ay, n, n, k * 12, over ? 12 : 0, 12, 12);
         }

         // Which bookmarked recipe this is, centred above the recipe window.
         ItemListOverlay.OpenRecipe r = this.openRecipes.getFirst();
         String num = (Math.floorMod(favRecipeIndex, favRecipeCount) + 1) + "/" + favRecipeCount;
         Font font = Minecraft.getInstance().font;
         int cx = (r.left() + r.right()) / 2;
         g.drawString(font, num, cx - font.width(num) / 2, r.top() - 10, -1, true);
      }
   }

   @Nullable
   public Favorites.Entry openRecipeAt(double mx, double my) {
      for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
         if (r.frame(mx, my)) {
            return r.entry();
         }
      }

      return null;
   }

   @Nullable
   public ItemStack openRecipeHover() {
      return this.openHover;
   }

   public void toggleCraftables() {
      boolean shown = false;

      for (ItemListOverlay.Panel p : this.panels) {
         if (p.type() == TeiConfig.SidebarType.CRAFTABLES) {
            shown = true;
            p.cycle(1);
         }
      }

      if (!shown) {
         for (ItemListOverlay.Panel px : this.panels) {
            if (px.supports(TeiConfig.SidebarType.CRAFTABLES)) {
               px.setType(TeiConfig.SidebarType.CRAFTABLES);
            }
         }
      }
   }

   public void toggleHidden() {
      this.hidden = !this.hidden;
   }

   private boolean configButtonVisible() {
      return this.resolve(TeiConfig.CONFIG_BUTTON_VISIBILITY.get());
   }

   private boolean treeButtonVisible() {
      return this.resolve(TeiConfig.RECIPE_TREE_BUTTON_VISIBILITY.get());
   }

   private boolean resolve(TeiConfig.ButtonVisibility v) {
      return switch (v) {
         case AUTO -> this.active && !this.hidden;
         case SHOWN -> this.active;
         case HIDDEN -> false;
      };
   }

   /** The entry tooltip drawn this frame, so it can be drawn again above pinned recipe windows. */
   @Nullable
   private Runnable lastTooltip;

   /**
    * Pinned recipe windows are drawn after the item list (above the screen), which covered the item list's own tooltip:
    * only the tooltip's frame edges showed around them, without the item name. Draw it again on top.
    */
   /** The recipe Show Craft displays for a stack: the player's default recipe, else the best craftable one, else the first. */
   @Nullable
   public TeiDisplay craftRecipe(ItemStack stack) {
      if (stack == null || stack.isEmpty() || Favorites.actionOf(stack) != null) {
         return null;
      }

      RecipeIndex index = IndexManager.get();
      long now = System.currentTimeMillis();
      // Asked every frame while the bind is held, and finding the craftable recipe asks every transfer handler.
      if (this.showCraftStack != null && this.showCraftIndex == index && now - this.showCraftAt < 500L && StackIdentity.same(this.showCraftStack, stack)) {
         return this.showCraftRecipe;
      }

      TeiDisplay d = null;
      ResourceLocation def = DefaultRecipes.get(stack);
      if (def != null) {
         d = index.byRecipeId(def);
      }

      if (d == null) {
         d = CraftBinds.preferred(stack, false);
      }

      if (d == null) {
         List<TeiDisplay> all = index.recipesFor(stack);
         d = all.isEmpty() ? null : all.getFirst();
      }

      this.showCraftStack = stack.copy();
      this.showCraftIndex = index;
      this.showCraftAt = now;
      this.showCraftRecipe = d;
      return d;
   }

   /** Show Craft over the screen's own slots: the recipe image ScreenTooltips adds to the replayed slot tooltip. */
   @Nullable
   public ClientTooltipComponent showCraftTooltip() {
      Screen current = Minecraft.getInstance().screen;
      if (current == this.screen && current instanceof AbstractContainerScreen<?> acs && acs.getMenu().getCarried().isEmpty() && TeiKeys.SHOW_CRAFT.isHeld()) {
         Slot slot = acs.hoveredSlot;
         if (slot != null && slot.hasItem()) {
            TeiDisplay d = this.craftRecipe(slot.getItem());
            if (d != null) {
               return new RecipeTooltip.Client(new RecipeTooltip(d));
            }
         }
      }

      return null;
   }

   public void redrawTooltip() {
      Runnable r = this.lastTooltip;
      if (r != null) {
         r.run();
      }
   }

   public void render(GuiGraphics g, int mx, int my, float pt) {
      this.frame++;
      this.rendering = true;
      this.lastTooltip = null;

      try {
         this.renderFrame(g, mx, my, pt);
      } finally {
         this.rendering = false;
      }
   }

   private void renderFrame(GuiGraphics g, int mx, int my, float pt) {
      if (this.screen != null) {
         this.renderTopEffects(g, mx, my);
      }

      if (this.active) {
         Font font = Minecraft.getInstance().font;
         Minecraft mc = Minecraft.getInstance();
         if (!this.hidden) {
            this.relayout();
            this.renderSlotHighlight(g);
         }

         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 100.0F);
         boolean overConfig = this.configButtonVisible() && mx >= this.configX && mx < this.configX + 20 && my >= this.treeY && my < this.treeY + 20;
         boolean overTree = this.treeButtonVisible() && mx >= this.treeX && mx < this.treeX + 20 && my >= this.treeY && my < this.treeY + 20;
         if (this.configButtonVisible()) {
            TeiDraw.button(g, this.configX, this.treeY, 20, 20, 204, 0, overConfig, true);
         }

         if (this.treeButtonVisible()) {
            TeiDraw.button(g, this.treeX, this.treeY, 20, 20, 184, 0, overTree, true);
         }

         if (this.hidden) {
            g.pose().popPose();
            if (overConfig) {
               g.renderComponentTooltip(font, this.configTooltip(), mx, my);
            } else if (overTree) {
               g.renderComponentTooltip(font, List.of(Component.translatable("tei.tree.title")), mx, my);
            }
         } else {
            this.layoutOpenRecipes();
            ItemListOverlay.Hit hovered = null;
            ItemListOverlay.Panel hoveredCycle = null;
            boolean clearHovered = false;
            boolean cheat = Cheats.isCheatMode();

            for (ItemListOverlay.Panel p : this.panels) {
               if (p.visible()) {
                  ItemListOverlay.Space main = p.space;
                  this.renderBackground(g, p);
                  if (p.header) {
                     int pages = p.totalPages();
                     if (!p.scrolling()) {
                        p.page = Math.floorMod(p.page, pages);
                     }

                     boolean multi = pages > 1;
                     TeiDraw.button(g, main.tx, main.ty - 18, 16, 16, 224, 0, p.overHeaderLeft((double)mx, (double)my), multi);
                     TeiDraw.button(g, main.tx + main.tw * 18 - 16, main.ty - 18, 16, 16, 240, 0, p.overHeaderRight((double)mx, (double)my), multi);
                     if (main.tw > 2) {
                        boolean over = p.overCycle((double)mx, (double)my);
                        TeiDraw.tex(g, TeiDraw.WIDGETS, main.tx + 18, main.ty - 19, typeU(p.type()), 146 + (over ? 16 : 0), 16, 16);
                        if (over) {
                           hoveredCycle = p;
                        }
                     }

                     if (p.type() == TeiConfig.SidebarType.FAVORITES && main.tw > 3) {
                        boolean overClear = p.overUnpinAll((double)mx, (double)my);
                        TeiDraw.tex(g, TeiDraw.WIDGETS, main.tx + 36, main.ty - 19, 112, overClear ? 162 : 146, 16, 16);
                        if (overClear) {
                           clearHovered = true;
                        }
                     }

                     int page = Math.floorMod(p.currentPage(), pages);
                     Component text = TeiDraw.pageText(page + 1, pages, (main.tw - 3) * 18);
                     Component status = p.type() == TeiConfig.SidebarType.INDEX ? this.indexStatus() : null;
                     if (status != null && font.width(status) <= (main.tw - 3) * 18) {
                        // A rebuild in progress shows in place of the page number while the old list stays usable.
                        text = status;
                     }

                     int cx = main.tx + main.tw * 18 / 2;
                     int maxLeft = (main.tw - 2) * 18 / 2 - 18;
                     int half = font.width(text) / 2;
                     if (half > maxLeft) {
                        cx += half - maxLeft;
                     }

                     TeiDraw.centered(g, font, text, cx, main.ty - 15, -1);
                     if (multi && main.tw > 2) {
                        int sl = main.tx + 18;
                        int sw = main.tw * 18 - 36;
                        int sy = main.ty - 4;
                        g.fill(sl, sy, sl + sw, sy + 2, 1431655765);
                        TeiDraw.scroll(g, sl, sy, sw, 2, page, pages, -1);
                     }
                  } else if (!p.scrolling()) {
                     p.page = Math.floorMod(p.page, p.totalPages());
                  }

                  for (ItemListOverlay.Space s : p.spaces) {
                     ItemListOverlay.Hit h = s.scrolling() ? this.renderScrolling(g, s, mx, my, cheat) : this.renderGrid(g, s, mx, my, cheat);
                     if (h != null) {
                        hovered = h;
                     }
                  }

                  if (p.type() == TeiConfig.SidebarType.INDEX && p.size() == 0) {
                     Component status = this.indexStatus();
                     if (status != null) {
                        List<FormattedCharSequence> wrapped = font.split(status, Math.max(18, main.tw * 18 - 4));

                        for (int li = 0; li < wrapped.size(); li++) {
                           g.drawCenteredString(font, wrapped.get(li), main.tx + main.tw * 18 / 2, main.ty + 4 + li * 10, -1);
                        }
                     }
                  }
               }
            }

            this.renderOpenRecipes(g, mx, my);
            this.renderSearch(g, font, mx, my, pt);
            this.renderSpecialMenu(g, font, mx, my);
            this.renderExclusionDebug(g);
            g.pose().popPose();
            if (this.isDragging()) {
               ItemListOverlay.Space fav = this.favoritesSpaceAt((double)mx, (double)my);
               if (fav != null) {
                  int edge = fav.closestEdge((double)mx, (double)my);
                  if (edge >= 0 && edge <= fav.capacity() && fav.capacity() > 0) {
                     int dx = edge >= fav.capacity() ? fav.rawX(fav.capacity() - 1) + 18 : fav.rawX(edge);
                     int dy = edge >= fav.capacity() ? fav.rawY(fav.capacity() - 1) : fav.rawY(edge);
                     g.pose().pushPose();
                     g.pose().translate(0.0F, 0.0F, 400.0F);
                     g.fill(dx - 1, dy, dx + 1, dy + 18, -16711681);
                     g.pose().popPose();
                  }
               }

               GhostDrop.render(g, this.screen, this.pressEntry.stack(), mx, my);
               g.pose().pushPose();
               g.pose().translate(0.0F, 0.0F, 500.0F);
               g.renderItem(this.pressEntry.stack(), mx - 8, my - 8);
               g.pose().popPose();
            } else {
               ItemStack carried = this.screen instanceof AbstractContainerScreen<?> acs ? acs.getMenu().getCarried() : ItemStack.EMPTY;
               if (!carried.isEmpty()) {
                  ItemListOverlay.Space over = this.spaceAt((double)mx, (double)my);
                  if (cheat && over != null && over.type() == TeiConfig.SidebarType.INDEX && TeiKeys.DELETE_CURSOR_STACK.isBound()) {
                     g.renderComponentTooltip(
                        font, List.of(Component.translatable("tei.cheat.delete_stack"), TeiKeys.DELETE_CURSOR_STACK.getBindText()), mx, my
                     );
                  }
               } else {
                  // Bookmarked recipe windows: drawn now and again at the very end of the frame (see redrawTooltip), so
                  // whatever other mods draw after the item list cannot cover the name.
                  Runnable openTip = null;
                  if (hovered == null && this.openButtonTip != null) {
                     List<Component> tip = this.openButtonTip;
                     openTip = () -> g.renderComponentTooltip(font, tip, mx, my);
                  } else if (hovered == null && this.openHoverInfo != null && !this.openHoverInfo.tooltip().isEmpty()) {
                     DisplayRenderer.Hover info = this.openHoverInfo;
                     openTip = () -> ClientServices.CLIENT
                        .renderTooltip(g, font, info.tooltip(), DisplayRenderer.image(info), info.stack() != null ? info.stack() : ItemStack.EMPTY, mx, my);
                  } else if (hovered == null && this.openHover != null) {
                     ItemStack st = this.openHover;
                     List<Component> lines = Screen.getTooltipFromItem(mc, st);
                     openTip = () -> ClientServices.CLIENT.renderTooltip(g, font, lines, st.getTooltipImage(), st, mx, my);
                  }

                  if (openTip != null) {
                     openTip.run();
                     Runnable run = openTip;
                     this.lastTooltip = () -> {
                        g.pose().pushPose();
                        g.pose().translate(0.0F, 0.0F, 500.0F);
                        run.run();
                        g.pose().popPose();
                     };
                  }

                  if (hovered != null) {
                     Favorites.Entry e = hovered.entry;
                     List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(mc, e.stack()));
                     if (hovered.kind != 0) {
                        Component groupName = this.groupNames.get(hovered.space.source().group(hovered.index));
                        if (groupName != null) {
                           lines.add(groupName.copy().withStyle(ChatFormatting.GRAY));
                        }
                     }

                     Object hoveredParent = hovered.kind != 0 ? this.parentOf.get(hovered.space.source().group(hovered.index)) : null;
                     if (hoveredParent != null && this.groupNames.get(hoveredParent) != null) {
                        lines.add(Component.translatable("tei.collapse.in_parent", this.groupNames.get(hoveredParent)).withStyle(ChatFormatting.DARK_GRAY));
                     }

                     if (hovered.kind == 2) {
                        lines.add(Component.translatable("tei.collapse.member").withStyle(ChatFormatting.DARK_GRAY));
                     } else if (hovered.kind == 1) {
                        lines.add(Component.translatable("tei.collapse.head", new Object[]{hovered.groupSize}).withStyle(ChatFormatting.DARK_GRAY));
                        if (hoveredParent != null) {
                           lines.add(Component.translatable("tei.collapse.parent_hint").withStyle(ChatFormatting.DARK_GRAY));
                        }
                     }

                     lines.addAll(dev.lorp.tei.client.TreeProgress.tooltip(e));
                     lines.addAll(SyntheticFavorites.tooltip(e));

                     String action = Favorites.actionOf(e.stack());
                     if (action != null) {
                        lines.add(
                           Favorites.canRunSpecial()
                              ? Component.translatable("tei.favorites.special.run", "/" + Favorites.commandOf(action)).withStyle(ChatFormatting.GRAY)
                              : Component.translatable("tei.favorites.special.no_permission").withStyle(ChatFormatting.RED)
                        );
                     }

                     TeiDisplay recipe = e.recipe() != null ? IndexManager.get().byRecipeId(e.recipe()) : null;
                     if (recipe == null && !e.display() && TeiKeys.SHOW_CRAFT.isHeld()) {
                        // Show Craft (EMI): the recipe crafting this stack would use.
                        recipe = this.craftRecipe(e.stack());
                     }

                     Optional<TooltipComponent> image = recipe != null ? Optional.of(new RecipeTooltip(recipe)) : e.stack().getTooltipImage();
                     ClientServices.CLIENT.renderTooltip(g, font, lines, image, e.stack(), mx, my);
                     this.lastTooltip = () -> {
                        g.pose().pushPose();
                        g.pose().translate(0.0F, 0.0F, 500.0F);
                        ClientServices.CLIENT.renderTooltip(g, font, lines, image, e.stack(), mx, my);
                        g.pose().popPose();
                     };
                  } else if (clearHovered) {
                     g.renderComponentTooltip(
                        font,
                        List.of(
                           Component.translatable("tei.favorites.unpin_all"),
                           Component.translatable("tei.favorites.unpin_all_hint").withStyle(ChatFormatting.GRAY),
                           Component.translatable("tei.favorites.special.add_hint").withStyle(ChatFormatting.GRAY)
                        ),
                        mx,
                        my
                     );
                  } else if (hoveredCycle != null) {
                     TeiConfig.SidebarType t = hoveredCycle.type();
                     List<Component> linesx = new ArrayList<>(
                        List.of(TeiConfig.enumText(t), Component.translatable(TeiConfig.enumKey(t) + ".description").withStyle(ChatFormatting.GRAY))
                     );
                     if (hoveredCycle.pages().size() > 1) {
                        linesx.add(Component.translatable("tei.sidebar.cycle").withStyle(ChatFormatting.GRAY));
                     }

                     g.renderComponentTooltip(font, linesx, mx, my);
                  } else if (this.search != null && this.search.isVisible() && this.search.isMouseOver((double)mx, (double)my) && !this.search.isFocused()) {
                     List<Component> help = new ArrayList<>();

                     for (String line : Component.translatable("tei.search.help").getString().split("\n")) {
                        int c = switch (line.isEmpty() ? ' ' : line.charAt(0)) {
                           case '@' -> 5592575;
                           case '#' -> 5635925;
                           case '$' -> 16777045;
                           case '&' -> 5636095;
                           case '%' -> 16755200;
                           case '-' -> 16733525;
                           default -> -1;
                        };
                        int sep = line.indexOf(32);
                        if (c != -1 && sep > 0) {
                           String token = line.substring(0, sep);
                           help.add(
                              Component.literal(token)
                                 .withStyle(sx -> sx.withColor(c))
                                 .append(Component.literal(line.substring(sep)).withStyle(ChatFormatting.GRAY))
                           );
                        } else {
                           help.add(Component.literal(line));
                        }
                     }

                     g.renderComponentTooltip(font, help, mx, my);
                  } else if (overConfig) {
                     g.renderComponentTooltip(font, this.configTooltip(), mx, my);
                  } else if (overTree) {
                     g.renderComponentTooltip(font, List.of(Component.translatable("tei.tree.title")), mx, my);
                  }
               }
            }
         }
      }
   }

   /** What the index is doing, for the item list: loading, waiting for the server's data, or failed; null when ready. */
   @Nullable
   private Component indexStatus() {
      boolean waiting = false;
      if (IndexManager.isDirty()) {
         try {
            waiting = IndexManager.waitForData.getAsBoolean();
         } catch (Throwable ignored) {
         }
      }

      if (waiting) {
         return Component.translatable("tei.loading.waiting").withStyle(ChatFormatting.GRAY);
      } else if (IndexManager.isBuilding() || IndexManager.isDirty()) {
         return Component.translatable("tei.loading").withStyle(ChatFormatting.GRAY);
      } else {
         // Nothing building and nothing queued but still no index: the build threw (the log has why).
         return IndexManager.get() == RecipeIndex.EMPTY && Minecraft.getInstance().level != null
            ? Component.translatable("tei.loading.failed").withStyle(ChatFormatting.RED)
            : null;
      }
   }

   private List<Component> configTooltip() {
      List<Component> list = new ArrayList<>();
      list.add(Component.translatable("tei.config"));
      if (Cheats.isCheatMode()) {
         list.add(Component.translatable("tei.cheat.on").withStyle(ChatFormatting.RED));
      }

      list.add(Component.translatable("tei.cheat.toggle_hint").withStyle(ChatFormatting.GRAY));
      return list;
   }

   /** Cheat mode on or off right away (bind, or Shift + click on the config button), with a message saying which. */
   public static void toggleCheatMode() {
      boolean on = !Cheats.isCheatMode();
      TeiConfig.CHEAT_MODE.set(on ? TeiConfig.CheatMode.TRUE : TeiConfig.CheatMode.FALSE);
      TeiConfig.SPEC.save();
      Minecraft.getInstance().gui.setOverlayMessage(Component.translatable(on ? "tei.cheat.turned_on" : "tei.cheat.turned_off"), false);
   }

   /** Next/previous page of the list under the mouse, or of the search list when the mouse is over none. */
   private boolean pageKey(int delta) {
      double[] m = mouse();
      ItemListOverlay.Space over = this.spaceAt(m[0], m[1]);
      ItemListOverlay.Panel p = over != null ? over.panel : this.searchPanel();
      if (p == null || !p.visible()) {
         return false;
      } else {
         p.turnPage(delta);
         return true;
      }
   }

   private static int typeU(TeiConfig.SidebarType t) {
      return switch (t) {
         case CRAFTABLES -> 16;
         case FAVORITES -> 32;
         case LOOKUP_HISTORY -> 80;
         case CRAFT_HISTORY -> 64;
         case CHESS -> 48;
         case EMPTY -> 96;
         default -> 0;
      };
   }

   private void renderBackground(GuiGraphics g, ItemListOverlay.Panel p) {
      ItemListOverlay.Space main = p.space;
      int headerOffset = p.header ? 18 : 0;
      if (p.theme == TeiConfig.SidebarTheme.VANILLA) {
         int totalHeight = 18 + headerOffset;

         for (ItemListOverlay.Space s : p.spaces) {
            totalHeight += s.th * 18 + 3;
         }

         TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, main.tx - 9, main.ty - 9 - headerOffset, main.tw * 18 + 18, totalHeight - 3, 0, 32, 8, 1);
      } else if (p.theme == TeiConfig.SidebarTheme.MODERN) {
         boolean odd = false;

         for (ItemListOverlay.Space s : p.spaces) {
            for (int y = 0; y < s.th; y++) {
               for (int x = 0; x < s.widths[y]; x++) {
                  int cx = s.getX(x, y);
                  int cy = s.getY(y);
                  boolean dark = (x + y & 1) == (odd ? 1 : 0);
                  g.fill(cx, cy, cx + 18, cy + 18, dark ? 1073741824 : 553648127);
               }
            }

            if (s.th % 2 == 1) {
               odd = !odd;
            }
         }
      }

      for (ItemListOverlay.Space s : p.spaces) {
         if (s != main) {
            for (int x = 0; x < s.tw * 18; x += 6) {
               g.fill(s.tx + 1 + x, s.ty - 2, s.tx + 1 + Math.min(x + 3, s.tw * 18), s.ty - 1, -6250336);
            }
         }
      }
   }

   @Nullable
   private ItemListOverlay.Hit renderGrid(GuiGraphics g, ItemListOverlay.Space s, int mx, int my, boolean cheat) {
      ItemListOverlay.Source src = s.source();
      int start = s.startIndex();
      TeiConfig.SidebarType type = s.type();
      ItemListOverlay.Hit hit = null;
      int i = start;

      label26:
      for (int yo = s.rowShift; yo < s.th; yo++) {
         for (int xo = 0; xo < s.widths[yo]; xo++) {
            if (i >= src.size()) {
               break label26;
            }

            int cx = s.getX(xo, yo);
            int cy = s.getY(yo);
            ItemListOverlay.Hit h = this.renderEntry(g, s, src, i, cx, cy, mx, my, type);
            if (h != null) {
               hit = h;
            }

            i++;
         }
      }

      this.flushEntries(g);
      return hit;
   }

   @Nullable
   private ItemListOverlay.Hit renderScrolling(GuiGraphics g, ItemListOverlay.Space s, int mx, int my, boolean cheat) {
      ItemListOverlay.Panel p = s.panel;
      p.scrollTarget = Math.max(0.0, Math.min((double)p.maxScroll(), p.scrollTarget));
      double diff = p.scrollTarget - p.scroll;
      p.scroll = Math.abs(diff) < 0.5 ? p.scrollTarget : p.scroll + diff * 0.35;
      ItemListOverlay.Source src = s.source();
      TeiConfig.SidebarType type = s.type();
      int top = s.ty;
      int bottom = s.ty + s.th * 18;
      g.enableScissor(s.tx, top, s.tx + s.tw * 18, bottom);
      int firstRow = (int)(p.scroll / 18.0);
      int offset = (int)Math.round(p.scroll - (double)(firstRow * 18));
      ItemListOverlay.Hit hit = null;

      for (int r = 0; r <= s.th; r++) {
         int row = firstRow + r;
         int cy = top + r * 18 - offset;

         for (int c = 0; c < s.tw; c++) {
            int i = row * s.tw + c;
            if (i >= src.size()) {
               break;
            }

            int cx = s.tx + c * 18;
            if (!this.cellExcluded(cx, Math.max(cy, top)) && !this.cellExcluded(cx, Math.min(cy + 18 - 1, bottom - 1))) {
               boolean inside = my >= top && my < bottom;
               ItemListOverlay.Hit h = this.renderEntry(g, s, src, i, cx, cy, inside ? mx : -1000, inside ? my : -1000, type);
               if (h != null) {
                  hit = h;
               }
            }
         }
      }

      this.flushEntries(g);
      g.disableScissor();
      if (p.maxScroll() > 0) {
         int bx = p.barX();
         g.fill(bx, top, bx + 2, bottom, 1431655765);
         int contentH = p.rows() * 18;
         int viewH = s.th * 18;
         int barH = Math.max(6, viewH * viewH / Math.max(1, contentH));
         int barY = top + (int)((double)(viewH - barH) * (p.scroll / (double)Math.max(1, p.maxScroll())));
         g.fill(bx, barY, bx + 2, barY + barH, !p.overBar((double)mx, (double)my) && !p.draggingBar ? -4144960 : -1);
      }

      return hit;
   }

   private boolean cellExcluded(int cx, int cy) {
      for (ExclusionAreas.Rect r : this.exclusions) {
         if (r.contains(cx, cy) || r.contains(cx + 18 - 1, cy)) {
            return true;
         }
      }

      return false;
   }

   private static void renderCheatTint(GuiGraphics g, ItemListOverlay.Space s) {
      for (int y = 0; y < s.th; y++) {
         if (s.widths[y] != 0) {
            int x0 = s.getX(0, y);
            g.fill(x0, s.getY(y), x0 + s.widths[y] * 18, s.getY(y) + 18, 822018048);
         }
      }
   }

   @Nullable
   private ItemListOverlay.Hit renderEntry(
      GuiGraphics g, ItemListOverlay.Space s, ItemListOverlay.Source src, int i, int cx, int cy, int mx, int my, TeiConfig.SidebarType type
   ) {
      int x = cx + 1;
      int y = cy + 1;
      Favorites.Entry e = src.get(i);
      byte kind = src.kind(i);
      if (kind == 1) {
         g.fill(cx, cy, cx + 18, cy + 18, 1079017727);
      } else if (kind == 2) {
         g.fill(cx, cy, cx + 18, cy + 18, 676372735);
      }

      if (e.display()) {
         TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, cx, cy, 18, 18, 27, 0, 4, 1);
         g.pose().pushPose();
         g.pose().translate((float)(x + 2), (float)(y + 2), 0.0F);
         g.pose().scale(0.75F, 0.75F, 1.0F);
         g.renderItem(e.stack(), 0, 0);
         g.pose().popPose();
      } else if (ModIngredientStacks.isCarrier(e.stack())) {
         g.renderItem(e.stack(), x, y);
      } else {
         this.batch.add(e.stack(), x, y);
      }

      boolean hover = mx >= cx && mx < cx + 18 && my >= cy && my < cy + 18;
      int flags = 0;
      if (type == TeiConfig.SidebarType.INDEX) {
         flags |= 1;
      }

      if (kind == 1) {
         flags |= 4;
      }

      if (e.recipe() != null && !e.display()) {
         flags |= 8;
      }

      if (hover) {
         flags |= 16;
      }

      if (dev.lorp.tei.client.TreeProgress.info(e) != null) {
         flags |= 32;
      }

      this.deferEntry(e.stack(), cx, cy, flags);
      this.ovEntries[this.ovCount - 1] = e;
      return hover ? new ItemListOverlay.Hit(s, i, e, kind, kind == 0 ? 1 : src.groupSize(i)) : null;
   }

   private void deferEntry(ItemStack stack, int cx, int cy, int flags) {
      if (this.ovCount == this.ovStacks.length) {
         int n = this.ovCount * 2;
         this.ovStacks = Arrays.copyOf(this.ovStacks, n);
         this.ovPos = Arrays.copyOf(this.ovPos, n * 2);
         this.ovFlags = Arrays.copyOf(this.ovFlags, n);
         this.ovEntries = Arrays.copyOf(this.ovEntries, n);
      }

      this.ovStacks[this.ovCount] = stack;
      this.ovPos[this.ovCount * 2] = cx;
      this.ovPos[this.ovCount * 2 + 1] = cy;
      this.ovFlags[this.ovCount] = flags;
      this.ovEntries[this.ovCount] = null;
      this.ovCount++;
   }

   private void flushEntries(GuiGraphics g) {
      this.batch.flush(g);
      // The batched items leave depth testing off, and the marks below (bookmark corners, chance dots) are immediate
      // blits: without the test they were painted over a tooltip drawn earlier in the frame (z 400), which hides the
      // items under it but not these marks. Test depth like the search box does.
      RenderSystem.enableDepthTest();
      try {
         this.flushOverlays(g);
         g.flush();
      } finally {
         RenderSystem.disableDepthTest();
      }
   }

   private void flushOverlays(GuiGraphics g) {
      int n = this.ovCount;

      for (int k = 0; k < n; k++) {
         ItemStack stack = this.ovStacks[k];
         int cx = this.ovPos[k * 2];
         int cy = this.ovPos[k * 2 + 1];
         int flags = this.ovFlags[k];
         int x = cx + 1;
         int y = cy + 1;
         if ((flags & 1) != 0) {
            DisplayRenderer.defaultedHighlight(g, stack, cx, cy);
         }

         if ((flags & 4) != 0) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            g.drawString(Minecraft.getInstance().font, "+", x - 1, y - 2, -1, true);
            g.pose().popPose();
         }

         if ((flags & 8) != 0) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            TeiDraw.tex(g, TeiDraw.WIDGETS, x + 12, y, 16, 252, 4, 4);
            g.pose().popPose();
         }

         if ((flags & 32) != 0 && this.ovEntries[k] != null) {
            dev.lorp.tei.client.TreeProgress.Info info = dev.lorp.tei.client.TreeProgress.info(this.ovEntries[k]);
            if (info != null) {
               String text = dev.lorp.tei.client.TreeProgress.compact(info.remaining());
               Font font = Minecraft.getInstance().font;
               g.pose().pushPose();
               g.pose().translate(0.0F, 0.0F, 200.0F);
               g.pose().translate((float)(x + 17), (float)(y + 17), 0.0F);
               g.pose().scale(0.5F, 0.5F, 1.0F);
               g.drawString(font, text, -font.width(text), -8, dev.lorp.tei.client.TreeProgress.color(info.state()), true);
               g.pose().popPose();
            }
         }

         if ((flags & 16) != 0 && TeiConfig.SHOW_HOVER_OVERLAY.get()) {
            TeiDraw.slotHighlight(g, x, y, 16, 16);
         }
      }

      Arrays.fill(this.ovStacks, 0, n, null);
      Arrays.fill(this.ovEntries, 0, n, null);
      this.ovCount = 0;
   }

   private void renderSearch(GuiGraphics g, Font font, int mx, int my, float pt) {
      if (this.search != null && this.search.isVisible()) {
         this.noResults = false;
         if (this.calcResult == null && !this.query.isBlank()) {
            ItemListOverlay.Panel sp = this.searchPanel();
            this.noResults = sp != null && sp.space != null && sp.size() == 0;
         }

         this.search.setTextColor(this.noResults ? -43691 : -2039584);
         // The batched item draws before this leave depth testing off (vanilla RenderType clear state), so the box's
         // immediate sprite blit would paint over the screen's tooltip (z 400). Test depth so tooltips stay on top.
         RenderSystem.enableDepthTest();
         this.search.render(g, mx, my, pt);
         g.flush();
         RenderSystem.disableDepthTest();
         this.updateCompletions();
         this.renderCompletions(g, font, mx, my);
         if (this.calcResult != null) {
            String value = this.search.getValue();
            String suffix = " = " + this.calcResult;
            int textW = font.width(value);
            int inner = this.search.getInnerWidth();
            if (textW + font.width(suffix) <= inner) {
               g.pose().pushPose();
               g.pose().translate(0.0F, 0.0F, 1.0F);
               g.drawString(font, suffix, this.search.getX() + 4 + textW, this.search.getY() + (this.search.getHeight() - 8) / 2, -8355712, true);
               g.pose().popPose();
            }
         }

         if (this.highlight) {
            int border = -1118720;
            int x = this.search.getX();
            int y = this.search.getY();
            int w = this.search.getWidth();
            int h = this.search.getHeight();
            g.fill(x - 1, y - 1, x + w + 1, y, border);
            g.fill(x - 1, y + h, x + w + 1, y + h + 1, border);
            g.fill(x - 1, y - 1, x, y + h + 1, border);
            g.fill(x + w, y - 1, x + w + 1, y + h + 1, border);
         }
      }
   }

   /** x, y, width, height of the time / weather / game mode menu, kept on screen. */
   private int[] specialMenuBox() {
      Font font = Minecraft.getInstance().font;
      int w = 0;

      for (String a : Favorites.SPECIAL_ACTIONS) {
         w = Math.max(w, font.width(Favorites.specialName(a)));
      }

      w += 26;
      int h = Favorites.SPECIAL_ACTIONS.size() * 11 + 3;
      int sw = this.screen == null ? 1000 : this.screen.width;
      int sh = this.screen == null ? 1000 : this.screen.height;
      int x = Math.max(2, Math.min(this.specialMenu[0], sw - w - 2));
      int y = Math.max(2, Math.min(this.specialMenu[1], sh - h - 2));
      return new int[]{x, y, w, h};
   }

   private void renderSpecialMenu(GuiGraphics g, Font font, int mx, int my) {
      if (this.specialMenu != null) {
         int[] b = this.specialMenuBox();
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 450.0F);
         g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], -267386864);
         g.renderOutline(b[0], b[1], b[2], b[3], -11184811);

         for (int i = 0; i < Favorites.SPECIAL_ACTIONS.size(); i++) {
            String a = Favorites.SPECIAL_ACTIONS.get(i);
            int ry = b[1] + 2 + i * 11;
            if (mx >= b[0] && mx < b[0] + b[2] && my >= ry && my < ry + 11) {
               g.fill(b[0] + 1, ry, b[0] + b[2] - 1, ry + 11, 587202559);
            }

            boolean have = Favorites.contains(new Favorites.Entry(Favorites.special(a), null));
            g.pose().pushPose();
            g.pose().translate((float)(b[0] + 3), (float)(ry + 1), 0.0F);
            g.pose().scale(0.5625F, 0.5625F, 1.0F);
            g.renderItem(Favorites.special(a), 0, 0);
            g.pose().popPose();
            g.drawString(font, Favorites.specialName(a), b[0] + 16, ry + 2, have ? -8355712 : -2039584);
         }

         g.pose().popPose();
      }
   }

   /** Suggestions for the @ # & % word at the cursor; recomputed only when the text or the cursor moved. */
   private void updateCompletions() {
      if (this.search == null || !this.search.isFocused() || !TeiConfig.SEARCH_AUTOCOMPLETE.get()) {
         this.completions = List.of();
         this.completionFor = null;
         return;
      }

      String value = this.search.getValue();
      int cursor = Math.min(this.search.getCursorPosition(), value.length());
      String key = cursor + ":" + value;
      if (key.equals(this.completionFor)) {
         return;
      }

      this.completionFor = key;
      this.completions = List.of();
      this.completionSel = 0;
      if (key.equals(this.completionDismissed)) {
         return;
      }

      int start = cursor;

      while (start > 0 && !Character.isWhitespace(value.charAt(start - 1)) && value.charAt(start - 1) != '|') {
         start--;
      }

      int end = cursor;

      while (end < value.length() && !Character.isWhitespace(value.charAt(end))) {
         end++;
      }

      int at = start < cursor && value.charAt(start) == '-' ? start + 1 : start;
      if (at >= cursor || "@#&%".indexOf(value.charAt(at)) < 0) {
         return;
      }

      String partial = value.substring(at + 1, cursor);
      if (partial.startsWith("/")) {
         return;
      }

      if (partial.startsWith("\"")) {
         partial = partial.substring(1);
      }

      try {
         List<SearchIndex.Completion> list = IndexManager.get().search().completions(value.charAt(at), partial, 8);
         // Nothing left to suggest once the word already is the only match.
         if (list.size() == 1 && list.getFirst().insert().equalsIgnoreCase(value.substring(at + 1, end))) {
            return;
         }

         this.completions = list;
         this.completionStart = at + 1;
         this.completionEnd = end;
      } catch (Throwable ignored) {
      }
   }

   private void renderCompletions(GuiGraphics g, Font font, int mx, int my) {
      this.completionBox = null;
      if (this.completions.isEmpty() || this.search == null || this.screen == null || this.completionStart < 1 || this.completionStart > this.search.getValue().length()) {
         return;
      }

      String prefix = String.valueOf(this.search.getValue().charAt(this.completionStart - 1));
      int w = 0;

      for (SearchIndex.Completion c : this.completions) {
         w = Math.max(w, font.width(prefix + c.label()));
      }

      w = Math.min(w + 8, this.screen.width - 4);
      int h = this.completions.size() * 11 + 3;
      int x = Math.max(2, Math.min(this.search.getX(), this.screen.width - w - 2));
      int y = this.search.getY() - h - 1;
      if (y < 2) {
         y = this.search.getY() + this.search.getHeight() + 1;
      }

      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 450.0F);
      g.fill(x, y, x + w, y + h, -267386864);
      g.renderOutline(x, y, w, h, -11184811);

      for (int i = 0; i < this.completions.size(); i++) {
         int ry = y + 2 + i * 11;
         boolean over = mx >= x && mx < x + w && my >= ry && my < ry + 11;
         if (i == this.completionSel || over) {
            g.fill(x + 1, ry, x + w - 1, ry + 11, i == this.completionSel ? 1157627903 : 587202559);
         }

         g.drawString(font, font.plainSubstrByWidth(prefix + this.completions.get(i).label(), w - 6), x + 4, ry + 2, i == this.completionSel ? -171 : -2039584);
      }

      g.pose().popPose();
      this.completionBox = new int[]{x, y, w, h};
   }

   private void acceptCompletion(int i) {
      if (this.search != null && i >= 0 && i < this.completions.size()) {
         String value = this.search.getValue();
         int start = Math.min(this.completionStart, value.length());
         int end = Math.min(Math.max(this.completionEnd, start), value.length());
         String insert = this.completions.get(i).insert();
         String after = value.substring(end);
         String next = value.substring(0, start) + insert + (after.isEmpty() ? " " : after);
         this.search.setValue(next);
         int pos = Math.min(next.length(), start + insert.length() + (after.isEmpty() ? 1 : 0));
         this.search.moveCursorTo(pos, false);
         this.completions = List.of();
         this.completionFor = pos + ":" + this.search.getValue();
         this.completionDismissed = this.completionFor;
      }
   }

   private void renderSlotHighlight(GuiGraphics g) {
      if (this.highlight && this.screen instanceof AbstractContainerScreen<?> acs) {
         String q = this.effectiveQuery();
         if (!q.isBlank()) {
            Predicate<ItemStack> m = this.matcher();
            g.pose().pushPose();
            g.pose().translate((float)acs.leftPos, (float)acs.topPos, 300.0F);

            for (Slot slot : acs.getMenu().slots) {
               if (slot.isActive() && !this.highlightMatches(m, slot.getItem())) {
                  g.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, 1996488704);
               }
            }

            g.pose().popPose();
         }
      }
   }

   private void renderExclusionDebug(GuiGraphics g) {
      if (TeiConfig.HIGHLIGHT_EXCLUSION_AREAS.get()) {
         for (ItemListOverlay.Panel p : this.panels) {
            if (p.visible()) {
               ExclusionAreas.Rect b = p.bounds();
               g.fill(b.x(), b.y(), b.right(), b.bottom(), 1140850943);
            }
         }

         for (int i = 0; i < this.exclusions.size(); i++) {
            ExclusionAreas.Rect b = this.exclusions.get(i);
            g.fill(b.x(), b.y(), b.right(), b.bottom(), i == 0 ? 1140915968 : 1157562368);
         }
      }
   }

   @Nullable
   public ItemListOverlay.EffectPlacement mobEffects(Screen s) {
      if (s instanceof AbstractContainerScreen<?> acs) {
         return switch ((TeiConfig.EffectLocation)TeiConfig.EFFECT_LOCATION.get()) {
            case LEFT_COMPRESSED -> new ItemListOverlay.EffectPlacement(false, true, acs.leftPos - 2 - 32);
            case LEFT -> new ItemListOverlay.EffectPlacement(false, false, acs.leftPos - 2 - 120);
            case HIDDEN, TOP -> new ItemListOverlay.EffectPlacement(true, null, null);
            case RIGHT_COMPRESSED -> new ItemListOverlay.EffectPlacement(false, true, null);
            case RIGHT -> null;
         };
      } else {
         return null;
      }
   }

   private void renderTopEffects(GuiGraphics g, int mx, int my) {
      if (TeiConfig.EFFECT_LOCATION.get() == TeiConfig.EffectLocation.TOP && this.screen instanceof EffectRenderingInventoryScreen<?> inv) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            List<MobEffectInstance> effects = mc.player.getActiveEffects().stream().filter(ClientServices.CLIENT::shouldRenderEffect).sorted().toList();
            int size = effects.size();
            this.topHoveredEffect = null;
            if (size != 0) {
               boolean wide = size == 1;
               int y = inv.topPos - 34;
               if (inv instanceof CreativeModeInventoryScreen) {
                  y -= 50;
               }

               int xOff = wide ? 122 : (size > 5 ? (inv.imageWidth - 32) / (size - 1) : 34);
               int width = (size - 1) * xOff + (wide ? 120 : 32);
               int x = inv.leftPos + (inv.imageWidth - width) / 2;
               MobEffectInstance hoveredEffect = null;
               float tickRate = mc.level != null ? mc.level.tickRateManager().tickrate() : 20.0F;

               for (MobEffectInstance inst : effects) {
                  int ew = wide ? 120 : 32;
                  g.blitSprite(wide ? EFFECT_BG_LARGE : EFFECT_BG_SMALL, x, y, ew, 32);
                  TextureAtlasSprite sprite = mc.getMobEffectTextures().get(inst.getEffect());
                  g.blit(x + (wide ? 6 : 7), y + 7, 0, 18, 18, sprite);
                  if (wide) {
                     g.drawString(mc.font, effectName(inst), x + 28, y + 6, 16777215);
                     g.drawString(mc.font, MobEffectUtil.formatDuration(inst, 1.0F, tickRate), x + 28, y + 16, 8355711);
                  }

                  if (mx >= x && mx < x + ew && my >= y && my < y + 32) {
                     hoveredEffect = inst;
                  }

                  x += xOff;
               }

               this.topHoveredEffect = hoveredEffect;
               if (hoveredEffect != null) {
                  List<Component> lines = new ArrayList<>(List.of(effectName(hoveredEffect), MobEffectUtil.formatDuration(hoveredEffect, 1.0F, tickRate)));
                  if (size == 1) {
                     lines.clear();
                  }

                  lines.addAll(EffectIngredients.wrappedDescription(hoveredEffect.getEffect()));
                  if (!lines.isEmpty()) {
                     g.renderComponentTooltip(mc.font, lines, mx, Math.max(my, 16));
                  }
               }
            }
         }
      }
   }

   @Nullable
   public MobEffectInstance topHoveredEffect() {
      return TeiConfig.EFFECT_LOCATION.get() == TeiConfig.EffectLocation.TOP ? this.topHoveredEffect : null;
   }

   private static Component effectName(MobEffectInstance inst) {
      MutableComponent c = ((MobEffect)inst.getEffect().value()).getDisplayName().copy();
      int amp = inst.getAmplifier();
      if (amp >= 1 && amp <= 9) {
         c.append(CommonComponents.SPACE).append(Component.translatable("enchantment.level." + (amp + 1)));
      }

      return c;
   }

   @Nullable
   private ItemListOverlay.Space spaceAt(double mx, double my) {
      for (ItemListOverlay.Panel p : this.panels) {
         if (p.visible()) {
            for (ItemListOverlay.Space s : p.spaces) {
               if (s.containsArea(mx, my)) {
                  return s;
               }
            }
         }
      }

      return null;
   }

   @Nullable
   private ItemListOverlay.Hit hit(double mx, double my) {
      for (ItemListOverlay.Panel p : this.panels) {
         if (p.visible()) {
            for (ItemListOverlay.Space s : p.spaces) {
               if (s.containsArea(mx, my)) {
                  ItemListOverlay.Source src = s.source();
                  int idx;
                  if (s.scrolling()) {
                     int c = (int)((mx - (double)s.tx) / 18.0);
                     int row = (int)((my - (double)s.ty + p.scroll) / 18.0);
                     if (c < 0 || c >= s.tw) {
                        return null;
                     }

                     int cx = s.tx + c * 18;
                     if (this.cellExcluded(cx, (int)my)) {
                        return null;
                     }

                     idx = row * s.tw + c;
                  } else {
                     int off = s.rawOffset(mx, my);
                     if (off < 0) {
                        return null;
                     }

                     idx = s.startIndex() + off;
                  }

                  if (idx >= 0 && idx < src.size()) {
                     byte kind = src.kind(idx);
                     return new ItemListOverlay.Hit(s, idx, src.get(idx), kind, kind == 0 ? 1 : src.groupSize(idx));
                  }

                  return null;
               }
            }
         }
      }

      return null;
   }

   @Nullable
   public Favorites.Entry hovered(double mx, double my) {
      if (this.active && !this.hidden) {
         ItemListOverlay.Hit h = this.hit(mx, my);
         return h == null ? null : h.entry;
      } else {
         return null;
      }
   }

   public boolean isOverFavorites(double mx, double my) {
      return this.active && !this.hidden && this.favoritesSpaceAt(mx, my) != null;
   }

   private void click() {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   private boolean stackInteraction(ItemListOverlay.Hit h, Predicate<TeiBind> matches) {
      ItemStack stack = h.entry.stack();
      if (!stack.isEmpty() && !h.entry.display() && Favorites.actionOf(stack) == null) {
         if (Cheats.isCheatMode()) {
            int max = stack.getMaxStackSize();
            if (matches.test(TeiKeys.CHEAT_ONE_TO_INVENTORY)) {
               return Cheats.give(stack, 1, 0);
            }

            if (matches.test(TeiKeys.CHEAT_STACK_TO_INVENTORY)) {
               return Cheats.give(stack, max, 0);
            }

            if (matches.test(TeiKeys.CHEAT_ONE_TO_CURSOR)) {
               return Cheats.give(stack, 1, 1);
            }

            if (matches.test(TeiKeys.CHEAT_STACK_TO_CURSOR)) {
               return Cheats.give(stack, max, 1);
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private boolean overButton(double mx, double my, int x) {
      return mx >= (double)x && mx < (double)(x + 20) && my >= (double)this.treeY && my < (double)(this.treeY + 20);
   }

   public boolean mouseClicked(Screen screen, double mx, double my, int button) {
      if (!this.active) {
         return false;
      } else if (this.configButtonVisible() && this.overButton(mx, my, this.configX)) {
         this.click();
         if (Screen.hasShiftDown()) {
            toggleCheatMode();
         } else {
            Minecraft.getInstance().setScreen(new TeiConfigScreen(screen));
         }

         return true;
      } else if (this.treeButtonVisible() && this.overButton(mx, my, this.treeX)) {
         this.click();
         Minecraft.getInstance().setScreen(new RecipeTreeScreen(screen));
         return true;
      } else if (this.hidden) {
         if (TeiKeys.matchesMouse(TeiKeys.TOGGLE_VISIBILITY, button)) {
            this.hidden = false;
            return true;
         } else {
            return false;
         }
      } else {
         if (this.specialMenu != null) {
            int[] b = this.specialMenuBox();
            this.specialMenu = null;
            int row = (int)Math.floor((my - (double)b[1] - 2.0) / 11.0);
            if (mx >= (double)b[0] && mx < (double)(b[0] + b[2]) && row >= 0 && row < Favorites.SPECIAL_ACTIONS.size()) {
               Favorites.Entry e = new Favorites.Entry(Favorites.special(Favorites.SPECIAL_ACTIONS.get(row)), null);
               if (!Favorites.contains(e)) {
                  Favorites.toggle(e);
               }

               this.click();
            }

            // Any click closes the menu.
            return true;
         }

         if (this.completionBox != null && !this.completions.isEmpty()) {
            int[] b = this.completionBox;
            if (mx >= (double)b[0] && mx < (double)(b[0] + b[2]) && my >= (double)b[1] && my < (double)(b[1] + b[3])) {
               this.acceptCompletion((int)Math.floor((my - (double)b[1] - 2.0) / 11.0));
               return true;
            }
         }

         if (this.search != null && this.search.isVisible()) {
            if (this.search.isMouseOver(mx, my)) {
               if (button == 1) {
                  this.search.setValue("");
               }

               this.setSearchFocused(true);
               this.search.mouseClicked(mx, my, 0);
               if (button == 0) {
                  long now = System.currentTimeMillis();
                  if (now - this.lastSearchClick < 500L) {
                     this.highlight = !this.highlight;
                     this.lastSearchClick = 0L;
                  } else {
                     this.lastSearchClick = now;
                  }
               }

               return true;
            }

            this.setSearchFocused(false);
         }

         for (ItemListOverlay.Panel p : this.panels) {
            if (p.overHeaderLeft(mx, my)) {
               this.click();
               p.turnPage(-1);
               return true;
            }

            if (p.overHeaderRight(mx, my)) {
               this.click();
               p.turnPage(1);
               return true;
            }

            if (p.overCycle(mx, my)) {
               this.click();
               p.cycle(Screen.hasShiftDown() ? -1 : 1);
               return true;
            }

            if (p.overUnpinAll(mx, my) && button == 1) {
               this.click();
               this.specialMenu = new int[]{(int)mx, (int)my};
               return true;
            }

            if (p.overUnpinAll(mx, my)) {
               this.click();
               Favorites.clear();
               if (Screen.hasShiftDown()) {
                  PinnedRecipes.clear();
               }

               p.page = 0;
               return true;
            }

            if (p.overBar(mx, my)) {
               p.draggingBar = true;
               this.dragBar(p, my);
               return true;
            }
         }

         ItemStack carried = screen instanceof AbstractContainerScreen<?> acs ? acs.getMenu().getCarried() : ItemStack.EMPTY;
         ItemListOverlay.Space over = this.spaceAt(mx, my);
         if (!carried.isEmpty()
            && over != null
            && over.type() == TeiConfig.SidebarType.INDEX
            && Cheats.isCheatMode()
            && TeiKeys.matchesMouse(TeiKeys.DELETE_CURSOR_STACK, button)
            && Cheats.deleteCursor(screen)) {
            return true;
         } else if (!carried.isEmpty() && this.favoritesSpaceAt(mx, my) != null) {
            Favorites.Entry e = new Favorites.Entry(carried, null);
            if (!Favorites.contains(e)) {
               Favorites.toggle(e);
            }

            return true;
         } else {
            int[][] arrows = this.singleArrows();
            if (arrows != null && button == 0) {
               for (int k = 0; k < 2; k++) {
                  if (mx >= (double)arrows[k][0]
                     && mx < (double)(arrows[k][0] + SINGLE_ARROW)
                     && my >= (double)arrows[k][1]
                     && my < (double)(arrows[k][1] + SINGLE_ARROW)) {
                     favRecipeIndex = Math.floorMod(favRecipeIndex + (k == 0 ? -1 : 1), favRecipeCount);
                     this.favPages = null;
                     this.click();
                     return true;
                  }
               }
            }

            for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
               List<RecipeScreen.ButtonType> buttons = RecipeScreen.pinnedButtons(r.display());

               for (int i = 0; i < buttons.size(); i++) {
                  int[] p = pinButtonPos(r, i);
                  if (mx >= (double)p[0] && mx < (double)(p[0] + 12) && my >= (double)p[1] && my < (double)(p[1] + 12)) {
                     RecipeScreen.clickPinnedButton(buttons.get(i), r.display(), screen);
                     return true;
                  }
               }

               if (r.frame(mx, my)) {
                  double lx = (mx - (double)r.x()) / (double)r.scale();
                  double ly = (my - (double)r.y()) / (double)r.scale();
                  TeiSlot tagSlot = this.openHoverInfo != null ? this.openHoverInfo.slot() : null;
                  TagKey<Item> itemTag = tagSlot != null ? TagTooltip.find(tagSlot.stacks()) : null;
                  if (itemTag == null || button != 0 && button != 1 || (button == 0 ? !RecipeScreen.openTag(itemTag) : !RecipeScreen.openTagUses(itemTag))) {
                     if (this.openHover != null) {
                        openRecipes(this.openHover, button == 1);
                        this.click();
                        return true;
                     }

                     List<TeiFluidStack> fluids = r.display().fluidsAt((int)Math.floor(lx), (int)Math.floor(ly));
                     TagKey<Fluid> fluidTag = fluids == null ? null : TagTooltip.findFluid(fluids);
                     if (fluidTag == null || (button == 0 ? !RecipeScreen.openFluidTag(fluidTag) : !RecipeScreen.openFluidTagUses(fluidTag))) {
                        if (r.display().mouseClicked(lx, ly, button)) {
                           this.openDrag = r;
                           this.openDragX = mx;
                           this.openDragY = my;
                           return true;
                        }

                        if (button == 0) {
                           RecipeScreen.openPinned(r.entry().recipe(), r.entry().stack());
                           this.click();
                        }

                        return true;
                     }

                     this.click();
                     return true;
                  }

                  this.click();
                  return true;
               }
            }

            ItemListOverlay.Hit h = this.hit(mx, my);
            if (h == null) {
               if (!this.isOverSidebar(mx, my)) {
                  // A click in the screen itself: remembered as the ghost slot shift-clicks go to.
                  GhostDrop.noteClick(screen, mx, my);
               }

               return false;
            } else if (!carried.isEmpty()) {
               return true;
            } else if (this.stackInteraction(h, b -> TeiKeys.matchesMouse(b, button))) {
               return true;
            } else if (Favorites.actionOf(h.entry.stack()) != null) {
               // Time / weather / game mode entries only run (on release, so they can still be dragged).
               if (button == 0) {
                  this.pressSpace = h.space;
                  this.pressIndex = h.index;
                  this.pressEntry = h.entry;
                  this.pressX = mx;
                  this.pressY = my;
                  this.dragging = false;
               }

               return true;
            } else if (button == 0 && Screen.hasShiftDown() && !h.entry.display() && GhostDrop.quickMove(screen, h.entry.stack())) {
               this.click();
               return true;
            } else {
               Favorites.Entry e = h.entry;
               if (button == 0) {
                  this.pressSpace = h.space;
                  this.pressIndex = h.index;
                  this.pressEntry = e;
                  this.pressX = mx;
                  this.pressY = my;
                  this.dragging = false;
               } else if (TeiKeys.matchesMouse(TeiKeys.VIEW_USES, button)) {
                  openRecipes(e.stack(), true);
               } else if (TeiKeys.matchesMouse(TeiKeys.VIEW_RECIPES, button)) {
                  openRecipes(e.stack(), false);
               } else if (TeiKeys.matchesMouse(TeiKeys.FAVORITE, button)) {
                  Favorites.toggle(new Favorites.Entry(e.stack(), e.recipe()));
               }

               return true;
            }
         }
      }
   }

   public boolean mouseScrolled(double mx, double my, double delta) {
      if (this.active && !this.hidden && delta != 0.0) {
         for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
            if (r.frame(mx, my) && r.display().mouseScrolled((mx - (double)r.x()) / (double)r.scale(), (my - (double)r.y()) / (double)r.scale(), delta)) {
               return true;
            }
         }

         // One-at-a-time bookmarked recipes: the wheel over the recipe (arrows and counter included) switches it.
         int[][] arrows = this.singleArrows();
         if (arrows != null) {
            ItemListOverlay.OpenRecipe r = this.openRecipes.getFirst();
            if (mx >= (double)arrows[0][0] && mx < (double)(arrows[1][0] + SINGLE_ARROW) && my >= (double)(r.top() - 11) && my < (double)r.bottom()) {
               favRecipeIndex = Math.floorMod(favRecipeIndex + (delta > 0.0 ? -1 : 1), favRecipeCount);
               this.favPages = null;
               return true;
            }
         }

         for (ItemListOverlay.Panel p : this.panels) {
            if (p.visible() && p.bounds().contains((int)mx, (int)my)) {
               for (ExclusionAreas.Rect rx : this.exclusions.size() > 1 ? this.exclusions.subList(1, this.exclusions.size()) : List.<ExclusionAreas.Rect>of()) {
                  if (rx.contains((int)mx, (int)my)) {
                     return false;
                  }
               }

               if (p.scrolling() && TeiConfig.SMOOTH_SCROLLING.get()) {
                  // Smooth scrolling (JEI): a set number of pixels per wheel notch instead of whole rows.
                  p.scrollTarget = Math.max(0.0, Math.min((double)p.maxScroll(), p.scrollTarget - delta * (double)TeiConfig.SMOOTH_SCROLL_RATE.get()));
                  return true;
               }

               if (p.scrolling()) {
                  p.scroll(delta > 0.0 ? -((int)Math.max(1L, Math.round(Math.abs(delta)))) : (int)Math.max(1L, Math.round(Math.abs(delta))));
                  return true;
               }

               this.scrollAcc += delta;
               int sa = (int)this.scrollAcc;
               this.scrollAcc %= 1.0;
               if (sa == 0) {
                  sa = delta > 0.0 ? 1 : -1;
               }

               p.scroll(-sa);
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public String searchText() {
      return this.query;
   }

   public String debugLayout() {
      return this.screen == null
         ? "no screen"
         : "base="
            + baseBounds(this.screen)
            + " excl="
            + this.exclusions
            + " left="
            + (this.leftPanel.visible() ? this.leftPanel.bounds() : null)
            + " right="
            + (this.rightPanel.visible() ? this.rightPanel.bounds() : null);
   }

   public void setSearchText(String text) {
      if (this.search != null) {
         this.search.setValue(text);
      } else {
         this.setQuery(text);
      }
   }

   public boolean searchFocused() {
      return this.active && !this.hidden && this.search != null && this.search.isFocused();
   }

   private void setSearchFocused(boolean focused) {
      if (this.search != null && this.search.isFocused() != focused) {
         if (!focused) {
            this.searchHistoryIndex = 0;
            String cur = this.search.getValue();
            if (!cur.isBlank()) {
               this.searchHistory.remove(cur);
               this.searchHistory.addFirst(cur);

               while (this.searchHistory.size() > 36) {
                  this.searchHistory.removeLast();
               }
            }
         }

         this.search.setFocused(focused);
         this.updateSearchSidebar();
      }
   }

   private static double[] mouse() {
      Minecraft mc = Minecraft.getInstance();
      double mx = mc.mouseHandler.xpos() * (double)mc.getWindow().getGuiScaledWidth() / (double)mc.getWindow().getScreenWidth();
      double my = mc.mouseHandler.ypos() * (double)mc.getWindow().getGuiScaledHeight() / (double)mc.getWindow().getScreenHeight();
      return new double[]{mx, my};
   }

   public boolean keyPressed(int key, int scan, int mods) {
      if (!this.active) {
         return false;
      } else if (TeiKeys.matches(TeiKeys.TOGGLE_OVERLAY, key, scan) && !this.searchFocused()) {
         this.hidden = !this.hidden;
         return true;
      } else if (this.hidden || this.search == null) {
         return false;
      } else if (this.search.isFocused()) {
         if (!this.completions.isEmpty()) {
            if (key == 258) {
               this.acceptCompletion(this.completionSel);
               return true;
            } else if (key == 265 || key == 264) {
               this.completionSel = Math.floorMod(this.completionSel + (key == 265 ? -1 : 1), this.completions.size());
               return true;
            } else if (key == 256) {
               // Escape closes the popup first; the next one leaves the search box.
               this.completionDismissed = this.completionFor;
               this.completions = List.of();
               return true;
            }
         }

         if (TeiKeys.matches(TeiKeys.CLEAR_SEARCH, key, scan)) {
            this.search.setValue("");
            return true;
         } else if (key == 256 || key == 257 || key == 335 || TeiKeys.matches(TeiKeys.FOCUS_SEARCH, key, scan)) {
            this.setSearchFocused(false);
            return true;
         } else if (key != 265 && key != 264) {
            this.search.keyPressed(key, scan, mods);
            return true;
         } else {
            int offset = key == 265 ? 1 : -1;
            List<String> hist = new ArrayList<>(this.searchHistory);
            hist.addFirst(this.search.getValue());
            int next = this.searchHistoryIndex + offset;
            if (next >= 0 && next < hist.size()) {
               if (this.searchHistoryIndex == 0) {
                  this.pendingHistoryText = this.search.getValue();
               }

               this.searchHistoryIndex = next;
               this.search.setValue(next == 0 ? this.pendingHistoryText : this.searchHistory.get(next - 1));
            }

            return true;
         }
      } else if (TeiKeys.matches(TeiKeys.FOCUS_SEARCH, key, scan) && this.search.isVisible()) {
         this.setSearchFocused(true);
         return true;
      } else if (TeiKeys.matches(TeiKeys.CLEAR_SEARCH, key, scan) && !this.query.isEmpty()) {
         this.search.setValue("");
         return true;
      } else if (TeiKeys.matches(TeiKeys.TOGGLE_CHEAT_MODE, key, scan)) {
         toggleCheatMode();
         return true;
      } else if (TeiKeys.matches(TeiKeys.NEXT_PAGE, key, scan) && this.pageKey(1)) {
         return true;
      } else if (TeiKeys.matches(TeiKeys.PREVIOUS_PAGE, key, scan) && this.pageKey(-1)) {
         return true;
      } else {
         double[] m = mouse();
         if (Cheats.isCheatMode() && TeiKeys.matches(TeiKeys.DELETE_CURSOR_STACK, key, scan)) {
            ItemListOverlay.Space over = this.spaceAt(m[0], m[1]);
            if (over != null && over.type() == TeiConfig.SidebarType.INDEX && Cheats.deleteCursor(this.screen)) {
               return true;
            }
         }

         ItemListOverlay.Hit h = this.hit(m[0], m[1]);
         if (TeiKeys.matches(TeiKeys.SHARE_TO_CHAT, key, scan)) {
            ItemStack shared = h != null ? h.entry.stack() : this.openHover;
            if (shared == null && this.screen instanceof AbstractContainerScreen<?> acs && acs.hoveredSlot != null && acs.hoveredSlot.hasItem()) {
               shared = acs.hoveredSlot.getItem();
            }

            if (shared != null && !shared.isEmpty() && Favorites.actionOf(shared) == null) {
               shareToChat(shared);
               return true;
            }
         }

         if (h != null && !h.entry.display() && Favorites.actionOf(h.entry.stack()) == null && Cheats.isCheatMode() && TeiConfig.CHEAT_TO_HOTBAR.get()) {
            // Cheat to hotbar (JEI): a hotbar number key over a stack puts a full stack of it in that slot.
            KeyMapping[] hotbar = Minecraft.getInstance().options.keyHotbarSlots;

            for (int i = 0; i < hotbar.length; i++) {
               if (hotbar[i].matches(key, scan)) {
                  ItemStack st = h.entry.stack();
                  return Cheats.giveToHotbar(st, st.getMaxStackSize(), i);
               }
            }
         }

         return h != null && this.stackInteraction(h, b -> TeiKeys.matches(b, key, scan));
      }
   }

   /**
    * Share to chat (JEI): opens chat with the stack's name in brackets. Vanilla chat only carries plain text, so other
    * players see the name, not a hoverable item.
    */
   private static void shareToChat(ItemStack stack) {
      String name = ModIngredientStacks.hoverName(stack).getString();
      Minecraft mc = Minecraft.getInstance();
      mc.setScreen(new ChatScreen("[" + name + "] "));
   }

   public boolean charTyped(char c, int mods) {
      if (!this.searchFocused()) {
         return false;
      } else {
         this.search.charTyped(c, mods);
         return true;
      }
   }

   public boolean isOverSidebar(double mx, double my) {
      if (this.active && !this.hidden) {
         for (ItemListOverlay.Panel p : this.panels) {
            if (p.visible() && p.bounds().contains((int)mx, (int)my)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static boolean isHiddenStack(ItemStack stack) {
      return HiddenStacks.isHidden(stack) || HiddenStacks.isDisabled(stack);
   }

   private static boolean same(Object a, Object b) {
      return Objects.equals(a, b);
   }

   public static record EffectPlacement(boolean hidden, @Nullable Boolean compact, @Nullable Integer horizontalOffset) {
   }

   private static record FavoritePage(List<ItemListOverlay.OpenRecipe> recipes, int rowShift, int itemStart) {
   }

   private static record Hit(ItemListOverlay.Space space, int index, Favorites.Entry entry, byte kind, int groupSize) {
   }

   private final class IndexView implements ItemListOverlay.Source {
      final int[] items;
      final byte[] kinds;
      final int[] sizes;
      final Object[] groups;
      private List<ItemStack> entriesFor;
      private Favorites.Entry[] entries;

      IndexView(int[] items, byte[] kinds, int[] sizes, Object[] groups) {
         this.items = items;
         this.kinds = kinds;
         this.sizes = sizes;
         this.groups = groups;
      }

      @Override
      public int size() {
         return this.items.length;
      }

      @Override
      public Favorites.Entry get(int i) {
         List<ItemStack> list = IndexManager.get().itemList();
         if (list != this.entriesFor || this.entries == null) {
            this.entriesFor = list;
            this.entries = new Favorites.Entry[this.items.length];
         }

         Favorites.Entry e = this.entries[i];
         if (e == null) {
            this.entries[i] = e = new Favorites.Entry(list.get(this.items[i]), null);
         }

         return e;
      }

      @Override
      public byte kind(int i) {
         return this.kinds[i];
      }

      @Override
      public int groupSize(int i) {
         return this.sizes[i];
      }

      @Override
      public Object group(int i) {
         return this.groups[i];
      }
   }

   private static record OpenRecipe(Favorites.Entry entry, TeiDisplay display, int x, int y, float scale) {
      boolean frame(double mx, double my) {
         return mx >= (double)this.left() && mx < (double)this.right() && my >= (double)this.top() && my < (double)this.bottom();
      }

      int left() {
         return this.x + (int)Math.floor((double)((float)(this.display.bounds()[0] - 4) * this.scale));
      }

      int top() {
         return this.y + (int)Math.floor((double)((float)(this.display.bounds()[1] - 4) * this.scale));
      }

      int right() {
         int[] b = this.display.bounds();
         return this.x + (int)Math.ceil((double)((float)(b[0] + b[2] + 4) * this.scale));
      }

      int bottom() {
         int[] b = this.display.bounds();
         return this.y + (int)Math.ceil((double)((float)(b[1] + b[3] + 4) * this.scale));
      }
   }

   private final class Panel {
      final TeiConfig.SidebarSide side;
      final TeiConfig.Sidebar cfg;
      int sidebarPage;
      int page;
      double scroll;
      double scrollTarget;
      @Nullable
      ItemListOverlay.Space space;
      List<ItemListOverlay.Space> spaces = List.of();
      boolean header = true;
      TeiConfig.SidebarTheme theme = TeiConfig.SidebarTheme.TRANSPARENT;
      boolean draggingBar;
      private String pagesFor;
      private boolean pagesFavorites;
      private List<TeiConfig.SidebarType> pagesCache = List.of();

      Panel(TeiConfig.SidebarSide side, TeiConfig.Sidebar cfg) {
         this.side = side;
         this.cfg = cfg;
      }

      List<TeiConfig.SidebarType> pages() {
         String raw = this.cfg.pages.get();
         boolean fav = TeiConfig.SHOW_FAVORITES.get();
         if (raw.equals(this.pagesFor) && fav == this.pagesFavorites) {
            return this.pagesCache;
         } else {
            this.pagesFor = raw;
            this.pagesFavorites = fav;
            List<TeiConfig.SidebarType> out = new ArrayList<>();

            for (TeiConfig.SidebarType t : this.cfg.pageTypes()) {
               if (t != TeiConfig.SidebarType.NONE
                  && t != TeiConfig.SidebarType.CHESS
                  && (t != TeiConfig.SidebarType.FAVORITES || TeiConfig.SHOW_FAVORITES.get())) {
                  out.add(t);
               }
            }

            this.pagesCache = List.copyOf(out);
            return this.pagesCache;
         }
      }

      TeiConfig.SidebarType type() {
         List<TeiConfig.SidebarType> p = this.pages();
         return p.isEmpty() ? TeiConfig.SidebarType.NONE : p.get(Math.floorMod(this.sidebarPage, p.size()));
      }

      boolean supports(TeiConfig.SidebarType t) {
         return this.pages().contains(t);
      }

      void setType(TeiConfig.SidebarType t) {
         List<TeiConfig.SidebarType> p = this.pages();
         int i = p.indexOf(t);
         if (i >= 0 && Math.floorMod(this.sidebarPage, p.size()) != i) {
            this.sidebarPage = i;
            this.page = 0;
            this.scroll = this.scrollTarget = 0.0;
         }
      }

      void cycle(int amount) {
         int n = this.pages().size();
         if (n != 0) {
            this.sidebarPage = Math.floorMod(this.sidebarPage + amount, n);
            this.page = 0;
            this.scroll = this.scrollTarget = 0.0;
         }
      }

      boolean isSearch() {
         return this.side == TeiConfig.SEARCH_SIDEBAR.get();
      }

      boolean visible() {
         return ItemListOverlay.this.active
            && !ItemListOverlay.this.hidden
            && this.space != null
            && this.space.pageSize > 0
            && this.type() != TeiConfig.SidebarType.NONE;
      }

      boolean scrolling() {
         if (!TeiConfig.ITEM_LIST_SCROLLING.get()) {
            return false;
         } else {
            TeiConfig.SidebarType t = this.type();
            return t == TeiConfig.SidebarType.INDEX
               || t == TeiConfig.SidebarType.CRAFTABLES
               || t == TeiConfig.SidebarType.LOOKUP_HISTORY
               || t == TeiConfig.SidebarType.CRAFT_HISTORY;
         }
      }

      ExclusionAreas.Rect bounds() {
         if (this.space != null && !this.spaces.isEmpty()) {
            int hp = this.theme == TeiConfig.SidebarTheme.VANILLA ? 9 : 0;
            int headerOffset = this.header ? 18 : 0;
            ItemListOverlay.Space end = this.spaces.get(this.spaces.size() - 1);
            return new ExclusionAreas.Rect(
               this.space.tx - hp, this.space.ty - hp - headerOffset, this.space.tw * 18 + hp * 2, end.ty - this.space.ty + end.th * 18 + hp * 2 + headerOffset
            );
         } else {
            return new ExclusionAreas.Rect(0, 0, 0, 0);
         }
      }

      int size() {
         return this.space == null ? 0 : this.space.source().size();
      }

      int totalPages() {
         if (this.space == null || this.space.pageSize <= 0) {
            return 1;
         } else if (this.scrolling()) {
            int rows = this.rows();
            return Math.max(1, (rows - 1) / Math.max(1, this.space.th) + 1);
         } else {
            return this.type() == TeiConfig.SidebarType.FAVORITES && ItemListOverlay.this.screen != null
               ? Math.max(1, ItemListOverlay.this.favoritePages(this).size())
               : Math.max(1, (this.size() - 1) / this.space.pageSize + 1);
         }
      }

      int rows() {
         return this.space != null && this.space.tw > 0 ? (this.size() + this.space.tw - 1) / this.space.tw : 0;
      }

      int maxScroll() {
         return this.space == null ? 0 : Math.max(0, this.rows() * 18 - this.space.th * 18);
      }

      int currentPage() {
         return this.scrolling() && this.space != null ? (int)Math.round(this.scrollTarget / (double)Math.max(1, this.space.th * 18)) : this.page;
      }

      void scroll(int delta) {
         if (this.space != null && this.space.pageSize != 0) {
            if (this.scrolling()) {
               this.scrollTarget = Math.max(0.0, Math.min((double)this.maxScroll(), this.scrollTarget + (double)(delta * 18)));
            } else {
               int total = this.totalPages();
               if (total > 1) {
                  this.page = Math.floorMod(this.page + delta, total);
               }
            }
         }
      }

      void turnPage(int delta) {
         if (this.scrolling() && this.space != null) {
            this.scrollTarget = Math.max(0.0, Math.min((double)this.maxScroll(), this.scrollTarget + (double)(delta * this.space.th * 18)));
            if (delta > 0 && this.scrollTarget == this.scroll && this.scroll >= (double)this.maxScroll()) {
               this.scrollTarget = 0.0;
            }
         } else {
            this.page += delta;
         }
      }

      boolean headerShown() {
         return this.header && this.visible();
      }

      boolean overHeaderLeft(double mx, double my) {
         return this.headerShown()
            && mx >= (double)this.space.tx
            && mx < (double)(this.space.tx + 16)
            && my >= (double)(this.space.ty - 18)
            && my < (double)(this.space.ty - 2);
      }

      boolean overHeaderRight(double mx, double my) {
         return this.headerShown()
            && mx >= (double)(this.space.tx + this.space.tw * 18 - 16)
            && mx < (double)(this.space.tx + this.space.tw * 18)
            && my >= (double)(this.space.ty - 18)
            && my < (double)(this.space.ty - 2);
      }

      boolean overCycle(double mx, double my) {
         return this.headerShown()
            && this.space.tw > 2
            && mx >= (double)(this.space.tx + 18)
            && mx < (double)(this.space.tx + 34)
            && my >= (double)(this.space.ty - 19)
            && my < (double)(this.space.ty - 3);
      }

      boolean overUnpinAll(double mx, double my) {
         return this.headerShown()
            && this.type() == TeiConfig.SidebarType.FAVORITES
            && this.space.tw > 3
            && mx >= (double)(this.space.tx + 36)
            && mx < (double)(this.space.tx + 52)
            && my >= (double)(this.space.ty - 19)
            && my < (double)(this.space.ty - 3);
      }

      int barX() {
         if (this.space == null) {
            return 0;
         } else {
            return this.side == TeiConfig.SidebarSide.LEFT ? this.space.tx - 3 : this.space.tx + this.space.tw * 18 + 1;
         }
      }

      boolean overBar(double mx, double my) {
         return this.visible()
            && this.scrolling()
            && this.maxScroll() > 0
            && mx >= (double)(this.barX() - 1)
            && mx < (double)(this.barX() + 3)
            && my >= (double)this.space.ty
            && my < (double)(this.space.ty + this.space.th * 18);
      }
   }

   private interface Source {
      int size();

      Favorites.Entry get(int var1);

      default byte kind(int i) {
         return 0;
      }

      default int groupSize(int i) {
         return 1;
      }

      @Nullable
      default Object group(int i) {
         return null;
      }
   }

   private final class Space {
      final ItemListOverlay.Panel panel;
      final int tx;
      final int ty;
      final int tw;
      final int th;
      final boolean rtl;
      final boolean main;
      final int[] widths;
      final int pageSize;
      final TeiConfig.SidebarType fixedType;
      int rowShift = 0;
      int itemStart = -1;

      Space(
         ItemListOverlay.Panel panel,
         int tx,
         int ty,
         int tw,
         int th,
         boolean rtl,
         List<ExclusionAreas.Rect> exclusion,
         boolean main,
         TeiConfig.SidebarType fixedType
      ) {
         this.panel = panel;
         this.tx = tx;
         this.ty = ty;
         this.tw = tw;
         this.th = th;
         this.rtl = rtl;
         this.main = main;
         this.fixedType = fixedType;
         this.widths = new int[Math.max(0, th)];
         int size = 0;

         for (int y = 0; y < th; y++) {
            int width = 0;
            int cy = ty + y * 18;

            label42:
            for (int x = 0; x < tw; x++) {
               int cx = tx + (rtl ? tw - 1 - x : x) * 18;
               int rx = cx + 18 - 1;
               int ry = cy + 18 - 1;

               for (ExclusionAreas.Rect r : exclusion) {
                  if (r.contains(cx, cy) || r.contains(rx, cy) || r.contains(cx, ry) || r.contains(rx, ry)) {
                     break label42;
                  }
               }

               width++;
            }

            this.widths[y] = width;
            size += width;
         }

         this.pageSize = size;
      }

      TeiConfig.SidebarType type() {
         return this.main ? this.panel.type() : this.fixedType;
      }

      boolean scrolling() {
         return this.main && this.panel.scrolling();
      }

      int getX(int x, int y) {
         return this.tx + (this.rtl ? x + this.tw - this.widths[y] : x) * 18;
      }

      int getY(int y) {
         return this.ty + y * 18;
      }

      int shiftOffset() {
         int off = 0;

         for (int i = 0; i < Math.min(this.rowShift, this.th); i++) {
            off += this.widths[i];
         }

         return off;
      }

      int capacity() {
         return this.pageSize - this.shiftOffset();
      }

      boolean containsArea(double mx, double my) {
         return mx >= (double)this.tx && mx < (double)(this.tx + this.tw * 18) && my >= (double)this.ty && my < (double)(this.ty + this.th * 18);
      }

      int rawOffset(double mx, double my) {
         if (!(mx < (double)this.tx) && !(my < (double)this.ty)) {
            int x = (int)((mx - (double)this.tx) / 18.0);
            int y = (int)((my - (double)this.ty) / 18.0);
            if (x >= 0 && y >= 0 && x < this.tw && y < this.th && y >= this.rowShift) {
               int off = 0;

               for (int i = this.rowShift; i < y; i++) {
                  off += this.widths[i];
               }

               if (this.rtl) {
                  int to = this.tw - this.widths[y];
                  return x >= to ? off + x - to : -1;
               } else {
                  return x < this.widths[y] ? off + x : -1;
               }
            } else {
               return -1;
            }
         } else {
            return -1;
         }
      }

      int rawX(int off) {
         int t = 0;
         int y = this.rowShift;

         while (y < this.th && t + this.widths[y] <= off) {
            t += this.widths[y++];
         }

         return this.getX(off - t, Math.min(y, this.th - 1));
      }

      int rawY(int off) {
         int t = 0;
         int y = this.rowShift;

         while (y < this.th && t + this.widths[y] <= off) {
            t += this.widths[y++];
         }

         return this.getY(y);
      }

      int closestEdge(double mx, double my) {
         if (my < (double)(this.ty + this.rowShift * 18)) {
            return 0;
         } else if (my >= (double)(this.ty + this.th * 18)) {
            return this.capacity();
         } else {
            int x = (int)Math.floor((mx - (double)this.tx) / 18.0);
            int y = (int)((my - (double)this.ty) / 18.0);
            int off = 0;

            for (int i = this.rowShift; i < y; i++) {
               off += this.widths[i];
            }

            if (x < 0) {
               return off;
            } else if (x >= this.widths[y]) {
               return off + this.widths[y];
            } else {
               double fx = (mx - (double)this.tx) / 18.0 - (double)x;
               return off + x + (fx >= 0.5 ? 1 : 0);
            }
         }
      }

      int startIndex() {
         if (this.main && !this.scrolling()) {
            return this.itemStart >= 0 ? this.itemStart : this.panel.page * this.pageSize;
         } else {
            return 0;
         }
      }

      ItemListOverlay.Source source() {
         return ItemListOverlay.this.sourceFor(this.type(), this.main && this.panel.isSearch());
      }
   }

   private static record StackKey(ItemStack stack) {
      @Override
      public boolean equals(Object o) {
         if (o instanceof ItemListOverlay.StackKey k && dev.lorp.tei.core.StackIdentity.same(this.stack, k.stack)) {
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
