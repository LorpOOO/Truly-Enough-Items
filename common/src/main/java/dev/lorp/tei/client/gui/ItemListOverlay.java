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

@SuppressWarnings({
   "BooleanMethodIsAlwaysInverted", "DataFlowIssue", "DuplicateExpressions", "IfStatementWithIdenticalBranches",
   "MathClampMigration", "rawtypes", "unchecked"
})
public final class ItemListOverlay {
   public static final ItemListOverlay INSTANCE = new ItemListOverlay();
   private static final ResourceLocation EFFECT_BG_LARGE = ResourceLocation.withDefaultNamespace("container/inventory/effect_background_large");
   private static final ResourceLocation EFFECT_BG_SMALL = ResourceLocation.withDefaultNamespace("container/inventory/effect_background_small");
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
   private long unpinAllArmedAt;
   @Nullable
   private Favorites.Folder unpinFolder;
   private long unpinFolderArmedAt;
   private boolean unpinKeyReleased;
   @Nullable
   private List<FormattedCharSequence> statusLines;
   private int statusWidth;
   private String statusKey = "";
   private final List<String> searchHistory = new ArrayList<>();
   private int searchHistoryIndex;
   private final int configX = 2;
   private final int treeX = 24;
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
   private static final Set<Favorites.Entry> UNLOCKED = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
   @Nullable
   private static Favorites.Entry lastUnlocked;
   @Nullable
   private FolderEditor editor;
   private final List<Favorites.Entry> selection = new ArrayList<>();
   private final Set<ItemStack> selectedStacks = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
   @Nullable
   private ItemListOverlay.Panel selectPanel;
   private boolean selectFavorites;
   private boolean selecting;
   private boolean selectMoved;
   private double selectX;
   private double selectY;
   private double selectToX;
   private double selectToY;
   @Nullable
   private ItemStack openHover;
   @Nullable
   private List<ItemListOverlay.FavoritePage> favPages;
   @Nullable
   private ItemListOverlay.Panel favPagesPanel;
   private long favPagesFrame = -1L;
   private static final long FAVORITE_LAYOUT_MILLIS = 200L;
   @Nullable
   private ItemListOverlay.FavoriteLayout favPagesFor;
   private long favPagesUntil;
   private final Map<TeiDisplay, List<RecipeScreen.ButtonType>> frameButtons = new IdentityHashMap<>();
   private long frameButtonsAt = -1L;
   @Nullable
   private DisplayRenderer.Hover openHoverInfo;
   @Nullable
   private List<Component> openButtonTip;
   @Nullable
   private ItemListOverlay.OpenRecipe openDrag;
   private double openDragX;
   private double openDragY;
   private final ItemBatch batch = new ItemBatch();
   private ItemStack[] ovStacks = new ItemStack[256];
   private int[] ovPos = new int[512];
   private int[] ovFlags = new int[256];
   private Favorites.Entry[] ovEntries = new Favorites.Entry[256];
   private int ovCount;
   private boolean noResults;
   @Nullable
   private MobEffectInstance topHoveredEffect;
   private double scrollAcc;
   private List<SearchIndex.Completion> completions = List.of();
   private int completionSel;
   private int completionScroll;
   private int completionStart;
   private int completionEnd;
   @Nullable
   private String completionFor;
   @Nullable
   private String completionDismissed;
   private int[] completionBox;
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
      if (screen instanceof AbstractContainerScreen && dev.lorp.tei.compat.vectorlib.VectorLibScreens.hidesItemList(screen)) {
         // A canvas screen (shop, lobby) that asked item lists to stay away: no drawing, no clicks, no keys.
         return false;
      }

      return screen instanceof AbstractContainerScreen || screen instanceof RecipeScreen;
   }

   @Nullable
   private static ExclusionAreas.Rect baseBounds(Screen screen) {
      ExclusionAreas.Rect provided = ExclusionAreas.screenBounds(screen);
      if (provided != null) {
         return provided;
      } else {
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
               } catch (Throwable ignored) {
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

   private static boolean sensibleContainer(Screen screen) {
      return screen instanceof AbstractContainerScreen<?> s
         && s.imageWidth > 0
         && s.imageHeight > 0
         && s.imageWidth < screen.width - 40
         && s.leftPos >= 0
         && s.leftPos + s.imageWidth <= screen.width;
   }

   public void forgetIndex() {
      this.baseFor = null;
      this.groupsFor = null;
      this.groupsVersion = -1;
      this.searchedIndex = null;
      this.searchMatches = null;
      this.searchedFor = null;
      this.matcherIndex = null;
      this.matcherFor = null;
      this.matcher = s -> true;
      this.viewCache.clear();
      this.viewCacheVisible = null;
      this.frameButtons.clear();
      this.frameButtonsAt = -1L;
      this.showCraftStack = null;
      this.showCraftRecipe = null;
      this.showCraftIndex = null;
      this.favPages = null;
      this.favPagesFor = null;
   }

   public void reset() {
      this.closeEditor();
      this.unpinFolder = null;
      this.selectPanel = null;
      this.lastTooltip = null;
      this.favPages = null;
      this.favPagesFor = null;
      this.favPagesPanel = null;
      UNLOCKED.clear();
      lastUnlocked = null;
      favChildFolders = new IdentityHashMap<>();
      favFolderParents = new IdentityHashMap<>();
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
      this.clearSelection();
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
      this.showCraftStack = null;
      this.showCraftRecipe = null;
      this.showCraftIndex = null;

      for (ItemListOverlay.Panel p : this.panels) {
         p.space = null;
         p.spaces = List.of();
      }
   }

   public void init(Screen screen) {
      if (this.screen != screen) {
         this.closeEditor();
      }

      this.screen = screen;
      this.active = false;
      this.clearSelection();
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
            sp.resetPage();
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
               } catch (Throwable ignored) {
               }
            }
         }

         for (IGlobalGuiHandler g : CatalogHandlers.global) {
            try {
               for (Rect2i rx : g.getGuiExtraAreas()) {
                  addValid(list, ExclusionAreas.of(rx));
               }
            } catch (Throwable ignored) {
            }
         }
      } catch (Throwable ignored) {
      }
   }

   private static final String PACKAGE_PORT_SCREEN = "com.simibubi.create.content.logistics.packagePort.PackagePortScreen";

   // Create's frogport/postbox screen reports its 4x item model as 70x60 starting 50 px above the bottom of the background,
   // but draws the model from 56 px above it, so the model's top edge pokes out above the area. Cover that strip too.
   private static void packagePortModel(Screen screen, List<ExclusionAreas.Rect> list) {
      if (!screen.getClass().getName().equals(PACKAGE_PORT_SCREEN)) {
         return;
      }

      for (int i = list.size() - 1; i >= 0; i--) {
         ExclusionAreas.Rect r = list.get(i);
         if (r.w() == 70 && r.h() == 60) {
            list.add(new ExclusionAreas.Rect(r.x(), r.y() - 10, r.w(), 10));
            return;
         }
      }
   }

   private static void addValid(List<ExclusionAreas.Rect> list, ExclusionAreas.Rect r) {
      if (!r.empty() && r.right() > r.x() && r.bottom() > r.y()) {
         list.add(r);
      }
   }

   private void builtinExclusions(List<ExclusionAreas.Rect> list) {
      this.jeiExclusions(list);
      packagePortModel(this.screen, list);
      if (!sensibleContainer(this.screen)) {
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
      int n = 5 + sidebars.size() * 7;
      if (this.layoutConfigScratch.length != n) {
         this.layoutConfigScratch = new Object[n];
      }

      Object[] c = this.layoutConfigScratch;
      int k = 0;
      c[k++] = TeiConfig.SEARCH_SIDEBAR.get();
      c[k++] = TeiConfig.CENTER_SEARCH_BAR.get();
      c[k++] = TeiConfig.SEARCH_BAR_POSITION.get();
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

   private TeiConfig.SidebarSide searchSide = TeiConfig.SidebarSide.RIGHT;

   public void refreshSearch() {
      this.searchMatches = null;
      this.searchedIndex = null;
      this.matcherFor = null;
      this.matcherIndex = null;
      this.highlightCache.clear();
      this.filteredCache.clear();
   }

   private void relayout() {
      this.searchSide = TeiConfig.searchSide();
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
               this.layoutConfig = this.layoutConfigScratch.clone();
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
                  TeiConfig.SearchBarPosition at = TeiConfig.searchBarPosition();
                  int sx = (w - 160) / 2;
                  int sy = at.top() ? 3 : h - 21;
                  int sw = 160;
                  if (!at.left() && !at.right() && this.centeredSearchBlocked(excl, base, sx, sy, sw, w, h)) {
                     // The screen's window (or an area a mod keeps free) reaches the centered bar's place, as in tall
                     // terminals and chests: put the bar under the item list on its side for this screen only.
                     if (this.searchSide == TeiConfig.SidebarSide.LEFT) {
                        at = at.top() ? TeiConfig.SearchBarPosition.TOP_LEFT : TeiConfig.SearchBarPosition.BOTTOM_LEFT;
                     } else if (this.searchSide == TeiConfig.SidebarSide.RIGHT) {
                        at = at.top() ? TeiConfig.SearchBarPosition.TOP_RIGHT : TeiConfig.SearchBarPosition.BOTTOM_RIGHT;
                     }
                  }

                  if (at.left() || at.right()) {
                     ItemListOverlay.Space side = (at.left() ? this.leftPanel : this.rightPanel).space;
                     if (side != null && side.pageSize > 0 && side.tw >= 4) {
                        sx = side.tx;
                        sw = side.tw * 18;
                     } else {
                        sw = Math.max(60, Math.min(160, (at.left() ? left : w - right) - 6));
                        sx = at.left() ? 3 : w - 3 - sw;
                     }

                     if (at == TeiConfig.SearchBarPosition.BOTTOM_LEFT) {
                        sy = h - 42;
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

   /** True when the centered search bar at (sx, sy) would cover the screen's window or an area a mod keeps free. */
   private boolean centeredSearchBlocked(List<ExclusionAreas.Rect> excl, ExclusionAreas.Rect base, int sx, int sy, int sw, int w, int h) {
      ExclusionAreas.Rect bar = new ExclusionAreas.Rect(sx, sy, sw, 18);
      if (overlaps(bar, base)) {
         return true;
      }

      ExclusionAreas.Rect own = this.search.isVisible()
         ? new ExclusionAreas.Rect(this.search.getX() - 1, this.search.getY() - 1, this.search.getWidth() + 2, this.search.getHeight() + 2)
         : null;

      for (ExclusionAreas.Rect r : excl) {
         // Skip the bar's own place and TEI's bottom-left button strip: both are TEI's, not the screen's. Skip areas as
         // wide as the screen too: a page's edge bar (e.g. Inventory_LD's dark top and bottom bars), not a window, and
         // the bar has always sat on those.
         boolean strip = r.x() == 0 && r.y() == h - 22 && r.h() == 22;
         boolean edgeBar = r.x() <= 0 && r.right() >= w;
         if (!r.equals(own) && !strip && !edgeBar && overlaps(bar, r)) {
            return true;
         }
      }

      return false;
   }

   private static boolean overlaps(ExclusionAreas.Rect a, ExclusionAreas.Rect b) {
      return a.x() < b.right() && b.x() < a.right() && a.y() < b.bottom() && b.y() < a.bottom();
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
         case CENTER -> cx - idealWidth / 2;
         case RIGHT -> bounds.right() - idealWidth;
      };

      int idealY = switch (cfg.vertical()) {
         case TOP -> bounds.y();
         case CENTER -> cy - idealHeight / 2;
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
      Object key = List.of(TeiConfig.INDEX_SOURCE.get(), TeiConfig.ITEM_LIST_SORT.get(), TeiConfig.ITEM_LIST_SORT_DESCENDING.get(), TeiConfig.SHOW_MOBS.get());
      if (index == this.baseFor && key.equals(this.baseKey)) {
         return this.base;
      } else {
         this.baseFor = index;
         this.baseKey = key;
         List<ItemStack> items = index.itemList();
         List<Integer> order = new ArrayList<>();
         switch (TeiConfig.INDEX_SOURCE.get()) {
            case CREATIVE:
               Set<ItemListOverlay.StackKey> creative = new HashSet<>();

               try {
                  for (ItemStack s : CreativeModeTabs.searchTab().getDisplayItems()) {
                     creative.add(new ItemListOverlay.StackKey(s));
                  }
               } catch (Throwable ignored) {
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
         switch (TeiConfig.ITEM_LIST_SORT.get()) {
            case NAME:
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

               order.sort(java.util.Comparator.comparing(i -> modKeys[i]));
               break;
            case ID:
               String[] idKeys = new String[items.size()];

               for (int ixxx : order) {
                  if (idKeys[ixxx] == null) {
                     idKeys[ixxx] = BuiltInRegistries.ITEM.getKey(items.get(ixxx).getItem()).toString();
                  }
               }

               order.sort(java.util.Comparator.comparing(i -> idKeys[i]));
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
            if (tail instanceof BucketItem bucket) {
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
         boolean mobs = TeiConfig.SHOW_MOBS.get();

         for (int i : b) {
            ItemStack s = items.get(i);
            if (!HiddenStacks.isDisabled(s)
               && (mobs || !dev.lorp.tei.client.MobIngredients.isMob(s))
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
                     } catch (Throwable ignored) {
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

      return (switch (type) {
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
      this.clearSelection();
      this.pressEntry = entry;
      this.pressSpace = null;
      this.dragging = true;
   }

   public boolean isDragging() {
      return this.dragging && this.pressEntry != null;
   }

   public boolean mouseDragged(double mx, double my) {
      if (this.editor != null && this.editor.mouseDragged(mx, my)) {
         return true;
      } else if (this.selecting) {
         this.selectToX = mx;
         this.selectToY = my;
         this.selectMoved |= Math.abs(mx - this.selectX) + Math.abs(my - this.selectY) > 3.0;
         if (this.selectMoved) {
            this.updateSelection();
         }

         return true;
      } else if (this.openDrag != null) {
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
            0.0, Math.min(p.maxScroll(), (double)(Math.round(frac * (double)p.rows()) * 18L) - (double)(p.space.th * 18) / 2.0)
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
      if (idx >= items.size()) {
         return Favorites.entries().size();
      } else {
         Favorites.Entry at = items.get(idx);
         Favorites.Folder f = childFolder(at);
         if (f != null) {
            return Favorites.rootIndexOf(f) + 1;
         }

         return Math.max(0, Favorites.entries().indexOf(at));
      }
   }

   @Nullable
   private Object[] folderDropAt(ItemListOverlay.Space s, double mx, double my) {
      List<Favorites.Entry> items = favoriteItems();
      int idx = s.startIndex() + s.closestEdge(mx, my);
      idx = Math.max(0, Math.min(items.size(), idx));
      if (idx < items.size()) {
         Favorites.Folder f = childFolder(items.get(idx));
         if (f != null) {
            return new Object[]{f, f.items().indexOf(items.get(idx))};
         }
      }

      if (idx > 0 && idx - 1 < items.size()) {
         Favorites.Folder f = childFolder(items.get(idx - 1));
         if (f != null) {
            return new Object[]{f, f.items().indexOf(items.get(idx - 1)) + 1};
         }
      }

      return null;
   }

   public boolean mouseReleased(Screen screen, double mx, double my, int button) {
      if (this.editor != null && this.editor.mouseReleased()) {
         return true;
      } else if (this.selecting) {
         if (button == 2) {
            this.selecting = false;
            if (!this.selectMoved) {
               this.toggleSelected(mx, my);
            }
         }

         return true;
      } else if (this.openDrag != null) {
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
            if (wasDragging && this.editor != null && this.editor.takesIcon(mx, my)) {
               if (Favorites.folderOf(e.stack()) == null) {
                  this.editor.setIcon(e.stack());
               }

               return true;
            }

            if (wasDragging && this.selection.size() > 1 && this.selectedStacks.contains(e.stack())) {
               this.dropSelection(mx, my);
               return true;
            }

            this.clearSelection();
            if (wasDragging) {
               if (this.openRecipeAt(mx, my) == e) {
                  return true;
               }

               ItemListOverlay.Space fav = this.favoritesSpaceAt(mx, my);
               Favorites.Folder onto = this.folderAt(mx, my);
               if (onto == null && fav != null && this.hit(mx, my) == null && !Favorites.contains(e)) {
                  onto = Favorites.lastOpened();
               }

               if (onto != null) {
                  if (!Favorites.canPlace(e, onto)) {
                     return true;
                  }

                  Favorites.moveIntoFolder(e, onto);
                  this.click();
                  return true;
               } else if (fav == null && !e.display() && Favorites.folderOf(e.stack()) == null && GhostDrop.tryDrop(screen, e.stack(), mx, my)) {
                  return true;
               } else {
                  Object[] into = fav != null && this.hit(mx, my) != null ? this.folderDropAt(fav, mx, my) : null;
                  if (into != null) {
                     Favorites.insertInto(e, (Favorites.Folder)into[0], (Integer)into[1]);
                  } else if (fav != null) {
                     int to = this.favoriteIndexAt(fav, mx, my);
                     Favorites.insert(e, to);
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

               Favorites.Folder folder = Favorites.folderOf(e);
               if (folder != null) {
                  if (Screen.hasShiftDown()) {
                     toggleAllUnlocked(folder);
                  } else {
                     Favorites.toggleExpanded(folder);
                  }

                  this.click();
               } else if (e.display() && childFolder(e) != null) {
                  toggleUnlocked(e);
                  this.click();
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
         if (q.charAt(i) == '-') {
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

   private static Map<Favorites.Entry, Favorites.Folder> favChildFolders = new IdentityHashMap<>();
   private static Map<Favorites.Folder, Favorites.Folder> favFolderParents = new IdentityHashMap<>();

   private static List<Favorites.Entry> favoriteItems() {
      int v = Favorites.version();
      int tv = dev.lorp.tei.client.TreeProgress.version();
      List<Favorites.Entry> cached = favItemsCache;
      if (cached != null && favItemsVersion == v && favTreeVersion == tv) {
         return cached;
      }

      List<Favorites.Entry> out = new ArrayList<>(dev.lorp.tei.client.TreeProgress.entries());
      favTreeVersion = tv;
      Map<Favorites.Entry, Favorites.Folder> childOf = new IdentityHashMap<>();

      for (Favorites.Entry e : Favorites.entries()) {
         if (!e.display()) {
            out.add(e);
            addFolderItems(e, out, childOf);
         }
      }

      favChildFolders = childOf;
      Map<Favorites.Folder, Favorites.Folder> parents = new IdentityHashMap<>();
      childOf.forEach((child, in) -> {
         Favorites.Folder f = Favorites.folderOf(child);
         if (f != null) {
            parents.put(f, in);
         }
      });
      favFolderParents = parents;
      UNLOCKED.removeIf(e -> !childOf.containsKey(e));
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

   private static void addFolderItems(Favorites.Entry e, List<Favorites.Entry> out, Map<Favorites.Entry, Favorites.Folder> childOf) {
      Favorites.Folder f = Favorites.folderOf(e);
      if (f != null && Favorites.isExpanded(f)) {
         for (Favorites.Entry child : f.items()) {
            out.add(child);
            childOf.put(child, f);
            addFolderItems(child, out, childOf);
         }
      }
   }

   private boolean insideSelectedFolder(Favorites.Entry e) {
      for (Favorites.Folder p = childFolder(e); p != null; p = Favorites.parentOf(p)) {
         for (Favorites.Entry o : this.selection) {
            if (Favorites.folderOf(o) == p) {
               return true;
            }
         }
      }

      return false;
   }

   @Nullable
   private static Favorites.Folder childFolder(Favorites.Entry e) {
      favoriteItems();
      return favChildFolders.get(e);
   }

   private void editFolder(Favorites.Folder folder) {
      if (this.editor != null) {
         this.editor.save();
      }

      this.setSearchFocused(false);
      this.editor = new FolderEditor(folder);
      this.layoutOpenRecipes();
   }

   private boolean unpinArmed(Favorites.Folder folder) {
      return this.unpinFolder == folder && System.currentTimeMillis() - this.unpinFolderArmedAt < 3000L;
   }

   public void pressUnpin(Favorites.Folder folder) {
      if (!this.unpinArmed(folder)) {
         this.unpinFolder = folder;
         this.unpinFolderArmedAt = System.currentTimeMillis();
         this.unpinKeyReleased = false;
         this.click();
      } else if (this.unpinKeyReleased) {
         this.unpinFolder = null;
         Favorites.deleteFolder(folder, true);
         this.click();
      }
   }

   private void closeEditor() {
      if (this.editor != null) {
         this.editor.save();
         this.editor = null;
      }
   }

   private void layoutEditor() {
      FolderEditor ed = this.editor;
      if (ed != null) {
         ItemListOverlay.Space space = this.anyFavoritesSpace();
         if (ed.closed() || space == null || Favorites.folder(ed.folder.id()) != ed.folder) {
            this.editor = null;
         } else {
            int[] at = new int[]{space.tx, space.ty - 20};
            ItemListOverlay.Source src = space.source();
            this.visitCells(space, src.size(), (i, cx, cy) -> {
               if (Favorites.folderOf(src.get(i)) == ed.folder) {
                  at[0] = cx;
                  at[1] = cy;
               }
            });
            int right = Math.max(space.tx + space.tw * 18, space.tx + FolderEditor.W);
            int bottom = space.ty + space.th * 18;
            int y = at[1] + 20;
            if (y + FolderEditor.H > bottom) {
               y = at[1] - FolderEditor.H - 2 >= space.ty ? at[1] - FolderEditor.H - 2 : Math.max(space.ty, bottom - FolderEditor.H);
            }

            int x = Math.min(Math.min(at[0], right - FolderEditor.W), this.screen.width - FolderEditor.W - 2);
            ed.moveTo(Math.max(2, x), y);
            this.openRecipes.removeIf(r -> ed.intersects(r.left(), r.top(), this.unlockedRight(r), this.unlockedBottom(r)));
         }
      }
   }

   private void clearSelection() {
      this.selecting = false;
      this.selection.clear();
      this.selectedStacks.clear();
   }

   private void select(Favorites.Entry e) {
      if (this.selectedStacks.add(e.stack())) {
         this.selection.add(e);
      }
   }

   private boolean startSelection(double mx, double my) {
      for (ItemListOverlay.Panel p : this.panels) {
         if (p.visible() && p.bounds().contains((int)mx, (int)my)) {
            if (this.selectPanel != p || this.selectFavorites != (p.type() == TeiConfig.SidebarType.FAVORITES)) {
               this.clearSelection();
            }

            this.selectPanel = p;
            this.selectFavorites = p.type() == TeiConfig.SidebarType.FAVORITES;
            this.selecting = true;
            this.selectMoved = false;
            this.selectX = this.selectToX = mx;
            this.selectY = this.selectToY = my;
            return true;
         }
      }

      return false;
   }

   private void updateSelection() {
      this.selection.clear();
      this.selectedStacks.clear();
      int x0 = (int)Math.floor(Math.min(this.selectX, this.selectToX));
      int y0 = (int)Math.floor(Math.min(this.selectY, this.selectToY));
      int x1 = (int)Math.ceil(Math.max(this.selectX, this.selectToX));
      int y1 = (int)Math.ceil(Math.max(this.selectY, this.selectToY));
      if (this.selectPanel != null && this.selectPanel.visible()) {
         if (this.selectFavorites) {
            for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
               if (r.left() < x1 && r.right() > x0 && r.top() < y1 && r.bottom() > y0) {
                  this.select(r.entry());
               }
            }
         }

         for (ItemListOverlay.Space s : this.selectPanel.spaces) {
            ItemListOverlay.Source src = s.source();
            this.visitCells(s, src.size(), (i, cx, cy) -> {
               if (cx < x1 && cx + 18 > x0 && cy < y1 && cy + 18 > y0 && !this.underUnlocked(cx, cy)) {
                  this.select(src.get(i));
               }
            });
         }
      }
   }

   private void toggleSelected(double mx, double my) {
      Favorites.Entry e = this.entryAt(mx, my);
      if (e == null) {
         this.clearSelection();
      } else if (this.selectedStacks.remove(e.stack())) {
         this.selection.removeIf(o -> o.stack() == e.stack());
      } else {
         this.select(e);
      }
   }

   @Nullable
   private Favorites.Entry entryAt(double mx, double my) {
      Favorites.Entry open = this.openRecipeAt(mx, my);
      if (open != null) {
         return open;
      } else {
         ItemListOverlay.Hit h = this.hit(mx, my);
         return h != null ? h.entry : null;
      }
   }

   public boolean overSelection(double mx, double my) {
      if (this.selection.isEmpty() || !this.active || this.hidden) {
         return false;
      } else {
         Favorites.Entry e = this.entryAt(mx, my);
         return e != null && this.selectedStacks.contains(e.stack());
      }
   }

   private void visitCells(ItemListOverlay.Space s, int size, ItemListOverlay.CellVisitor visitor) {
      if (s.scrolling()) {
         double scroll = s.panel.scroll;
         int firstRow = (int)(scroll / 18.0);
         int offset = (int)Math.round(scroll - (double)(firstRow * 18));

         for (int r = 0; r <= s.th; r++) {
            int cy = s.ty + r * 18 - offset;

            for (int c = 0; c < s.tw; c++) {
               int i = (firstRow + r) * s.tw + c;
               int cx = s.tx + c * 18;
               if (i < size && !this.cellExcluded(cx, Math.max(cy, s.ty)) && !this.cellExcluded(cx, Math.min(cy + 18 - 1, s.ty + s.th * 18 - 1))) {
                  visitor.visit(i, cx, cy);
               }
            }
         }
      } else if (s.flow != null) {
         int start = s.startIndex();

         for (int k = 0; k < s.flow.xs().length && start + k < size; k++) {
            visitor.visit(start + k, s.flow.xs()[k], s.flow.ys()[k]);
         }
      } else {
         int i = s.startIndex();

         for (int yo = s.rowShift; yo < s.th; yo++) {
            for (int xo = 0; xo < s.widths[yo]; xo++) {
               if (i >= size) {
                  return;
               }

               visitor.visit(i++, s.getX(xo, yo), s.getY(yo));
            }
         }
      }
   }

   private int unlockedRight(ItemListOverlay.OpenRecipe r) {
      return r.right() + (this.pinnedButtons(r.display()).isEmpty() ? 0 : 15);
   }

   private int unlockedBottom(ItemListOverlay.OpenRecipe r) {
      return Math.max(r.bottom(), r.top() + buttonColumnHeight(this.pinnedButtons(r.display()).size()));
   }

   private boolean underUnlocked(int cx, int cy) {
      if (this.editor != null && this.editor.intersects(cx, cy, cx + 18, cy + 18)) {
         return true;
      }

      for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
         if (r.unlocked() && r.left() < cx + 18 && this.unlockedRight(r) > cx && r.top() < cy + 18 && this.unlockedBottom(r) > cy) {
            return true;
         }
      }

      return false;
   }

   private void layoutUnlocked() {
      favoriteItems();
      if (!UNLOCKED.isEmpty()) {
         for (ItemListOverlay.Panel p : this.panels) {
            if (p.visible()) {
               for (ItemListOverlay.Space s : p.spaces) {
                  if (s.type() == TeiConfig.SidebarType.FAVORITES) {
                     ItemListOverlay.Source src = s.source();
                     if (s != p.space) {
                        s.flow = this.flowAround(s, s.rowShift, s.startIndex(), src);
                     }

                     if (s.flow != null) {
                        this.openRecipes.addAll(s.flow.recipes());
                     }

                     if (this.openRecipes.stream().noneMatch(r -> r.entry() == lastUnlocked)) {
                        this.visitCells(s, src.size(), (i, cx, cy) -> {
                           Favorites.Entry e = src.get(i);
                           if (e == lastUnlocked && UNLOCKED.contains(e)) {
                              this.placeUnlocked(s, e, cx, cy);
                           }
                        });
                     }
                  }
               }
            }
         }
      }
   }

   @Nullable
   private ItemListOverlay.Flow flowAround(ItemListOverlay.Space s, int shift, int start, ItemListOverlay.Source src) {
      if (UNLOCKED.isEmpty()) {
         return null;
      } else {
         int size = src.size();
         List<int[]> cells = new ArrayList<>();
         List<int[]> taken = new ArrayList<>();
         List<ItemListOverlay.OpenRecipe> placed = new ArrayList<>();

         for (int row = shift; row < s.th; row++) {
            for (int col = 0; col < s.widths[row]; col++) {
               int cx = s.getX(col, row);
               int cy = s.getY(row);
               if (!overlaps(taken, cx, cy, cx + 18, cy + 18)) {
                  int i = start + cells.size();
                  Favorites.Entry e = i < size ? src.get(i) : null;
                  if (e != null && besideOtherFolder(e, cy, taken, placed)) {
                     continue;
                  }

                  cells.add(new int[]{cx, cy});
                  if (e != null && UNLOCKED.contains(e)) {
                     this.placeInFlow(s, e, cx, row, taken, placed);
                  }
               }
            }
         }

         return placed.isEmpty()
            ? null
            : new ItemListOverlay.Flow(cells.stream().mapToInt(c -> c[0]).toArray(), cells.stream().mapToInt(c -> c[1]).toArray(), placed);
      }
   }

   private static boolean besideOtherFolder(Favorites.Entry e, int cy, List<int[]> taken, List<ItemListOverlay.OpenRecipe> placed) {
      for (int k = 0; k < placed.size(); k++) {
         Favorites.Folder open = childFolder(placed.get(k).entry());
         if (open != null && cy < taken.get(k)[3] && !insideFolder(e, open)) {
            return true;
         }
      }

      return false;
   }

   private static boolean insideFolder(Favorites.Entry e, Favorites.Folder folder) {
      for (Favorites.Folder f = childFolder(e); f != null; f = Favorites.parentOf(f)) {
         if (f == folder) {
            return true;
         }
      }

      return false;
   }

   private static boolean overlaps(List<int[]> taken, int x0, int y0, int x1, int y1) {
      for (int[] t : taken) {
         if (t[0] < x1 && t[2] > x0 && t[1] < y1 && t[3] > y0) {
            return true;
         }
      }

      return false;
   }

   private void placeInFlow(
      ItemListOverlay.Space s, Favorites.Entry e, int cx, int row, List<int[]> taken, List<ItemListOverlay.OpenRecipe> placed
   ) {
      TeiDisplay d = e.recipe() != null ? IndexManager.get().byRecipeId(e.recipe(), e.stack()) : null;
      if (d != null) {
         int[] b = d.bounds();
         int count = this.pinnedButtons(d).size();
         int buttons = count == 0 ? 0 : 15;
         float scale = Math.min(1.0F, (float)(s.tw * 18 - buttons) / (float)(b[2] + 8));
         if (!(scale <= 0.0F)) {
            int w = (int)Math.ceil(((float)(b[2] + 8) * scale)) + buttons;
            int h = Math.max((int)Math.ceil(((float)(b[3] + 8) * scale)), buttonColumnHeight(count));
            int below = s.tx + Math.max(0, Math.min(cx - s.tx, s.tw * 18 - w)) / 18 * 18;

            for (int r = row; r < s.th; r++) {
               int x = r == row ? cx : below;
               int y = s.getY(r);
               if (fits(s, r, x, w, h) && !overlaps(taken, x, y, x + w, y + h)) {
                  ItemListOverlay.OpenRecipe o = placed(e, d, x, y, scale);
                  placed.add(new ItemListOverlay.OpenRecipe(e, d, o.x(), o.y(), scale, true));
                  taken.add(new int[]{x, y, x + w, y + h});
                  return;
               }
            }
         }
      }
   }

   private static boolean fits(ItemListOverlay.Space s, int row, int x, int w, int h) {
      int last = row + (h + 17) / 18;
      if (last > s.th) {
         return false;
      } else {
         for (int r = row; r < last; r++) {
            int left = s.getX(0, r);
            if (x < left || x + w > left + s.widths[r] * 18) {
               return false;
            }
         }

         return true;
      }
   }

   private void placeUnlocked(ItemListOverlay.Space s, Favorites.Entry e, int cx, int cy) {
      TeiDisplay d = e.recipe() != null ? IndexManager.get().byRecipeId(e.recipe(), e.stack()) : null;
      if (d != null) {
         int[] b = d.bounds();
         int count = this.pinnedButtons(d).size();
         int buttons = count == 0 ? 0 : 15;
         int left = s.tx;
         int right = s.tx + s.tw * 18;
         int top = s.ty + (s.scrolling() ? 0 : s.rowShift * 18);
         int bottom = s.ty + s.th * 18;
         float scale = Math.min(1.0F, (float)(right - left - buttons) / (float)(b[2] + 8));
         if (!(scale <= 0.0F)) {
            int w = (int)Math.ceil(((float)(b[2] + 8) * scale));
            int h = Math.max((int)Math.ceil(((float)(b[3] + 8) * scale)), buttonColumnHeight(count));
            int fx = cx + 18 - w;
            if (fx < left || cx + 18 + buttons > right) {
               fx = Math.max(left, Math.min(cx, right - w - buttons));
            }

            int fy = Math.max(top, Math.min(cy, bottom - h));

            for (int guard = 0; guard <= this.openRecipes.size(); guard++) {
               ItemListOverlay.OpenRecipe blocking = null;

               for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
                  if (r.unlocked() && r.left() < fx + w + buttons && this.unlockedRight(r) > fx && r.top() < fy + h && this.unlockedBottom(r) > fy) {
                     blocking = r;
                     break;
                  }
               }

               if (blocking == null) {
                  if (fy + h <= bottom || fy == top) {
                     ItemListOverlay.OpenRecipe r = placed(e, d, fx, fy, scale);
                     this.openRecipes.add(new ItemListOverlay.OpenRecipe(e, d, r.x(), r.y(), scale, true));
                  }

                  return;
               }

               fy = this.unlockedBottom(blocking) + 2;
            }
         }
      }
   }

   private void renderFolderRegions(GuiGraphics g, ItemListOverlay.Space s) {
      this.folderRegions.begin();
      if (s.type() == TeiConfig.SidebarType.FAVORITES) {
         favoriteItems();
         if (!favChildFolders.isEmpty()) {
            boolean unlocked = this.openRecipes.stream().anyMatch(ItemListOverlay.OpenRecipe::unlocked);
            Set<Long> used = unlocked ? new HashSet<>() : Set.of();
            Map<Integer, Favorites.Folder> rowEnds = unlocked ? new HashMap<>() : Map.of();
            ItemListOverlay.Source src = s.source();
            this.visitCells(s, src.size(), (i, cx, cy) -> {
               Favorites.Folder f = favChildFolders.get(src.get(i));
               if (unlocked && !this.underUnlocked(cx, cy)) {
                  used.add((long)cx << 32 | cy);
                  rowEnds.put(cy, f);
               }

               if (f != null) {
                  this.folderRegions.put(cx, cy, f);
               }
            });
            if (unlocked) {
               for (int row = s.rowShift; row < s.th; row++) {
                  for (int col = 0; col < s.widths[row]; col++) {
                     int cx = s.getX(col, row);
                     int cy = s.getY(row);
                     Favorites.Folder f = used.contains((long)cx << 32 | cy) ? null : this.emptyCellFolder(cx, cy, rowEnds);
                     if (f != null) {
                        this.folderRegions.put(cx, cy, f);
                     }
                  }
               }
            }

            if (s.scrolling()) {
               g.enableScissor(s.tx, s.ty, s.tx + s.tw * 18, s.ty + s.th * 18);
            }

            this.folderRegions.finish(favFolderParents);
            g.drawManaged(() -> this.folderRegions.fills((x0, y0, x1, y1, f) -> g.fill(x0, y0, x1, y1, FOLDER_FILL | f.color())));
            if (s.scrolling()) {
               g.disableScissor();
            }
         }
      }
   }

   private void renderFolderLines(GuiGraphics g) {
      if (!this.folderRegions.isEmpty()) {
         g.drawManaged(() -> this.folderRegions.lines((x0, y0, x1, y1, f) -> g.fill(x0, y0, x1, y1, 0xFF000000 | f.color())));
      }
   }

   @Nullable
   private Favorites.Folder emptyCellFolder(int cx, int cy, Map<Integer, Favorites.Folder> rowEnds) {
      Favorites.Folder f = this.unlockedFolderAt(cx, cy);
      if (f == null) {
         Favorites.Folder end = rowEnds.get(cy);
         return end != null && this.unlockedFolderAt(cx, cy + 18) == end ? end : null;
      }

      return f;
   }

   @Nullable
   private Favorites.Folder unlockedFolderAt(int cx, int cy) {
      Favorites.Folder inRow = null;

      for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
         if (r.unlocked() && r.top() < cy + 18 && this.unlockedBottom(r) > cy) {
            if (r.left() < cx + 18 && this.unlockedRight(r) > cx) {
               return childFolder(r.entry());
            }

            if (inRow == null) {
               inRow = childFolder(r.entry());
            }
         }
      }

      return inRow;
   }

   private static void toggleUnlocked(Favorites.Entry e) {
      if (UNLOCKED.remove(e)) {
         lastUnlocked = null;
      } else {
         UNLOCKED.add(e);
         lastUnlocked = e;
      }
   }

   private static void toggleAllUnlocked(Favorites.Folder folder) {
      boolean wasOpen = Favorites.isExpanded(folder);
      if (wasOpen && folder.items().stream().allMatch(e -> !e.display() || UNLOCKED.contains(e))) {
         Favorites.toggleExpanded(folder);
      } else {
         if (!wasOpen) {
            Favorites.toggleExpanded(folder);
         }

         favoriteItems();
         lastUnlocked = null;

         for (Favorites.Entry e : folder.items()) {
            if (e.display()) {
               UNLOCKED.add(e);
            }
         }
      }
   }

   private void dropSelection(double mx, double my) {
      List<Favorites.Entry> moved = new ArrayList<>(this.selection);
      ItemListOverlay.Space fav = this.favoritesSpaceAt(mx, my);
      Favorites.Folder onto = this.folderAt(mx, my);
      if (onto == null && fav != null && !this.selectFavorites && this.hit(mx, my) == null) {
         onto = Favorites.lastOpened();
      }

      if (fav != null || onto != null) {
         moved.removeIf(this::insideSelectedFolder);
      }

      if (onto != null) {
         Favorites.Folder target = onto;
         Favorites.batch(() -> moved.forEach(e -> Favorites.moveIntoFolder(e, target)));
      } else if (fav != null) {
         Object[] into = this.hit(mx, my) != null ? this.folderDropAt(fav, mx, my) : null;
         int root = this.favoriteIndexAt(fav, mx, my);
         Favorites.batch(() -> {
            int at = into != null ? (Integer)into[1] : root;

            for (Favorites.Entry e : moved) {
               if (into == null) {
                  at = Favorites.insert(e, at);
               } else {
                  at = Favorites.insertInto(e, (Favorites.Folder)into[0], at);
               }
            }
         });
      } else if (this.selectFavorites) {
         moved.removeIf(e -> Favorites.folderOf(e.stack()) != null || e.display() && childFolder(e) == null);
         if (!moved.isEmpty()) {
            Favorites.removeAll(moved);
         }
      }

      this.clearSelection();
      this.click();
   }

   private void layoutOpenRecipes() {
      this.layoutPinnedRecipes();
      this.layoutUnlocked();
      this.layoutEditor();
   }

   private void layoutPinnedRecipes() {
      this.openRecipes.clear();

      for (ItemListOverlay.Panel p : this.panels) {
         if (p.space != null) {
            p.space.rowShift = 0;
            p.space.itemStart = -1;
         }

         for (ItemListOverlay.Space s : p.spaces) {
            s.flow = null;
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
            px.space.flow = page.flow();
            return;
         }
      }
   }

   private List<ItemListOverlay.FavoritePage> favoritePages(ItemListOverlay.Panel p) {
      if (!this.rendering) {
         return this.buildFavoritePages(p);
      } else if (this.favPages != null && this.favPagesPanel == p && (this.favPagesFrame == this.frame || this.favPagesCurrent(p))) {
         return this.favPages;
      } else {
         List<ItemListOverlay.FavoritePage> pages = this.buildFavoritePages(p);
         this.favPages = pages;
         this.favPagesPanel = p;
         this.favPagesFrame = this.frame;
         this.favPagesFor = this.favoriteLayout(p);
         this.favPagesUntil = net.minecraft.Util.getMillis() + FAVORITE_LAYOUT_MILLIS;
         return pages;
      }
   }

   private boolean favPagesCurrent(ItemListOverlay.Panel p) {
      return this.favPagesFor != null && net.minecraft.Util.getMillis() < this.favPagesUntil && this.favPagesFor.equals(this.favoriteLayout(p));
   }

   @Nullable
   private ItemListOverlay.FavoriteLayout favoriteLayout(ItemListOverlay.Panel p) {
      return p.isSearch() || p.space == null
         ? null
         : new ItemListOverlay.FavoriteLayout(
            p.space,
            Favorites.version(),
            dev.lorp.tei.client.TreeProgress.version(),
            IndexManager.get(),
            TeiConfig.RECIPE_PAGE_MODE.get(),
            favRecipeIndex,
            favoriteItems().size(),
            List.copyOf(UNLOCKED)
         );
   }

   private record FavoriteLayout(
      ItemListOverlay.Space space,
      int favorites,
      int tree,
      RecipeIndex index,
      TeiConfig.RecipePageMode mode,
      int recipe,
      int items,
      List<Favorites.Entry> unlocked
   ) {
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
               TeiDisplay d = IndexManager.get().byRecipeId(e.recipe(), e.stack());
               if (d == null) {
                  ri++;
               } else {
                  int buttonCount = this.pinnedButtons(d).size();
                  int buttons = buttonCount == 0 ? 0 : 15;
                  int[] b = d.bounds();
                  float scale = Math.min(1.0F, (float)(width - 8 - buttons) / (float)(b[2] + 8));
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
            ItemListOverlay.Flow flow = this.flowAround(s, shift, start, s.source());
            if (flow != null) {
               cap = flow.xs().length;
            }

            ii += Math.max(0, Math.min(cap, itemCount - ii));
            pages.add(new ItemListOverlay.FavoritePage(cur, shift, start, flow));
            if (ri >= displays.size() && ii >= itemCount || cur.isEmpty() && cap == 0) {
               break;
            }
         }

         return pages;
      } else {
         return pages;
      }
   }

   private static int favRecipeIndex;
   private static int favRecipeCount;
   @Nullable
   private static java.util.Set<Favorites.Entry> favSeen;

   public static void resetStatics() {
      favSeen = null;
      favRecipeIndex = 0;
      EXPANDED.clear();
      PinnedRecipes.reset();
   }
   private static final int SINGLE_ARROW = 12;

   private List<ItemListOverlay.FavoritePage> buildSingleFavoritePages(ItemListOverlay.Space s, List<Favorites.Entry> displays, int itemCount, int width) {
      List<ItemListOverlay.FavoritePage> pages = new ArrayList<>();
      List<Favorites.Entry> valid = new ArrayList<>();
      List<TeiDisplay> ds = new ArrayList<>();

      for (Favorites.Entry e : displays) {
         TeiDisplay d = IndexManager.get().byRecipeId(e.recipe(), e.stack());
         if (d != null) {
            valid.add(e);
            ds.add(d);
         }
      }

      favRecipeCount = valid.size();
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
         ItemListOverlay.Flow flow = this.flowAround(s, shift, start, s.source());
         int room = flow != null ? flow.xs().length : cap;
         ii += Math.max(0, Math.min(room, itemCount - ii));
         pages.add(new ItemListOverlay.FavoritePage(List.copyOf(cur), shift, start, flow));
         if (ii >= itemCount || room == 0) {
            break;
         }
      }

      return pages;
   }

   private int @Nullable [][] singleArrows() {
      if (favRecipeCount < 2 || this.openRecipes.stream().filter(o -> !o.unlocked()).count() != 1L || TeiConfig.RECIPE_PAGE_MODE.get() != TeiConfig.RecipePageMode.SINGLE) {
         return null;
      }

      ItemListOverlay.OpenRecipe r = this.openRecipes.getFirst();
      int left = r.left();
      int top = r.top();
      int h = r.bottom() - top;
      int size = SINGLE_ARROW;
      int right = this.pinnedButtons(r.display()).isEmpty() ? r.right() + 3 : pinButtonPos(r, 0)[0] + 15;
      int ay = top + (h - size) / 2;

      return new int[][]{{Math.max(1, left - size - 3), ay}, {right, ay}};
   }

   private static int buttonColumnHeight(int count) {
      return count <= 0 ? 0 : (count - 1) * 13 + 12;
   }

   private static int[] pinButtonPos(ItemListOverlay.OpenRecipe r, int i) {
      return new int[]{r.right() + 2, r.top() + i * 13};
   }

   private static ItemListOverlay.OpenRecipe placed(Favorites.Entry e, TeiDisplay d, int frameX, int frameY, float scale) {
      int[] b = d.bounds();
      return new ItemListOverlay.OpenRecipe(
         e, d, frameX - (int)Math.floor(((float)(b[0] - 4) * scale)), frameY - (int)Math.floor(((float)(b[1] - 4) * scale)), scale, false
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
            } else {
               int lx = (int)Math.floor((mx - r.x()) / (double)r.scale());
               int ly = (int)Math.floor((my - r.y()) / (double)r.scale());
               List<TeiFluidStack> fluids = r.display().fluidsAt(lx, ly);
               TeiSlot fluid = fluids == null || TagTooltip.findFluid(fluids) != null ? null : r.display().fluidSlotAt(lx, ly);
               if (fluid != null && !fluid.stacks().isEmpty()) {
                  this.openHover = fluid.displayed(dev.lorp.tei.client.CycleClock.tick());
               }
            }
         }

         if (this.selectedStacks.contains(r.entry().stack())) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 300.0F);
            g.fill(r.left(), r.top(), r.right(), r.bottom(), SELECT_FILL);
            g.renderOutline(r.left(), r.top(), r.right() - r.left(), r.bottom() - r.top(), SELECT_LINE);
            g.pose().popPose();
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
            TeiDraw.tex(g, TeiDraw.BUTTONS, ax, ay, n, n, TeiDraw.ARROW_U + k * 12, TeiDraw.ARROW_V + (over ? 12 : 0), 12, 12);
         }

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

   public int[] devLabelPos(int width, int screenHeight) {
      int right = 0;
      if (this.configButtonVisible()) {
         right = Math.max(right, this.configX + 20);
      }

      if (this.treeButtonVisible()) {
         right = Math.max(right, this.treeX + 20);
      }

      if (right == 0) {
         return new int[]{2, screenHeight - 10};
      } else {
         int x = right + 3;
         boolean searchBelow = this.search != null && this.search.isVisible() && this.search.getY() >= this.treeY - 4;
         if (searchBelow && x + width > this.search.getX() - 3) {
            return new int[]{2, this.treeY - 11};
         } else {
            return new int[]{x, this.treeY + 6};
         }
      }
   }

   private static final int TIP_WIDTH = 170;

   private static List<Component> wrapTip(Font font, List<Component> lines) {
      List<Component> out = new ArrayList<>();

      for (Component c : lines) {
         for (net.minecraft.network.chat.FormattedText part : font.getSplitter().splitLines(c, TIP_WIDTH, net.minecraft.network.chat.Style.EMPTY)) {
            out.add(Component.literal(part.getString()).withStyle(c.getStyle()));
         }
      }

      return out;
   }

   private static final int SELECT_FILL = 0x50FFFFFF;
   private static final int FOLDER_FILL = 0x38000000;
   private static final int FOLDER_OPEN = 0x80000000;
   private static final int MARK_SHADOW = 0xFF3F3F3F;
   private final RegionOutline<Favorites.Folder> folderRegions = new RegionOutline<>(f -> favFolderParents.get(f));
   private static final int SELECT_LINE = 0xFFFFFFFF;

   private static void drawFolderLabel(GuiGraphics g, Favorites.Folder folder, int cx, int cy) {
      Font font = Minecraft.getInstance().font;
      String name = folder.name().trim();
      String label = name.codePointCount(0, name.length()) > 3 ? name.substring(0, name.offsetByCodePoints(0, 3)) + "..." : name;
      g.pose().pushPose();
      g.pose().translate((float)cx + 9.0F - (float)font.width(label) / 4.0F, (float)cy + 14.0F, 0.0F);
      g.pose().scale(0.5F, 0.5F, 1.0F);
      g.drawString(font, label, 0, 0, -1, true);
      g.pose().popPose();
   }

   private static void drawFolderMark(GuiGraphics g, int cx, int cy, boolean closed) {
      int x = cx + 11;
      int y = cy + 14;
      g.fill(x + 1, y + 1, x + 6, y + 2, MARK_SHADOW);
      if (closed) {
         g.fill(x + 3, y - 1, x + 4, y + 4, MARK_SHADOW);
         g.fill(x + 2, y - 2, x + 3, y + 3, -1);
      }

      g.fill(x, y, x + 5, y + 1, -1);
   }

   private static ItemStack shownIcon(ItemStack icon) {
      return !icon.isEmpty() && ModIngredientStacks.isCarrier(icon) && ModIngredientStacks.entry(icon) == null ? ItemStack.EMPTY : icon;
   }

   static void drawFolderIcon(GuiGraphics g, int x, int y, ItemStack icon, int color) {
      ItemStack shown = shownIcon(icon);
      if (shown.isEmpty()) {
         drawFolder(g, x, y, color);
      } else {
         g.fill(x, y, x + 16, y + 16, FOLDER_FILL | color);
         g.renderItem(shown, x, y);
      }
   }

   static void drawFolder(GuiGraphics g, int x, int y, int color) {
      float r = Math.min(1.0F, (float)(color >> 16 & 0xFF) / 197.0F);
      float gr = Math.min(1.0F, (float)(color >> 8 & 0xFF) / 197.0F);
      float b = Math.min(1.0F, (float)(color & 0xFF) / 197.0F);
      RenderSystem.setShaderColor(r, gr, b, 1.0F);
      try {
         TeiDraw.tex(g, TeiDraw.WIDGETS, x, y, 144, 0, 16, 16);
      } finally {
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   @Nullable
   private Favorites.Folder folderAt(double mx, double my) {
      ItemListOverlay.Hit h = this.hit(mx, my);
      if (h == null) {
         Favorites.Entry open = this.openRecipeAt(mx, my);
         return open != null ? childFolder(open) : null;
      } else {
         return h.space.type() == TeiConfig.SidebarType.FAVORITES ? Favorites.folderOf(h.entry) : null;
      }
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

   @Nullable
   private Runnable lastTooltip;

   @Nullable
   public TeiDisplay craftRecipe(ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return null;
      }

      RecipeIndex index = IndexManager.get();
      long now = System.currentTimeMillis();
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
      this.unpinKeyReleased |= !TeiKeys.FAVORITE.isHeld();

      try {
         dev.lorp.tei.client.MobIngredients.prepare(g);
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
            for (ItemListOverlay.Panel p : this.panels) {
               if (p.visible()) {
                  p.keepPage();
               }
            }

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
            boolean folderButtonHovered = false;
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
                     TeiDraw.button(g, main.tx, main.ty - 18, 16, 16, 224, 0, p.overHeaderLeft(mx, my), multi);
                     TeiDraw.button(g, main.tx + main.tw * 18 - 16, main.ty - 18, 16, 16, 240, 0, p.overHeaderRight(mx, my), multi);
                     if (main.tw > 2) {
                        boolean over = p.overCycle(mx, my);
                        TeiDraw.tex(g, TeiDraw.WIDGETS, main.tx + 18, main.ty - 19, typeU(p.type()), 146 + (over ? 16 : 0), 16, 16);
                        if (over) {
                           hoveredCycle = p;
                        }
                     }

                     if (p.type() == TeiConfig.SidebarType.FAVORITES && main.tw > 3) {
                        boolean overClear = p.overUnpinAll(mx, my);
                        TeiDraw.tex(g, TeiDraw.WIDGETS, main.tx + 36, main.ty - 19, 112, overClear ? 162 : 146, 16, 16);
                        if (overClear) {
                           clearHovered = true;
                        }
                     }

                     if (p.overFolderButton(mx, my)) {
                        folderButtonHovered = true;
                     }

                     if (p.type() == TeiConfig.SidebarType.FAVORITES && main.tw > 4) {
                        TeiDraw.tex(g, TeiDraw.WIDGETS, main.tx + 54, main.ty - 17, 48, folderButtonHovered ? 164 : 148, 16, 14);
                     }

                     int page = Math.floorMod(p.currentPage(), pages);
                     // The label goes between the last header icon and the right arrow: left arrow (0), cycle (18),
                     // and on favorites unpin-all (36) and the new-folder button (54), each 18 wide.
                     boolean fav = p.type() == TeiConfig.SidebarType.FAVORITES;
                     int freeLeft = fav && main.tw > 4 ? 72 : (fav && main.tw > 3 ? 54 : (main.tw > 2 ? 36 : 18));
                     int freeRight = main.tw * 18 - 18;
                     int free = Math.max(0, freeRight - freeLeft);
                     Component text = TeiDraw.pageText(page + 1, pages, free);
                     Component status = p.type() == TeiConfig.SidebarType.INDEX ? this.indexStatus() : null;
                     if (status != null && font.width(status) <= free) {
                        text = status;
                     }

                     int half = font.width(text) / 2;
                     int cx = main.tx + main.tw * 18 / 2;
                     if (cx - half < main.tx + freeLeft) {
                        cx = main.tx + freeLeft + half;
                     }

                     if (cx + half > main.tx + freeRight) {
                        cx = main.tx + freeRight - half;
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
                     this.renderFolderRegions(g, s);
                     ItemListOverlay.Hit h = s.scrolling() ? this.renderScrolling(g, s, mx, my) : this.renderGrid(g, s, mx, my);
                     if (h != null) {
                        hovered = h;
                     }
                  }

                  if (p.type() == TeiConfig.SidebarType.INDEX && p.size() == 0) {
                     Component status = this.indexStatus();
                     if (status != null) {
                        int wrapW = Math.max(18, main.tw * 18 - 4);
                        String key = status.getString();
                        if (this.statusLines == null || wrapW != this.statusWidth || !key.equals(this.statusKey)) {
                           this.statusLines = font.split(status, wrapW);
                           this.statusWidth = wrapW;
                           this.statusKey = key;
                        }

                        List<FormattedCharSequence> wrapped = this.statusLines;

                        for (int li = 0; li < wrapped.size(); li++) {
                           g.drawCenteredString(font, wrapped.get(li), main.tx + main.tw * 18 / 2, main.ty + 4 + li * 10, -1);
                        }
                     }
                  }
               }
            }

            this.renderOpenRecipes(g, mx, my);
            this.renderSearch(g, font, mx, my, pt);
            this.renderExclusionDebug(g);
            g.pose().popPose();
            if (this.editor != null) {
               g.pose().pushPose();
               g.pose().translate(0.0F, 0.0F, 380.0F);
               this.editor.render(g, mx, my, pt);
               g.pose().popPose();
            }

            if (this.selecting && this.selectMoved) {
               int sx = (int)Math.min(this.selectX, this.selectToX);
               int sy = (int)Math.min(this.selectY, this.selectToY);
               int sw = (int)Math.abs(this.selectX - this.selectToX) + 1;
               int sh = (int)Math.abs(this.selectY - this.selectToY) + 1;
               g.pose().pushPose();
               g.pose().translate(0.0F, 0.0F, 400.0F);
               g.fill(sx, sy, sx + sw, sy + sh, 0x30FFFFFF);
               g.renderOutline(sx, sy, sw, sh, SELECT_LINE);
               g.pose().popPose();
            }

            if (this.isDragging()) {
               ItemListOverlay.Space fav = this.favoritesSpaceAt(mx, my);
               if (fav != null) {
                  int edge = fav.closestEdge(mx, my);
                  if (edge >= 0 && edge <= fav.capacity() && fav.capacity() > 0) {
                     int dx = edge >= fav.capacity() ? fav.rawX(fav.capacity() - 1) + 18 : fav.rawX(edge);
                     int dy = edge >= fav.capacity() ? fav.rawY(fav.capacity() - 1) : fav.rawY(edge);
                     g.pose().pushPose();
                     g.pose().translate(0.0F, 0.0F, 400.0F);
                     g.fill(dx - 1, dy, dx + 1, dy + 18, -16711681);
                     g.pose().popPose();
                  }
               }

               Favorites.Folder draggedFolder = Favorites.folderOf(this.pressEntry);
               if (draggedFolder == null) {
                  GhostDrop.render(g, this.screen, this.pressEntry.stack(), mx, my);
               }

               g.pose().pushPose();
               g.pose().translate(0.0F, 0.0F, 500.0F);
               if (draggedFolder != null) {
                  drawFolderIcon(g, mx - 8, my - 8, draggedFolder.icon(), draggedFolder.color());
               } else {
                  g.renderItem(this.pressEntry.stack(), mx - 8, my - 8);
               }

               if (this.selection.size() > 1 && this.selectedStacks.contains(this.pressEntry.stack())) {
                  g.pose().translate(0.0F, 0.0F, 300.0F);
                  g.drawString(font, String.valueOf(this.selection.size()), mx + 6, my + 4, SELECT_LINE, true);
               }

               g.pose().popPose();
            } else {
               ItemStack carried = this.screen instanceof AbstractContainerScreen<?> acs ? acs.getMenu().getCarried() : ItemStack.EMPTY;
               if (!carried.isEmpty()) {
                  ItemListOverlay.Space over = this.spaceAt(mx, my);
                  if (cheat && over != null && over.type() == TeiConfig.SidebarType.INDEX && TeiKeys.DELETE_CURSOR_STACK.isBound()) {
                     g.renderComponentTooltip(
                        font, List.of(Component.translatable("tei.cheat.delete_stack"), TeiKeys.DELETE_CURSOR_STACK.getBindText()), mx, my
                     );
                  }
               } else {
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
                     Favorites.Folder hoveredFolder = Favorites.folderOf(e);
                     if (hoveredFolder != null) {
                        List<Component> folderLines = wrapTip(font, List.of(
                           Component.literal(hoveredFolder.name()).withColor(hoveredFolder.color()),
                           Component.translatable("tei.favorites.folder.count", Favorites.pins(hoveredFolder).size()).withStyle(ChatFormatting.GRAY),
                           Component.translatable("tei.favorites.folder.hint").withStyle(ChatFormatting.DARK_GRAY),
                           this.unpinArmed(hoveredFolder)
                              ? Component.translatable("tei.favorites.folder.unpin_confirm", TeiKeys.FAVORITE.getBindText()).withStyle(ChatFormatting.RED)
                              : Component.translatable("tei.favorites.folder.unpin_twice", TeiKeys.FAVORITE.getBindText()).withStyle(ChatFormatting.DARK_GRAY)
                        ));
                        List<ItemStack> preview = new ArrayList<>();
                        for (Favorites.Entry child : Favorites.pins(hoveredFolder)) {
                           preview.add(child.stack());
                        }

                        Optional<TooltipComponent> folderImage = preview.isEmpty() ? Optional.empty() : Optional.of(new dev.lorp.tei.client.TagTooltip(preview));
                        ClientServices.CLIENT.renderTooltip(g, font, folderLines, folderImage, ItemStack.EMPTY, mx, my);
                        this.lastTooltip = () -> {
                           g.pose().pushPose();
                           g.pose().translate(0.0F, 0.0F, 500.0F);
                           ClientServices.CLIENT.renderTooltip(g, font, folderLines, folderImage, ItemStack.EMPTY, mx, my);
                           g.pose().popPose();
                        };
                        hovered = null;
                     }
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
                        lines.add(Component.translatable("tei.collapse.head", hovered.groupSize).withStyle(ChatFormatting.DARK_GRAY));
                        if (hoveredParent != null) {
                           lines.add(Component.translatable("tei.collapse.parent_hint").withStyle(ChatFormatting.DARK_GRAY));
                        }
                     }

                     if (dev.lorp.tei.client.MobIngredients.isMob(e.stack())) {
                        lines.add(Component.translatable("tei.mob.loot_hint").withStyle(ChatFormatting.DARK_GRAY));
                     }

                     lines.addAll(dev.lorp.tei.client.TreeProgress.tooltip(e));
                     lines.addAll(SyntheticFavorites.tooltip(e));

                     TeiDisplay recipe = e.recipe() != null ? IndexManager.get().byRecipeId(e.recipe(), e.stack()) : null;
                     if (recipe == null && !e.display() && TeiKeys.SHOW_CRAFT.isHeld()) {
                        recipe = this.craftRecipe(e.stack());
                     }

                     if (e.display() && childFolder(e) != null) {
                        lines.addAll(wrapTip(font, List.of(Component.translatable("tei.favorites.folder.recipe_hint").withStyle(ChatFormatting.DARK_GRAY))));
                     }

                     Optional<TooltipComponent> image = recipe != null ? Optional.of(new RecipeTooltip(recipe)) : e.stack().getTooltipImage();
                     ClientServices.CLIENT.renderTooltip(g, font, lines, image, e.stack(), mx, my);
                     this.lastTooltip = () -> {
                        g.pose().pushPose();
                        g.pose().translate(0.0F, 0.0F, 500.0F);
                        ClientServices.CLIENT.renderTooltip(g, font, lines, image, e.stack(), mx, my);
                        g.pose().popPose();
                     };
                  } else if (folderButtonHovered) {
                     g.renderComponentTooltip(
                        font,
                        wrapTip(font, List.of(
                           Component.translatable("tei.favorites.folder.new"),
                           Component.translatable("tei.favorites.folder.new_hint").withStyle(ChatFormatting.GRAY)
                        )),
                        mx,
                        my
                     );
                  } else if (clearHovered) {
                     g.renderComponentTooltip(
                        font,
                        wrapTip(font, List.of(
                           Component.translatable("tei.favorites.unpin_all"),
                           Component.translatable("tei.favorites.unpin_all_hint").withStyle(ChatFormatting.GRAY),
                           System.currentTimeMillis() - this.unpinAllArmedAt < 3000L
                              ? Component.translatableWithFallback("tei.favorites.unpin_all_confirm", "Click again to clear").withStyle(ChatFormatting.RED)
                              : Component.translatableWithFallback("tei.favorites.unpin_all_twice", "Click twice to clear").withStyle(ChatFormatting.DARK_GRAY)
                        )),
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
                  } else if (this.search != null && this.search.isVisible() && this.search.isMouseOver(mx, my) && !this.search.isFocused()) {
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

   public static void toggleCheatMode() {
      boolean on = !Cheats.isCheatMode();
      TeiConfig.CHEAT_MODE.set(on ? TeiConfig.CheatMode.TRUE : TeiConfig.CheatMode.FALSE);
      TeiConfig.saveAll();
      Minecraft.getInstance().gui.setOverlayMessage(Component.translatable(on ? "tei.cheat.turned_on" : "tei.cheat.turned_off"), false);
   }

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
   private ItemListOverlay.Hit renderGrid(GuiGraphics g, ItemListOverlay.Space s, int mx, int my) {
      ItemListOverlay.Source src = s.source();
      TeiConfig.SidebarType type = s.type();
      ItemListOverlay.Hit[] hit = new ItemListOverlay.Hit[1];
      this.visitCells(s, src.size(), (i, cx, cy) -> {
         ItemListOverlay.Hit h = this.renderEntry(g, s, src, i, cx, cy, mx, my, type);
         if (h != null) {
            hit[0] = h;
         }
      });
      this.renderFolderLines(g);
      this.flushEntries(g);
      return hit[0];
   }

   @Nullable
   private ItemListOverlay.Hit renderScrolling(GuiGraphics g, ItemListOverlay.Space s, int mx, int my) {
      ItemListOverlay.Panel p = s.panel;
      p.scrollTarget = Math.max(0.0, Math.min(p.maxScroll(), p.scrollTarget));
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

      this.renderFolderLines(g);
      this.flushEntries(g);
      g.disableScissor();
      if (p.maxScroll() > 0) {
         int bx = p.barX();
         g.fill(bx, top, bx + 2, bottom, 1431655765);
         int contentH = p.rows() * 18;
         int viewH = s.th * 18;
         int barH = Math.max(6, viewH * viewH / Math.max(1, contentH));
         int barY = top + (int)((double)(viewH - barH) * (p.scroll / (double)Math.max(1, p.maxScroll())));
         g.fill(bx, barY, bx + 2, barY + barH, !p.overBar(mx, my) && !p.draggingBar ? -4144960 : -1);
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

   @Nullable
   private ItemListOverlay.Hit renderEntry(
      GuiGraphics g, ItemListOverlay.Space s, ItemListOverlay.Source src, int i, int cx, int cy, int mx, int my, TeiConfig.SidebarType type
   ) {
      int x = cx + 1;
      int y = cy + 1;
      if (this.underUnlocked(cx, cy)) {
         return null;
      }

      Favorites.Entry e = src.get(i);
      byte kind = src.kind(i);
      boolean chosen = !this.selection.isEmpty() && this.selectedStacks.contains(e.stack());
      if (chosen) {
         g.fill(cx, cy, cx + 18, cy + 18, SELECT_FILL);
         g.renderOutline(cx, cy, 18, 18, SELECT_LINE);
      }

      if (kind == 1) {
         g.fill(cx, cy, cx + 18, cy + 18, 1079017727);
      } else if (kind == 2) {
         g.fill(cx, cy, cx + 18, cy + 18, 676372735);
      }

      Favorites.Folder inFolder = type == TeiConfig.SidebarType.FAVORITES ? childFolder(e) : null;

      Favorites.Folder folder = Favorites.folderOf(e);
      if (folder != null) {
         boolean open = Favorites.isExpanded(folder);
         ItemStack icon = shownIcon(folder.icon());
         if (open) {
            g.fill(cx, cy, cx + 18, cy + 18, FOLDER_OPEN | folder.color());
         } else if (!icon.isEmpty()) {
            g.fill(cx, cy, cx + 18, cy + 18, FOLDER_FILL | folder.color());
         }

         boolean named = TeiConfig.SHOW_FOLDER_NAMES.get();
         if (icon.isEmpty()) {
            drawFolder(g, x, named ? y - 2 : y, folder.color());
         } else if (ModIngredientStacks.isCarrier(icon)) {
            g.renderItem(icon, x, y);
         } else {
            this.batch.add(icon, x, y);
         }

         boolean overFolder = mx >= cx && mx < cx + 18 && my >= cy && my < cy + 18;
         this.deferEntry(icon, cx, cy, (open ? 128 : 64) | (overFolder ? 16 : 0) | (named ? 256 : 0));
         this.ovEntries[this.ovCount - 1] = e;
         return overFolder ? new ItemListOverlay.Hit(s, i, e, kind, 1) : null;
      }

      if (e.display()) {
         TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, cx, cy, 18, 18, 27, 0, 4, 1);
         if (inFolder != null) {
            g.fill(cx, cy, cx + 18, cy + 18, 0x50000000 | inFolder.color());
         }

         if (chosen) {
            g.fill(cx, cy, cx + 18, cy + 18, SELECT_FILL);
            g.renderOutline(cx, cy, 18, 18, SELECT_LINE);
         }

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

         if ((flags & 192) != 0) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            Favorites.Folder named = (flags & 256) != 0 ? Favorites.folderOf(this.ovEntries[k]) : null;
            if (named != null) {
               drawFolderLabel(g, named, cx, cy);
            }

            drawFolderMark(g, cx, named != null ? cy - 12 : cy, (flags & 64) != 0);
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
      this.completionScroll = 0;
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
         List<SearchIndex.Completion> list = IndexManager.get().search().completions(value.charAt(at), partial, 200, this.visibleBase());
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

      int shown = Math.min(8, this.completions.size());
      boolean bar = this.completions.size() > shown;
      this.completionScroll = Math.max(0, Math.min(this.completionScroll, this.completions.size() - shown));
      w = Math.min(w + 8 + (bar ? 4 : 0), this.screen.width - 4);
      int h = shown * 11 + 3;
      int x = Math.max(2, Math.min(this.search.getX(), this.screen.width - w - 2));
      int y = this.search.getY() - h - 1;
      if (y < 2) {
         y = this.search.getY() + this.search.getHeight() + 1;
      }

      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 450.0F);
      g.fill(x, y, x + w, y + h, -267386864);
      g.renderOutline(x, y, w, h, -11184811);

      for (int i = this.completionScroll; i < this.completionScroll + shown; i++) {
         int ry = y + 2 + (i - this.completionScroll) * 11;
         boolean over = mx >= x && mx < x + w && my >= ry && my < ry + 11;
         if (i == this.completionSel || over) {
            g.fill(x + 1, ry, x + w - 1 - (bar ? 4 : 0), ry + 11, i == this.completionSel ? 1157627903 : 587202559);
         }

         g.drawString(font, font.plainSubstrByWidth(prefix + this.completions.get(i).label(), w - 6 - (bar ? 4 : 0)), x + 4, ry + 2, i == this.completionSel ? -171 : -2039584);
      }

      if (bar) {
         int track = h - 4;
         int thumb = Math.max(6, track * shown / this.completions.size());
         int ty = y + 2 + (track - thumb) * this.completionScroll / Math.max(1, this.completions.size() - shown);
         g.fill(x + w - 4, y + 2, x + w - 2, y + 2 + track, 0x40FFFFFF);
         g.fill(x + w - 4, ty, x + w - 2, ty + thumb, 0xFFA0A0A0);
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
         return switch (TeiConfig.EFFECT_LOCATION.get()) {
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
      MutableComponent c = (inst.getEffect().value()).getDisplayName().copy();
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

                     if (this.underUnlocked(cx, s.ty + row * 18 - (int)Math.round(p.scroll))) {
                        return null;
                     }

                     idx = row * s.tw + c;
                  } else {
                     int off = s.rawOffset(mx, my);
                     if (off < 0) {
                        return null;
                     }

                     if (this.underUnlocked(s.rawX(off), s.rawY(off))) {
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
      if (!stack.isEmpty() && !h.entry.display() && Favorites.folderOf(stack) == null) {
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
         if (button >= 2 && this.mouseBind(mx, my, button)) {
            return true;
         }

         if (this.editor != null) {
            if (this.editor.contains(mx, my)) {
               this.setSearchFocused(false);
               this.editor.mouseClicked(mx, my, button);
               if (this.editor.closed()) {
                  this.editor = null;
               }

               return true;
            }

            this.editor.unfocus();
            Favorites.Entry picked = button == 0 && this.editor.picking() ? this.entryAt(mx, my) : null;
            if (picked != null && Favorites.folderOf(picked.stack()) == null) {
               this.editor.setIcon(picked.stack());
               return true;
            }
         }

         if (this.completionBox != null && !this.completions.isEmpty()) {
            int[] b = this.completionBox;
            if (mx >= (double)b[0] && mx < (double)(b[0] + b[2]) && my >= (double)b[1] && my < (double)(b[1] + b[3])) {
               this.acceptCompletion(this.completionScroll + (int)Math.floor((my - (double)b[1] - 2.0) / 11.0));
               return true;
            }
         }

         boolean emptyCursor = !(screen instanceof AbstractContainerScreen<?> held) || held.getMenu().getCarried().isEmpty();
         if (button == 2 && emptyCursor && TeiKeys.ALL.stream().noneMatch(b -> b.matchesMouse(2)) && this.startSelection(mx, my)) {
            return true;
         }

         if (button == 0 && emptyCursor && this.overSelection(mx, my)) {
            ItemListOverlay.Hit chosen = this.hit(mx, my);
            this.pressSpace = chosen != null ? chosen.space : null;
            this.pressIndex = chosen != null ? chosen.index : -1;
            this.pressEntry = chosen != null ? chosen.entry : this.openRecipeAt(mx, my);
            this.pressX = mx;
            this.pressY = my;
            this.dragging = false;
            return true;
         }

         this.clearSelection();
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

            if (p.overFolderButton(mx, my)) {
               this.click();
               if (button == 0) {
                  Favorites.Folder made = Favorites.createFolder(Component.translatable("tei.favorites.folder.default").getString());
                  this.editFolder(made);
               }

               return true;
            }

            if (p.overUnpinAll(mx, my) && button == 0) {
               this.click();
               long now = System.currentTimeMillis();
               if (now - this.unpinAllArmedAt >= 3000L) {
                  this.unpinAllArmedAt = now;
                  return true;
               }

               this.unpinAllArmedAt = 0L;
               Favorites.clear();
               if (Screen.hasShiftDown()) {
                  PinnedRecipes.clear();
               }

               p.resetPage();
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
                           this.pressSpace = null;
                           this.pressIndex = -1;
                           this.pressEntry = r.entry();
                           this.pressX = mx;
                           this.pressY = my;
                           this.dragging = false;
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
                  GhostDrop.noteClick(screen, mx, my);
               }

               return false;
            } else if (!carried.isEmpty()) {
               return true;
            } else if (this.stackInteraction(h, b -> TeiKeys.matchesMouse(b, button))) {
               return true;
            } else if (Favorites.folderOf(h.entry.stack()) != null) {
               Favorites.Folder folder = Favorites.folderOf(h.entry);
               if (button == 0) {
                  this.pressSpace = h.space;
                  this.pressIndex = h.index;
                  this.pressEntry = h.entry;
                  this.pressX = mx;
                  this.pressY = my;
                  this.dragging = false;
               } else if (button == 1 && folder != null) {
                  this.click();
                  if (this.editor != null && this.editor.folder == folder) {
                     this.closeEditor();
                  } else {
                     this.editFolder(folder);
                  }
               } else if (folder != null && TeiKeys.matchesMouse(TeiKeys.FAVORITE, button)) {
                  this.pressUnpin(folder);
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
      if (this.active && !this.hidden && delta != 0.0 && this.completionBox != null && !this.completions.isEmpty()) {
         int[] b = this.completionBox;
         if (mx >= (double)b[0] && mx < (double)(b[0] + b[2]) && my >= (double)b[1] && my < (double)(b[1] + b[3])) {
            int max = Math.max(0, this.completions.size() - 8);
            this.completionScroll = Math.max(0, Math.min(max, this.completionScroll + (delta > 0.0 ? -1 : 1)));
            return true;
         }
      }

      if (this.active && !this.hidden && delta != 0.0) {
         for (ItemListOverlay.OpenRecipe r : this.openRecipes) {
            if (r.frame(mx, my) && r.display().mouseScrolled((mx - (double)r.x()) / (double)r.scale(), (my - (double)r.y()) / (double)r.scale(), delta)) {
               return true;
            }
         }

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
                  p.scrollTarget = Math.max(0.0, Math.min(p.maxScroll(), p.scrollTarget - delta * (double)TeiConfig.SMOOTH_SCROLL_RATE.get()));
                  return true;
               }

               if (p.scrolling()) {
                  int steps = (int)Math.max(1L, Math.round(Math.abs(delta)));
                  p.scroll(delta > 0.0 ? -steps : steps);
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
      return this.active && !this.hidden && (this.editor != null && this.editor.typing() || this.search != null && this.search.isFocused());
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

   private boolean shareHovered(@Nullable ItemListOverlay.Hit h) {
      ItemStack shared = h != null ? h.entry.stack() : this.openHover;
      if (shared == null && this.screen instanceof AbstractContainerScreen<?> acs && acs.hoveredSlot != null && acs.hoveredSlot.hasItem()) {
         shared = acs.hoveredSlot.getItem();
      }

      if (shared != null && !shared.isEmpty() && Favorites.folderOf(shared) == null) {
         shareToChat(shared);
         return true;
      } else {
         return false;
      }
   }

   private boolean mouseBind(double mx, double my, int button) {
      if (this.search == null) {
         return false;
      } else if (TeiKeys.matchesMouse(TeiKeys.FOCUS_SEARCH, button) && this.search.isVisible()) {
         this.setSearchFocused(!this.search.isFocused());
         return true;
      } else if (TeiKeys.matchesMouse(TeiKeys.CLEAR_SEARCH, button) && !this.query.isEmpty()) {
         this.search.setValue("");
         return true;
      } else if (TeiKeys.matchesMouse(TeiKeys.TOGGLE_CHEAT_MODE, button)) {
         toggleCheatMode();
         return true;
      } else if (TeiKeys.matchesMouse(TeiKeys.NEXT_PAGE, button) && this.pageKey(1)
         || TeiKeys.matchesMouse(TeiKeys.PREVIOUS_PAGE, button) && this.pageKey(-1)
         || TeiKeys.matchesMouse(TeiKeys.SHARE_TO_CHAT, button) && this.shareHovered(this.hit(mx, my))) {
         return true;
      } else if (TeiKeys.matchesMouse(TeiKeys.DISPLAY_ALL_RECIPES, button) && !(this.screen instanceof RecipeScreen)) {
         List<dev.lorp.tei.api.TeiCategory> cats = IndexManager.get().categories();
         return !cats.isEmpty() && RecipeScreen.openAll(cats.getFirst());
      } else {
         return false;
      }
   }

   public boolean keyPressed(int key, int scan, int mods) {
      if (!this.active) {
         return false;
      } else if (!this.hidden && this.editor != null && this.editor.keyPressed(key, scan, mods)) {
         if (this.editor != null && this.editor.closed()) {
            this.editor = null;
         }

         return true;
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
               if (this.completionSel < this.completionScroll) {
                  this.completionScroll = this.completionSel;
               } else if (this.completionSel >= this.completionScroll + 8) {
                  this.completionScroll = this.completionSel - 7;
               }

               return true;
            } else if (key == 256) {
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
         if (TeiKeys.matches(TeiKeys.SHARE_TO_CHAT, key, scan) && this.shareHovered(h)) {
            return true;
         }

         if (h != null && !h.entry.display() && Cheats.isCheatMode() && TeiConfig.CHEAT_TO_HOTBAR.get()) {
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

   private static void shareToChat(ItemStack stack) {
      String name = ModIngredientStacks.hoverName(stack).getString();
      Minecraft mc = Minecraft.getInstance();
      mc.setScreen(new ChatScreen("[" + name + "] "));
   }

   public boolean charTyped(char c, int mods) {
      if (!this.searchFocused()) {
         return false;
      } else if (this.editor != null && this.editor.charTyped(c, mods)) {
         return true;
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

   public record EffectPlacement(boolean hidden, @Nullable Boolean compact, @Nullable Integer horizontalOffset) {
   }

   private record FavoritePage(List<ItemListOverlay.OpenRecipe> recipes, int rowShift, int itemStart, @Nullable ItemListOverlay.Flow flow) {
   }

   private record Flow(int[] xs, int[] ys, List<ItemListOverlay.OpenRecipe> recipes) {
      int at(double mx, double my) {
         for (int i = 0; i < this.xs.length; i++) {
            if (mx >= (double)this.xs[i] && mx < (double)(this.xs[i] + 18) && my >= (double)this.ys[i] && my < (double)(this.ys[i] + 18)) {
               return i;
            }
         }

         return -1;
      }

      int edge(double mx, double my) {
         int edge = 0;

         for (int i = 0; i < this.xs.length; i++) {
            if (my >= (double)(this.ys[i] + 18) || my >= (double)this.ys[i] && mx >= (double)(this.xs[i] + 9)) {
               edge = i + 1;
            }
         }

         return edge;
      }
   }

   @FunctionalInterface
   private interface CellVisitor {
      void visit(int index, int cx, int cy);
   }

   private record Hit(ItemListOverlay.Space space, int index, Favorites.Entry entry, byte kind, int groupSize) {
   }

   private static final class IndexView implements ItemListOverlay.Source {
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

   private record OpenRecipe(Favorites.Entry entry, TeiDisplay display, int x, int y, float scale, boolean unlocked) {
      boolean frame(double mx, double my) {
         return mx >= (double)this.left() && mx < (double)this.right() && my >= (double)this.top() && my < (double)this.bottom();
      }

      int left() {
         return this.x + (int)Math.floor(((float)(this.display.bounds()[0] - 4) * this.scale));
      }

      int top() {
         return this.y + (int)Math.floor(((float)(this.display.bounds()[1] - 4) * this.scale));
      }

      int right() {
         int[] b = this.display.bounds();
         return this.x + (int)Math.ceil(((float)(b[0] + b[2] + 4) * this.scale));
      }

      int bottom() {
         int[] b = this.display.bounds();
         return this.y + (int)Math.ceil(((float)(b[1] + b[3] + 4) * this.scale));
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
      private final PageAnchor anchor = new PageAnchor();
      private boolean held;
      @Nullable
      private Favorites.Entry heldRecipe;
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
            this.resetPage();
         }
      }

      void cycle(int amount) {
         int n = this.pages().size();
         if (n != 0) {
            this.sidebarPage = Math.floorMod(this.sidebarPage + amount, n);
            this.resetPage();
         }
      }

      boolean isSearch() {
         return this.side == ItemListOverlay.this.searchSide;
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
            ItemListOverlay.Space end = this.spaces.getLast();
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
               this.scrollTarget = Math.max(0.0, Math.min(this.maxScroll(), this.scrollTarget + (double)(delta * 18)));
            } else {
               int total = this.totalPages();
               if (total > 1) {
                  this.page = Math.floorMod(this.page + delta, total);
                  this.holdPage();
               }
            }
         }
      }

      void turnPage(int delta) {
         if (this.scrolling() && this.space != null) {
            this.scrollTarget = Math.max(0.0, Math.min(this.maxScroll(), this.scrollTarget + (double)(delta * this.space.th * 18)));
            if (delta > 0 && this.scrollTarget == this.scroll && this.scroll >= (double)this.maxScroll()) {
               this.scrollTarget = 0.0;
            }
         } else {
            this.page = Math.floorMod(this.page + delta, this.totalPages());
            this.holdPage();
         }
      }

      void resetPage() {
         this.page = 0;
         this.scroll = this.scrollTarget = 0.0;
         this.anchor.reset();
         this.held = false;
         this.heldRecipe = null;
      }

      private void holdPage() {
         if (this.space == null) {
            return;
         }

         this.held = true;
         this.heldRecipe = null;
         if (this.type() == TeiConfig.SidebarType.FAVORITES) {
            List<ItemListOverlay.FavoritePage> all = ItemListOverlay.this.favoritePages(this);
            if (this.page < all.size()) {
               ItemListOverlay.FavoritePage p = all.get(this.page);
               this.anchor.hold(p.itemStart());
               if (!p.recipes().isEmpty() && TeiConfig.RECIPE_PAGE_MODE.get() != TeiConfig.RecipePageMode.SINGLE) {
                  this.heldRecipe = p.recipes().getFirst().entry();
               }
            }
         } else {
            this.anchor.hold(this.page * this.space.pageSize);
         }
      }

      void keepPage() {
         if (this.type() == TeiConfig.SidebarType.FAVORITES) {
            if (this.held) {
               this.page = this.heldFavoritePage(ItemListOverlay.this.favoritePages(this));
            }
         } else if (this.size() > 0) {
            if (this.scrolling()) {
               double before = this.scrollTarget;
               this.scrollTarget = this.anchor.scroll(before, this.space.tw, this.maxScroll());
               if (this.scrollTarget != before) {
                  this.scroll = this.scrollTarget;
               }
            } else {
               this.page = this.anchor.page(this.space.pageSize, this.totalPages());
            }
         }
      }

      private int heldFavoritePage(List<ItemListOverlay.FavoritePage> all) {
         if (this.heldRecipe != null) {
            for (int i = 0; i < all.size(); i++) {
               if (all.get(i).recipes().stream().anyMatch(r -> r.entry() == this.heldRecipe)) {
                  return i;
               }
            }

            return Math.max(0, Math.min(this.page, all.size() - 1));
         }

         int at = 0;
         for (int i = 0; i < all.size(); i++) {
            if (all.get(i).itemStart() <= this.anchor.item()) {
               at = i;
            }
         }

         return at;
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

      boolean overFolderButton(double mx, double my) {
         return this.headerShown()
            && this.type() == TeiConfig.SidebarType.FAVORITES
            && this.space.tw > 4
            && mx >= (double)(this.space.tx + 54)
            && mx < (double)(this.space.tx + 70)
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
      @Nullable
      ItemListOverlay.Flow flow;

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
         return this.flow != null ? this.flow.xs().length : this.pageSize - this.shiftOffset();
      }

      boolean containsArea(double mx, double my) {
         return mx >= (double)this.tx && mx < (double)(this.tx + this.tw * 18) && my >= (double)this.ty && my < (double)(this.ty + this.th * 18);
      }

      int rawOffset(double mx, double my) {
         if (this.flow != null) {
            return this.flow.at(mx, my);
         }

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
         if (this.flow != null && off >= 0 && off < this.flow.xs().length) {
            return this.flow.xs()[off];
         }

         int t = 0;
         int y = this.rowShift;

         while (y < this.th && t + this.widths[y] <= off) {
            t += this.widths[y++];
         }

         return this.getX(off - t, Math.min(y, this.th - 1));
      }

      int rawY(int off) {
         if (this.flow != null && off >= 0 && off < this.flow.ys().length) {
            return this.flow.ys()[off];
         }

         int t = 0;
         int y = this.rowShift;

         while (y < this.th && t + this.widths[y] <= off) {
            t += this.widths[y++];
         }

         return this.getY(y);
      }

      int closestEdge(double mx, double my) {
         if (this.flow != null) {
            return this.flow.edge(mx, my);
         } else if (my < (double)(this.ty + this.rowShift * 18)) {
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

   private record StackKey(ItemStack stack) {
      @Override
      public boolean equals(Object o) {
         return o instanceof ItemListOverlay.StackKey(ItemStack other) && dev.lorp.tei.core.StackIdentity.same(this.stack, other);
      }

      @Override
      public int hashCode() {
         return dev.lorp.tei.core.StackIdentity.hash(this.stack);
      }
   }
}
