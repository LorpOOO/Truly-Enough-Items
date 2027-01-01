package dev.lorp.tei.client.gui;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.CategoryIcons;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.DefaultRecipes;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.History;
import dev.lorp.tei.client.PinnedRecipes;
import dev.lorp.tei.client.TagTooltip;
import dev.lorp.tei.client.TeiBind;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiKeys;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.TooltipHandler;
import dev.lorp.tei.client.transfer.FillButton;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientServices;
import dev.lorp.tei.plugin.vanilla.BiomeTagDisplay;
import dev.lorp.tei.plugin.vanilla.VanillaPlugin;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

public final class RecipeScreen extends Screen {
   private static final int RECIPE_PADDING = 10;
   private static final int DISPLAY_PADDING = 8;
   @Nullable
   private final Screen parent;
   private final Deque<RecipeScreen.Snapshot> history = new ArrayDeque<>();
   private final Deque<RecipeScreen.Snapshot> forwardHistory = new ArrayDeque<>();
   private int lastMx;
   private int lastMy;
   private List<RecipeGroup> groups;
   private int maxContentWidth;
   private final List<RecipeScreen.Tab> tabs = new ArrayList<>();
   private int tabPageSize = 6;
   private int tabPage;
   private int tab;
   private int page;
   private int minimumWidth = 176;
   private int backgroundWidth = 176;
   private int backgroundHeight = 200;
   private int x;
   private int y;
   private int buttonOff;
   private int tabOff;
   private List<RecipeScreen.Laid> currentPage = List.of();
   private double scrollAcc;
   @Nullable
   private RecipeScreen.Laid pressed;
   @Nullable
   private Favorites.Entry slotPress;
   @Nullable
   private TeiDisplay slotPressRecipe;
   @Nullable
   private TagKey<Item> slotPressTag;
   @Nullable
   private List<ItemStack> slotPressAlts;
   @Nullable
   private static List<Object> pickAlts;
   private static final String ALT_PREFIX = "alternatives/";
   @Nullable
   static ItemStack resolve;
   private static boolean openingResolve;
   private boolean resolveHovered;
   @Nullable
   private DisplayRenderer.Hover tooltipHover;
   @Nullable
   private RecipeScreen.Laid dragTarget;
   private boolean draggingOut;
   private double pressX;
   private double pressY;
   @Nullable
   private ItemStack hoveredStack;
   @Nullable
   private TeiDisplay hoveredOutputOf;
   @Nullable
   private ItemStack hoveredFluid;
   private static final int SIDEBAR_GAP = 6;
   @Nullable
   private net.minecraft.client.gui.components.EditBox pageInput;
   @Nullable
   private RecipeScreen.PinnedPanel pinned;
   @Nullable
   private TeiDisplay summaryRecipe;
   private int[] summaryBox;

   static List<RecipeScreen.ButtonType> pinnedButtons(TeiDisplay d) {
      List<RecipeScreen.ButtonType> out = new ArrayList<>();
      if (d.id() != null) {
         out.add(RecipeScreen.ButtonType.BOOKMARK);
      }

      if (DefaultRecipes.supports(d)) {
         if (TeiConfig.RECIPE_TREE_BUTTON.get()) {
            out.add(RecipeScreen.ButtonType.TREE);
         }

         if (TeiConfig.RECIPE_DEFAULT_BUTTON.get()) {
            out.add(RecipeScreen.ButtonType.DEFAULT);
         }
      }

      if (TeiConfig.RECIPE_FILL_BUTTON.get() && FillButton.shows(d)) {
         out.add(RecipeScreen.ButtonType.FILL);
      }

      return out;
   }

   @Nullable
   static List<Component> drawPinnedButton(GuiGraphics g, RecipeScreen.ButtonType t, TeiDisplay d, int dx, int dy, int bx, int by, int mx, int my) {
      boolean over = mx >= bx && mx < bx + 12 && my >= by && my < by + 12;
      int v = over ? 12 : 0;
      switch (t) {
         case BOOKMARK:
            boolean marked = Favorites.contains(new Favorites.Entry(bookmarkStack(d), d.id(), true));
            TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 60, ((marked ? 3 : 0) + (over ? 1 : 0)) * 12, 256, 256);
            return over ? List.of(Component.translatable(marked ? "tei.button.unbookmark" : "tei.button.bookmark")) : null;
         case TREE:
            TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 12, v + (RecipeTreeScreen.isGoal(d) ? 36 : 0), 256, 256);
            return over ? List.of(Component.translatable("tei.button.tree")) : null;
         case DEFAULT:
            DefaultRecipes.Status st = DefaultRecipes.status(d);

            v += switch (st) {
               case EMPTY -> 0;
               case PARTIAL -> 60;
               case FULL -> 36;
            };
            TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 24, v, 256, 256);
            return over ? heartTooltip(st, d) : null;
         case SCREENSHOT:
         default:
            return null;
         case FILL:
            return FillButton.render(g, d, dx, dy, bx, by, over, mx, my);
      }
   }

   static void clickPinnedButton(RecipeScreen.ButtonType t, TeiDisplay d, @Nullable Screen from) {
      Minecraft mc = Minecraft.getInstance();
      if (t == RecipeScreen.ButtonType.FILL) {
         FillButton.click(d);
      } else {
         mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
         switch (t) {
            case BOOKMARK:
               Favorites.toggle(new Favorites.Entry(bookmarkStack(d), d.id(), true));
               break;
            case TREE:
               RecipeTreeScreen.setGoal(d, firstOutput(d));
               mc.setScreen(new RecipeTreeScreen(from));
               break;
            case DEFAULT:
               DefaultRecipes.toggle(d);
         }
      }
   }

   public static void toggleRecipeBookmark(TeiDisplay d) {
      if (d.id() != null) {
         Favorites.toggle(new Favorites.Entry(bookmarkStack(d), d.id(), true));
      }
   }

   @Nullable
   Screen parentScreen() {
      return this.parent;
   }

   private RecipeScreen(@Nullable Screen parent, List<RecipeGroup> groups) {
      super(Component.translatable("tei.recipes.title"));
      this.parent = parent;
      this.groups = groups;
   }

   public static boolean openAlternatives(List<ItemStack> stacks, @Nullable List<Object> treeAlts) {
      List<ItemStack> distinct = new ArrayList<>();
      for (ItemStack st : dev.lorp.tei.client.HiddenStacks.visible(stacks)) {
         if (!st.isEmpty() && distinct.stream().noneMatch(o -> dev.lorp.tei.core.StackIdentity.same(o, st))) {
            distinct.add(st.copyWithCount(1));
         }
      }

      if (distinct.size() < 2) {
         return false;
      }

      Component note = Component.translatable("tei.recipes.alternatives", distinct.size());
      TeiDisplay page = VanillaPlugin.tagDisplay(TrulyEnoughItems.id(ALT_PREFIX + 0), List.copyOf(distinct), note);
      boolean ok = show(List.of(new RecipeGroup(VanillaPlugin.TAGS, List.of(page))), null);
      pickAlts = ok ? treeAlts : null;
      return ok;
   }

   private static boolean isAlternatives(@Nullable TeiDisplay d) {
      return d != null && d.id() != null && d.id().getNamespace().equals(TrulyEnoughItems.MOD_ID) && d.id().getPath().startsWith(ALT_PREFIX);
   }

   public static boolean open(ItemStack shown, boolean uses) {
      pickAlts = null;
      if (shown.isEmpty()) {
         return false;
      } else {
         uses |= dev.lorp.tei.client.MobIngredients.isMob(shown);
         History.addLookup(shown);
         RecipeIndex index = IndexManager.get();
         List<TeiDisplay> list = new ArrayList<>();
         for (TeiDisplay d : uses ? index.usesOf(shown) : index.recipesFor(shown)) {
            if (!d.hasRows()) {
               list.add(d);
            } else if (index.isVisible(d)) {
               list.addAll(d.rowsFor(shown, uses));
            }
         }

         addFluidContents(list, shown, uses, index);
         Object key = uses ? null : dev.lorp.tei.core.TreeKey.of(shown);
         Predicate<TeiDisplay> isDefault = key == null ? null : d -> DefaultRecipes.isDefaultFor(d, key);
         return show(forLookup(group(list, index, isDefault), shown, uses), null);
      }
   }

   private static List<RecipeGroup> forLookup(List<RecipeGroup> groups, ItemStack shown, boolean uses) {
      List<RecipeGroup> out = new ArrayList<>(groups.size());
      for (RecipeGroup g : groups) {
         if (g.ready()) {
            List<TeiDisplay> list = forLookupList(g.displays(), shown, uses);
            out.add(list == g.displays() ? g : new RecipeGroup(g.category(), List.copyOf(list)));
         } else {
            out.add(g.later(list -> forLookupList(list, shown, uses)));
         }
      }

      return out;
   }

   private static List<TeiDisplay> forLookupList(List<TeiDisplay> displays, ItemStack shown, boolean uses) {
      List<TeiDisplay> list = new ArrayList<>(displays);
      Set<TeiDisplay> narrowed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
      for (int i = 0; i < list.size(); i++) {
         TeiDisplay d = list.get(i);
         TeiDisplay n = d.forLookup(shown, uses);
         if (n != d) {
            list.set(i, n);
            narrowed.add(n);
         }
      }

      if (narrowed.isEmpty()) {
         return displays;
      }

      Set<List<Object>> contents = new HashSet<>();
      narrowed.forEach(n -> contents.add(contents(n)));
      list.removeIf(d -> !narrowed.contains(d) && contents.contains(contents(d)));
      return list;
   }

   private static List<Object> contents(TeiDisplay d) {
      List<Object> out = new ArrayList<>();
      for (TeiSlot s : d.slots()) {
         if (!s.stacks().isEmpty()) {
            Set<Object> stacks = new HashSet<>();
            for (ItemStack st : s.stacks()) {
               stacks.add(List.of(st.getItem(), st.getComponentsPatch(), st.getCount()));
            }

            out.add(List.of(s.role(), stacks));
         }
      }

      return out;
   }

   public static boolean openResolve(ItemStack stack, @Nullable TeiDisplay current) {
      openingResolve = true;
      resolve = stack.copyWithCount(1);

      boolean var8;
      try {
         boolean ok = open(stack, false);
         if (!ok) {
            resolve = null;
         } else if (current != null && Minecraft.getInstance().screen instanceof RecipeScreen rs) {
            rs.focus(current);
         }

         var8 = ok;
      } finally {
         openingResolve = false;
      }

      return var8;
   }

   private void finishResolve(@Nullable TeiDisplay recipe) {
      if (resolve != null) {
         RecipeTreeScreen.setResolution(dev.lorp.tei.core.TreeKey.of(resolve), recipe);
      }

      resolve = null;
      this.minecraft.setScreen(this.parent);
   }

   @Nullable
   private TagKey<Item> hoveredTag() {
      return this.tooltipHover != null && this.tooltipHover.slot() != null ? TagTooltip.find(this.tooltipHover.slot().stacks()) : null;
   }

   public static boolean openTag(TagKey<Item> tag) {
      ResourceLocation id = TrulyEnoughItems.id("tag/" + tag.location().getNamespace() + "/" + tag.location().getPath());
      TeiDisplay d = IndexManager.get().byRecipeId(id);
      return d != null && show(group(tagPages(d, id), IndexManager.get()), d);
   }

   private static List<TeiDisplay> tagPages(TeiDisplay first, ResourceLocation id) {
      String prefix = id.getPath() + "/";
      List<TeiDisplay> out = new ArrayList<>();

      for (TeiDisplay o : IndexManager.get().inCategory(first.category())) {
         ResourceLocation oid = o.id();
         if (oid != null && oid.getNamespace().equals(id.getNamespace())) {
            String p = oid.getPath();
            if (p.equals(id.getPath()) || p.startsWith(prefix) && p.substring(prefix.length()).chars().allMatch(Character::isDigit)) {
               out.add(o);
            }
         }
      }

      return out.isEmpty() ? List.of(first) : out;
   }

   public static boolean openTagUses(TagKey<Item> tag) {
      Set<Item> items = new HashSet<>();
      BuiltInRegistries.ITEM.getTagOrEmpty(tag).forEach(h -> items.add((Item)h.value()));
      if (items.isEmpty()) {
         return false;
      } else {
         RecipeIndex index = IndexManager.get();
         List<TeiDisplay> uses = new ArrayList<>();

         for (TeiDisplay d : index.usesOf(new ItemStack((ItemLike)items.iterator().next()))) {
            for (TeiSlot s : d.slots()) {
               if (s.role() != TeiSlot.Role.OUTPUT && s.stacks().size() == items.size() && s.stacks().stream().allMatch(st -> items.contains(st.getItem()))) {
                  uses.add(d);
                  break;
               }
            }
         }

         return !uses.isEmpty() && show(group(uses, index), null);
      }
   }

   public static boolean openFluidTag(TagKey<Fluid> tag) {
      ResourceLocation id = TrulyEnoughItems.id(VanillaPlugin.fluidTagPath(tag.location()));
      TeiDisplay d = IndexManager.get().byRecipeId(id);
      return d != null && show(group(tagPages(d, id), IndexManager.get()), d);
   }

   public static boolean openFluidTagUses(TagKey<Fluid> tag) {
      Set<Fluid> fluids = new HashSet<>(TeiTags.fluidValues(tag));
      if (fluids.isEmpty()) {
         return false;
      } else {
         RecipeIndex index = IndexManager.get();
         List<TeiDisplay> uses = new ArrayList<>();

         for (TeiDisplay d : index.visibleDisplays()) {
            for (List<TeiFluidStack> in : d.fluidInputs()) {
               if (tag.equals(TagTooltip.findFluid(in))) {
                  uses.add(d);
                  break;
               }
            }
         }

         return !uses.isEmpty() && show(group(uses, index), null);
      }
   }

   public static boolean openBiome(ResourceLocation biome) {
      return openBiomeTags(d -> d.biomes().contains(biome));
   }

   public static boolean openBiomes(List<ResourceLocation> biomes) {
      if (biomes.isEmpty()) {
         return false;
      }

      Set<ResourceLocation> wanted = Set.copyOf(biomes);
      return openBiomeTags(d -> d.biomes().size() == wanted.size() && wanted.containsAll(d.biomes()))
         || show(List.of(new RecipeGroup(VanillaPlugin.TAGS, List.of(BiomeTagDisplay.untagged(biomes)))), null);
   }

   private static boolean openBiomeTags(Predicate<BiomeTagDisplay> wanted) {
      RecipeIndex index = IndexManager.get();
      List<TeiDisplay> pages = new ArrayList<>();

      for (TeiDisplay d : index.inCategory(VanillaPlugin.TAGS)) {
         if (d instanceof BiomeTagDisplay b && wanted.test(b)) {
            pages.add(d);
         }
      }

      return !pages.isEmpty() && show(groupRaw(pages, index), null);
   }

   public static boolean openAll(TeiCategory focus) {
      RecipeIndex index = IndexManager.get();
      List<RecipeGroup> groups = group(index.visibleDisplays(), index);
      int tab = 0;

      for (int i = 0; i < groups.size(); i++) {
         if (groups.get(i).category() == focus) {
            tab = i;
            break;
         }
      }

      if (!show(groups, null, tab)) {
         return false;
      }

      if (Minecraft.getInstance().screen instanceof RecipeScreen rs) {
         rs.setPage(tab / Math.max(1, rs.tabPageSize), tab, 0);
      }

      return true;
   }

   public static boolean openCategory(TeiCategory category) {
      return show(group(IndexManager.get().inCategory(category), IndexManager.get()), null);
   }

   public static boolean openDisplays(List<TeiDisplay> displays) {
      return show(group(displays, IndexManager.get()), null);
   }

   public static boolean openPinned(ResourceLocation recipe, ItemStack fallback) {
      TeiDisplay d = IndexManager.get().byRecipeId(recipe);
      return d == null ? open(fallback, false) : show(forLookup(group(List.of(d), IndexManager.get()), fallback, false), d);
   }

   private static void addFluidContents(List<TeiDisplay> list, ItemStack shown, boolean uses, RecipeIndex index) {
      if (TeiConfig.LOOKUP_FLUID_CONTENTS.get()) {
         Fluid fluid = dev.lorp.tei.client.FluidIngredients.containedFluid(shown);
         if (fluid != null) {
            ItemStack carrier;
            try {
               carrier = dev.lorp.tei.client.FluidIngredients.stack(fluid);
            } catch (Throwable e) {
               return;
            }

            Set<TeiDisplay> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            seen.addAll(list);

            for (TeiDisplay d : uses ? index.usesOf(carrier) : index.recipesFor(carrier)) {
               if (seen.add(d)) {
                  list.add(d);
               }
            }
         }
      }
   }

   private static List<RecipeGroup> group(List<TeiDisplay> displays, RecipeIndex index) {
      return group(displays, index, null);
   }

   private static List<RecipeGroup> group(List<TeiDisplay> displays, RecipeIndex index, @Nullable Predicate<TeiDisplay> first) {
      List<RecipeGroup> grouped = groupRaw(displays, index);
      List<RecipeGroup> out = new ArrayList<>(grouped.size());
      RecipeSorting sorting = new RecipeSorting(first);
      boolean later = grouped.size() > 1 && displays.size() > PREPARED_AT_ONCE;

      for (RecipeGroup g : grouped) {
         if (later) {
            if (RecipeFilters.anyShown(g.displays())) {
               out.add(g.later(list -> refined(g.category(), list, sorting)));
            }
         } else {
            List<TeiDisplay> l = refined(g.category(), g.displays(), sorting);
            if (!l.isEmpty()) {
               out.add(l == g.displays() ? g : new RecipeGroup(g.category(), List.copyOf(l)));
            }
         }
      }

      return out;
   }

   private static final int PREPARED_AT_ONCE = 1000;

   private static List<TeiDisplay> refined(TeiCategory category, List<TeiDisplay> displays, RecipeSorting sorting) {
      List<TeiDisplay> l = RecipeFilters.filterHidden(displays);
      return isTagCategory(category) || INFO_ID.equals(category.id()) ? l : sorting.sort(RecipeFilters.merge(l));
   }

   private static final ResourceLocation INFO_ID = TrulyEnoughItems.id("information");

   private static List<RecipeGroup> groupRaw(List<TeiDisplay> displays, RecipeIndex index) {
      Map<TeiCategory, List<TeiDisplay>> map = new LinkedHashMap<>();

      for (TeiCategory c : index.categories()) {
         if (!TeiConfig.isHidden(c.id())) {
            map.put(c, new ArrayList<>());
         }
      }

      for (TeiDisplay d : displays) {
         List<TeiDisplay> l = map.get(d.category());
         if (l != null && index.isVisible(d)) {
            l.add(d);
         }
      }

      List<RecipeGroup> out = new ArrayList<>();
      List<RecipeGroup> tags = new ArrayList<>();
      map.forEach((cx, lx) -> {
         if (!lx.isEmpty()) {
            (showsLast(cx) ? tags : out).add(new RecipeGroup(cx, java.util.Collections.unmodifiableList(lx)));
         }
      });
      tags.sort(java.util.Comparator.comparingInt(g -> DROPS_LAST.contains(g.category().id()) ? 1 : 0));
      out.addAll(tags);
      return out;
   }

   private static final java.util.Set<ResourceLocation> DROPS_LAST = java.util.Set.of(TrulyEnoughItems.id("block_loot"), TrulyEnoughItems.id("plant_loot"));

   private static final java.util.Set<ResourceLocation> SHOWN_LAST = java.util.Set.of(
      ResourceLocation.withDefaultNamespace("anvil"),
      TrulyEnoughItems.id("world_interaction"),
      TrulyEnoughItems.id("block_loot"),
      TrulyEnoughItems.id("plant_loot")
   );

   private static boolean showsLast(TeiCategory c) {
      dev.lorp.tei.api.TeiMenus.Menu m = dev.lorp.tei.api.TeiMenus.get(c.id());
      if (m != null && m.last() != null) {
         return m.last();
      }

      return isTagCategory(c) || SHOWN_LAST.contains(c.id());
   }

   private static List<ItemStack> workstations(TeiCategory c) {
      return dev.lorp.tei.client.HiddenStacks.visible(c.workstations());
   }

   private static boolean isTagCategory(TeiCategory c) {
      return c == VanillaPlugin.TAGS || c.id().getPath().equals("tags") || c.id().getPath().equals("tag");
   }

   private static boolean show(List<RecipeGroup> groups, @Nullable TeiDisplay focus) {
      return show(groups, focus, 0);
   }

   private static boolean show(List<RecipeGroup> groups, @Nullable TeiDisplay focus, int tab) {
      if (groups.isEmpty()) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         RecipeScreen rs;
         if (mc.screen instanceof RecipeScreen cur) {
            cur.history.push(cur.snapshot());
            trimHistory(cur.history);
            cur.forwardHistory.clear();
            cur.groups = groups;
            cur.tabPage = 0;
            cur.tab = tab;
            cur.page = 0;
            cur.currentPage = List.of();
            cur.rebuild();
            rs = cur;
         } else {
            if (!openingResolve) {
               resolve = null;
            }

            rs = new RecipeScreen(mc.screen, groups);
            rs.tab = tab;
            mc.setScreen(rs);
         }

         if (focus != null) {
            rs.focus(focus);
         }

         return true;
      }
   }

   private void rebuild() {
      this.init(Minecraft.getInstance(), this.width, this.height);
      ItemListOverlay.INSTANCE.init(this);
   }

   protected void init() {
      this.closePageInput(false);
      this.pinned = null;
      TeiDisplay top = this.currentPage.isEmpty() ? null : this.currentPage.getFirst().d;
      this.minimumWidth = Math.max(TeiConfig.MINIMUM_RECIPE_SCREEN_WIDTH.get(), 56);
      this.backgroundWidth = this.minimumWidth;
      this.backgroundHeight = Math.min(TeiConfig.MAXIMUM_RECIPE_SCREEN_HEIGHT.get(), this.height - 52 - TeiConfig.VERTICAL_MARGIN.get());
      this.x = (this.width - this.backgroundWidth) / 2;
      this.y = (this.height - this.backgroundHeight) / 2 + 1;
      this.tabPageSize = (this.minimumWidth - 32) / 24;
      this.tabs.clear();

      for (RecipeGroup g : this.groups) {
         this.tabs.add(new RecipeScreen.Tab(g));
      }

      this.maxContentWidth = Math.max(this.minimumWidth - 16, this.width - 2 * (23 + SIDEBAR_GAP) - 16 - 8);
      if (!this.tabs.isEmpty()) {
         this.tabs.get(Mth.clamp(this.tab, 0, this.tabs.size() - 1)).load();
      }

      int needed = 0;

      for (RecipeScreen.Tab t : this.tabs) {
         needed = Math.max(needed, t.neededHeight());
      }

      this.growTo(needed);

      for (RecipeScreen.Tab t : this.tabs) {
         t.bake(this.backgroundHeight, this.maxContentWidth);
      }

      if (top != null && this.tab < this.tabs.size()) {
         List<List<RecipeScreen.Laid>> pages = this.tabs.get(this.tab).pages;
         for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).stream().anyMatch(l -> l.d == top)) {
               this.page = i;
               break;
            }
         }
      }

      this.setPage(this.tabPage, this.tab, this.page);
      this.prewarm();
   }

   private boolean growTo(int needed) {
      int to = Math.max(this.backgroundHeight, Math.min(needed, this.height - 52));
      if (to == this.backgroundHeight) {
         return false;
      }

      this.backgroundHeight = to;
      this.y = (this.height - this.backgroundHeight) / 2 + 1;
      return true;
   }

   private boolean prepare(RecipeScreen.Tab t) {
      if (t.loaded()) {
         return false;
      }

      t.load();
      if (this.growTo(t.neededHeight())) {
         for (RecipeScreen.Tab o : this.tabs) {
            o.bake(this.backgroundHeight, this.maxContentWidth);
         }
      } else {
         t.bake(this.backgroundHeight, this.maxContentWidth);
      }

      return true;
   }

   private static void trimHistory(Deque<RecipeScreen.Snapshot> h) {
      while (h.size() > 64) {
         h.removeLast();
      }
   }

   private static final java.util.concurrent.atomic.AtomicInteger PREWARM_TOKEN = new java.util.concurrent.atomic.AtomicInteger();
   private static final java.util.concurrent.ExecutorService PREWARM_POOL = prewarmPool();

   private static java.util.concurrent.ExecutorService prewarmPool() {
      int n = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
      java.util.concurrent.ThreadPoolExecutor pool = new java.util.concurrent.ThreadPoolExecutor(
         n, n, 30L, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "TEI Recipe Page Loader");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
         }
      );
      pool.allowCoreThreadTimeOut(true);
      return pool;
   }

   private void prewarm() {
      int token = PREWARM_TOKEN.incrementAndGet();
      List<List<RecipeScreen.Laid>> order = new ArrayList<>();
      if (!this.tabs.isEmpty()) {
         RecipeScreen.Tab cur = this.tabs.get(this.tab);
         int n = cur.pages.size();

         for (int i = 0; i < n; i++) {
            int k = i == 0 ? 0 : ((i & 1) == 1 ? (i + 1) / 2 : -(i / 2));
            order.add(cur.pages.get(Math.floorMod(this.page + k, n)));
         }

         for (RecipeScreen.Tab t : this.tabs) {
            if (t != cur) {
               order.addAll(t.pages);
            }
         }
      }

      java.util.concurrent.ConcurrentLinkedQueue<List<TeiDisplay>> queue = new java.util.concurrent.ConcurrentLinkedQueue<>();
      for (List<RecipeScreen.Laid> page : order) {
         queue.add(page.stream().map(l -> l.d).toList());
      }

      java.util.concurrent.ConcurrentLinkedQueue<List<TeiDisplay>> old = PREWARM_QUEUE.getAndSet(queue);
      if (old != null) {
         old.clear();
      }

      for (int w = 0; w < PREWARM_WORKERS && !queue.isEmpty(); w++) {
         PREWARM_POOL.execute(() -> {
            List<TeiDisplay> ds;
            while (PREWARM_TOKEN.get() == token && (ds = queue.poll()) != null) {
               for (TeiDisplay d : ds) {
                  if (PREWARM_TOKEN.get() != token) {
                     queue.clear();
                     return;
                  }

                  try {
                     for (dev.lorp.tei.api.TeiSlot sl : List.copyOf(d.slots())) {
                        if (sl.stacks().size() > 1 && TagTooltip.find(sl.stacks()) == null) {
                           TagTooltip.list(sl.stacks());
                        }
                     }
                  } catch (Throwable ignored) {
                  }
               }
            }
         });
      }
   }

   private static final int PREWARM_WORKERS = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
   private static final java.util.concurrent.atomic.AtomicReference<java.util.concurrent.ConcurrentLinkedQueue<List<TeiDisplay>>> PREWARM_QUEUE =
      new java.util.concurrent.atomic.AtomicReference<>();

   public static void cancelPrewarm() {
      PREWARM_TOKEN.incrementAndGet();
      java.util.concurrent.ConcurrentLinkedQueue<List<TeiDisplay>> q = PREWARM_QUEUE.getAndSet(null);
      if (q != null) {
         q.clear();
      }
   }

   private void setRecipePageWidth(int w) {
      if ((w & 1) == 1) {
         w++;
      }

      this.backgroundWidth = w;
      this.x = (this.width - this.backgroundWidth) / 2;
      this.buttonOff = (this.backgroundWidth - this.minimumWidth) / 2;
      this.tabOff = this.buttonOff + (this.minimumWidth - 32) % 24 / 2;
   }

   private void setPage(int tp, int t, int p) {
      if (!this.tabs.isEmpty()) {
         boolean snap = tp == this.tabPage && t != this.tab;
         this.tab = wrap(t, this.tabs.size());
         if (snap) {
            tp = this.tab / this.tabPageSize;
         }

         this.tabPage = wrap(tp, (this.tabs.size() - 1) / this.tabPageSize + 1);
         RecipeScreen.Tab cur = this.tabs.get(this.tab);
         boolean fresh = this.prepare(cur);
         this.page = wrap(p, Math.max(1, cur.pages.size()));
         int oldWidth = this.backgroundWidth;
         this.setRecipePageWidth(Math.max(this.minimumWidth - 16, cur.width) + 16);
         if (this.backgroundWidth != oldWidth && this.minecraft != null && this.minecraft.screen == this) {
            ItemListOverlay.INSTANCE.init(this);
         }

         this.currentPage = this.page < cur.pages.size() ? cur.pages.get(this.page) : List.of();
         int off = 0;
         int reserve = 0;

         for (RecipeScreen.Laid l : this.currentPage) {
            l.settleFill();
            reserve = Math.max(reserve, l.scaled(l.rightWidth));
         }

         int columns = 1;

         for (RecipeScreen.Laid l : this.currentPage) {
            columns = Math.max(columns, l.col + 1);
         }

         if (columns <= 1) {
            for (RecipeScreen.Laid l : this.currentPage) {
               l.place(this.x + 8, this.y + 37 + off, this.backgroundWidth - 16, reserve);
               off += l.sh() + 10;
            }
         } else {
            int span = columns * cur.columnWidth + (columns - 1) * COLUMN_GAP;
            int left = this.x + 8 + Math.max(0, (this.backgroundWidth - 16 - span) / 2);
            int[] offs = new int[columns];

            for (RecipeScreen.Laid l : this.currentPage) {
               l.place(left + l.col * (cur.columnWidth + COLUMN_GAP), this.y + 37 + offs[l.col], cur.columnWidth, reserve);
               offs[l.col] += l.sh() + 10;
            }
         }

         if (fresh) {
            this.prewarm();
         }
      }
   }

   private void focus(TeiDisplay d) {
      for (int i = 0; i < this.tabs.size(); i++) {
         RecipeScreen.Tab t = this.tabs.get(i);
         if (!t.loaded() && t.category == d.category()) {
            this.prepare(t);
         }

         List<List<RecipeScreen.Laid>> pages = t.pages;

         for (int j = 0; j < pages.size(); j++) {
            for (RecipeScreen.Laid l : pages.get(j)) {
               if (l.d == d || l.d.category() == d.category() && l.d.id() != null && l.d.id().equals(d.id())) {
                  this.setPage(this.tabPage, i, j);
                  return;
               }
            }
         }
      }
   }

   private static int wrap(int v, int size) {
      if (v >= size) {
         return 0;
      } else {
         return v < 0 ? size - 1 : v;
      }
   }

   public static int verticalRecipeSpace(TeiCategory category) {
      try {
         int screenHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
         int bg = Math.min(TeiConfig.MAXIMUM_RECIPE_SCREEN_HEIGHT.get(), screenHeight - 52 - TeiConfig.VERTICAL_MARGIN.get());
         int space = bg - 46;
         if (location() == TeiConfig.SidebarSide.BOTTOM && !workstations(category).isEmpty()) {
            space -= 23;
         }

         return space;
      } catch (Throwable var4) {
         return Integer.MAX_VALUE;
      }
   }

   private static TeiConfig.SidebarSide location() {
      TeiConfig.SidebarSide s = TeiConfig.WORKSTATION_LOCATION.get();
      return s == TeiConfig.SidebarSide.TOP ? TeiConfig.SidebarSide.NONE : s;
   }

   private static TeiConfig.SidebarSide resolveLocation() {
      TeiConfig.SidebarSide s = location();
      return s == TeiConfig.SidebarSide.NONE ? TeiConfig.SidebarSide.LEFT : s;
   }

   private int resolveOffset() {
      return resolve == null ? 0 : 23;
   }

   private int maxWorkstations() {
      return switch (location()) {
         case LEFT, RIGHT -> (this.backgroundHeight - this.resolveOffset() - 18) / 18;
         case BOTTOM -> (this.backgroundWidth - this.resolveOffset() - 18) / 18;
         default -> 0;
      };
   }

   private int[] workstationPos(int i) {
      int offset = 0;
      if (i == -1) {
         i = 0;
         offset = -this.resolveOffset();
      }
      return switch (i == 0 && offset != 0 ? resolveLocation() : location()) {
         case LEFT -> new int[]{this.x - 18, this.y + 9 + this.resolveOffset() + i * 18 + offset};
         case RIGHT -> new int[]{this.x + this.backgroundWidth, this.y + 9 + this.resolveOffset() + i * 18 + offset};
         case BOTTOM -> new int[]{this.x + 5 + this.resolveOffset() + i * 18 + offset, this.y + this.backgroundHeight - 23};
         default -> new int[]{-1000, -1000};
      };
   }

   public int panelLeft() {
      boolean left = location() == TeiConfig.SidebarSide.LEFT || resolve != null && resolveLocation() == TeiConfig.SidebarSide.LEFT;
      return this.x - (left ? 23 : 0) - 6;
   }

   public int panelRight() {
      return this.x + this.backgroundWidth + (location() == TeiConfig.SidebarSide.RIGHT ? 23 : 0) + 6;
   }

   public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
   }

   public void render(GuiGraphics g, int mx, int my, float pt) {
      dev.lorp.tei.client.SmoothTextures.draw(() -> this.renderContents(g, mx, my, pt));
   }

   private void renderContents(GuiGraphics g, int mx, int my, float pt) {
      this.renderTransparentBackground(g);
      this.lastMx = mx;
      this.lastMy = my;
      this.hoveredStack = null;
      this.hoveredOutputOf = null;
      this.hoveredFluid = null;
      this.tooltipHover = null;
      List<Component> tooltip = null;
      long tick = dev.lorp.tei.client.CycleClock.tick();
      if (!this.tabs.isEmpty()) {
         int tp = this.tabPage * this.tabPageSize;

         for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
               TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, this.x, this.y, this.backgroundWidth, this.backgroundHeight, 0, 0, 4, 1);
            }

            int off = 0;

            for (int i = tp; i < this.tabs.size() && i < tp + this.tabPageSize; off++) {
               if (i == this.tab == (pass == 1)) {
                  int s = i == this.tab ? 2 : 0;
                  TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, this.x + this.tabOff + off * 24 + 16, this.y - 24 - s, 24, 27 + s, i == this.tab ? 9 : 18, 0, 4, 1);
                  int var10002 = this.x + this.tabOff + off * 24 + 20;
                  int var10003 = this.y - 20;
                  CategoryIcons.draw(g, this.tabs.get(i).category, var10002, var10003 - s);
               }

               i++;
            }
         }

         TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, this.x + 19 + this.buttonOff, this.y + 5, this.minimumWidth - 38, 12, 0, 16, 3, 6);
         TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, this.x + 19 + this.buttonOff, this.y + 19, this.minimumWidth - 38, 12, 0, 16, 3, 6);
         boolean multiTabPages = this.tabs.size() > this.tabPageSize;
         int tabExtra = (this.minimumWidth - 32) % 24 / 2;
         this.arrow(g, this.x + 2 + this.buttonOff + tabExtra, this.y - 18, 0, mx, my, multiTabPages);
         this.arrow(g, this.x + this.minimumWidth - 14 + this.buttonOff - tabExtra, this.y - 18, 12, mx, my, multiTabPages);
         this.arrow(g, this.x + 5 + this.buttonOff, this.y + 5, 0, mx, my, this.tabs.size() > 1);
         this.arrow(g, this.x + this.minimumWidth - 17 + this.buttonOff, this.y + 5, 12, mx, my, this.tabs.size() > 1);
         RecipeScreen.Tab cur = this.tabs.get(this.tab);
         this.arrow(g, this.x + 5 + this.buttonOff, this.y + 19, 0, mx, my, cur.pages.size() > 1);
         this.arrow(g, this.x + this.minimumWidth - 17 + this.buttonOff, this.y + 19, 12, mx, my, cur.pages.size() > 1);
         boolean categoryHovered = mx >= this.x + 19 + this.buttonOff
            && my >= this.y + 5
            && mx < this.x + this.minimumWidth + this.buttonOff - 19
            && my < this.y + 17;
         Component name = cur.category.title();
         if (this.font.width(name) > this.minimumWidth - 40) {
            name = Component.literal(this.font.plainSubstrByWidth(name.getString(), this.minimumWidth - 40 - this.font.width("...")) + "...");
         }

         TeiDraw.centered(g, this.font, name, this.x + this.backgroundWidth / 2, this.y + 7, categoryHovered ? -14483457 : -1);
         boolean pageHovered = this.pageInput == null && cur.pages.size() > 1 && this.overPageText(mx, my);
         if (this.pageInput != null) {
            this.pageInput.render(g, mx, my, pt);
         } else {
            TeiDraw.centered(
               g,
               this.font,
               TeiDraw.pageText(this.page + 1, Math.max(1, cur.pages.size()), this.minimumWidth - 40),
               this.x + this.backgroundWidth / 2,
               this.y + 21,
               pageHovered ? -14483457 : -1
            );
         }

         if (pageHovered) {
            tooltip = List.of(Component.translatable("tei.recipes.choose_page").withStyle(ChatFormatting.GRAY));
         }

         if (categoryHovered) {
            tooltip = List.of(cur.category.title(), Component.translatable("tei.recipes.view_all").withStyle(ChatFormatting.GRAY));
         }

         List<ItemStack> ws = workstations(cur.category);
         int wsCount = Math.min(ws.size(), this.maxWorkstations());
         this.resolveHovered = false;
         if (wsCount > 0 || resolve != null) {
            int[] b0 = this.workstationPos(-1);
            int offset = wsCount <= 0 ? 18 : this.resolveOffset();
            TeiConfig.SidebarSide loc = wsCount > 0 ? location() : resolveLocation();
            switch (loc) {
               case LEFT:
                  TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, b0[0] - 5, b0[1] - 5, 28, 10 + 18 * wsCount + offset, 36, 64, 5, 1);
                  break;
               case RIGHT:
                  TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, b0[0] - 5, b0[1] - 5, 28, 10 + 18 * wsCount + offset, 47, 64, 5, 1);
                  break;
               case BOTTOM:
                  TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, b0[0] - 5, b0[1] - 5, 10 + 18 * wsCount + offset, 28, 58, 64, 5, 1);
            }

            if (resolve != null) {
               int sx = b0[0];
               int sy = b0[1];
               this.resolveHovered = in((double)mx, (double)my, sx, sy, 18, 18);
               int u = this.resolveHovered ? 18 : (this.hoveredOutputOf != null ? 36 : 0);
               TeiDraw.slot(g, sx, sy, 18);
               TeiDraw.tex(g, TeiDraw.WIDGETS, sx, sy, u, 128, 18, 18);
               g.renderItem(resolve, sx + 1, sy + 1);
               if (this.resolveHovered) {
                  tooltip = List.of(
                     Component.translatable("tei.resolve.title"),
                     Component.translatable("tei.resolve.select").withStyle(ChatFormatting.GRAY),
                     Component.translatable("tei.resolve.default").withStyle(ChatFormatting.GRAY),
                     Component.translatable("tei.resolve.clear").withStyle(ChatFormatting.GRAY)
                  );
               }
            }

            int maxWs = this.maxWorkstations();

            for (int i = 0; i < wsCount; i++) {
               int[] p = this.workstationPos(i);
               int sx = p[0];
               int sy = p[1];
               ItemStack st = ws.get(i);
               if (i == maxWs - 1 && ws.size() > maxWs) {
                  st = ws.get(i + (int)(tick / 20L % (long)(ws.size() - i)));
               }

               TeiDraw.slot(g, sx, sy, 18);
               g.renderItem(st, sx + 1, sy + 1);
               if (in((double)mx, (double)my, sx, sy, 18, 18)) {
                  TeiDraw.slotHighlight(g, sx + 1, sy + 1, 16, 16);
                  this.hoveredStack = st;
                  tooltip = this.withHint(getTooltipFromItem(this.minecraft, st));
               }
            }
         }

         int screenMx = mx;
         int screenMy = my;

         for (RecipeScreen.Laid l : this.currentPage) {
            TeiDisplay d = l.d;
            mx = (int)Math.floor(l.lx(screenMx));
            my = (int)Math.floor(l.ly(screenMy));
            boolean scaled = l.s < 1.0F;
            if (scaled) {
               g.pose().pushPose();
               g.pose().translate((float)l.x, (float)l.y, 0.0F);
               g.pose().scale(l.s, l.s, 1.0F);
               g.pose().translate((float)(-l.x), (float)(-l.y), 0.0F);
            }

            DisplayRenderer.Hover dh = DisplayRenderer.render(g, d, l.dx(), l.dy(), mx, my, tick);
            if (dh != null) {
               if (dh.stack() != null) {
                  this.hoveredStack = dh.stack();
                  if (dh.slot() != null && (dh.slot().role() == TeiSlot.Role.OUTPUT
                     || resolve != null && dh.slot().role() == TeiSlot.Role.INPUT && dev.lorp.tei.core.RecipeTree.alternativeInputs(d))) {
                     this.hoveredOutputOf = d;
                  }
               }

               tooltip = dh.tooltip();
               this.tooltipHover = dh;
            }

            if ((dh == null || dh.stack() == null) && in((double)mx, (double)my, l.x, l.y, l.w, l.h)) {
               TeiSlot fs = d.fluidSlotAt(mx - l.dx(), my - l.dy());
               if (fs != null && !fs.stacks().isEmpty()) {
                  this.hoveredFluid = fs.displayed(tick);
                  if (fs.role() == TeiSlot.Role.OUTPUT) {
                     this.hoveredOutputOf = d;
                  }
               }
            }

            for (RecipeScreen.Button b : l.buttons) {
               int bx = l.x + b.x();
               int by = l.y + b.y();
               boolean over = in((double)mx, (double)my, bx, by, 12, 12);
               int v = over ? 12 : 0;
               if (b.type() == RecipeScreen.ButtonType.FILL) {
                  List<Component> fillTip = FillButton.render(g, d, l.dx(), l.dy(), bx, by, over, mx, my);
                  if (fillTip != null) {
                     tooltip = fillTip;
                  }
               } else if (b.type() == RecipeScreen.ButtonType.BOOKMARK) {
                  boolean marked = Favorites.contains(new Favorites.Entry(bookmarkStack(d), d.id(), true));
                  int state = (marked ? 3 : 0) + (over ? 1 : 0);
                  TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 60, state * 12, 256, 256);
                  if (over) {
                     tooltip = List.of(Component.translatable(marked ? "tei.button.unbookmark" : "tei.button.bookmark"));
                  }
               } else if (b.type() == RecipeScreen.ButtonType.TREE) {
                  if (RecipeTreeScreen.isGoal(d)) {
                     v += 36;
                  }

                  TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 12, v, 256, 256);
                  if (over) {
                     tooltip = List.of(Component.translatable("tei.button.tree"));
                  }
               } else if (b.type() == RecipeScreen.ButtonType.SCREENSHOT) {
                  TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 36, v, 256, 256);
                  if (over) {
                     tooltip = List.of(Component.translatable("tei.button.screenshot"));
                  }
               } else if (b.type() == RecipeScreen.ButtonType.DEFAULT) {
                  DefaultRecipes.Status st = DefaultRecipes.status(d);

                  v += switch (st) {
                     case EMPTY -> 0;
                     case PARTIAL -> 60;
                     case FULL -> 36;
                  };
                  TeiDraw.button13(g, TeiDraw.BUTTONS, bx, by, 24, v, 256, 256);
                  if (over) {
                     tooltip = heartTooltip(st, d);
                  }
               }
            }

            if (scaled) {
               g.pose().popPose();
            }
         }

         mx = screenMx;
         my = screenMy;
         List<Component> summaryTip = this.renderSummary(g, mx, my, tick);
         if (summaryTip != null) {
            tooltip = summaryTip;
         }

         List<Component> pinTip = this.renderPinned(g, mx, my, tick);
         if (pinTip != null) {
            tooltip = pinTip;
         } else if (this.pinned != null && this.pinned.over(mx, my)) {
            tooltip = null;
         }

         super.render(g, mx, my, pt);
         if (this.draggingOut && this.pressed != null) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 400.0F);
            DisplayRenderer.render(
               g,
               this.pressed.d,
               (int)((double)mx - (this.pressX - (double)this.pressed.dx())),
               (int)((double)my - (this.pressY - (double)this.pressed.dy())),
               -1000,
               -1000,
               tick
            );
            g.pose().popPose();
            tooltip = null;
         }

         RecipeScreen.Tab hoveredTab = this.tabAt((double)mx, (double)my);
         if (hoveredTab != null) {
            tooltip = List.of(
               hoveredTab.category.title(),
               Component.literal(TooltipHandler.categoryMod(hoveredTab.category)).withStyle(ChatFormatting.BLUE),
               Component.translatable("tei.recipes.hide_hint").withStyle(ChatFormatting.DARK_GRAY)
            );
         }

         if (tooltip != null && resolve != null && this.hoveredOutputOf != null && hoveredTab == null) {
            tooltip = new ArrayList<>(tooltip);
            tooltip.add(Component.translatable("tei.resolve.resolve").withStyle(ChatFormatting.GREEN));
            tooltip.add(Component.translatable("tei.resolve.default_all").withStyle(ChatFormatting.GREEN));
         }

         if (tooltip != null) {
            Optional<TooltipComponent> raw = hoveredTab == null && this.hoveredOutputOf != null && this.hoveredStack != null
               ? TooltipHandler.rawImage(this.hoveredOutputOf, this.hoveredStack)
               : Optional.empty();
            if (raw.isEmpty() && hoveredTab == null) {
               raw = DisplayRenderer.image(this.tooltipHover);
            }

            ItemStack tipStack = hoveredTab == null && this.hoveredStack != null ? this.hoveredStack : ItemStack.EMPTY;
            ClientServices.CLIENT.renderTooltip(g, this.font, tooltip, raw, tipStack, mx, my);
         }
      }
   }

   private boolean overPageText(double mx, double my) {
      return in(mx, my, this.x + 19 + this.buttonOff, this.y + 19, this.minimumWidth - 38, 12);
   }

   private void openPageInput() {
      RecipeScreen.Tab cur = this.tabs.get(this.tab);
      int total = cur.pages.size();
      int w = Math.max(30, this.font.width(String.valueOf(total)) + 16);
      net.minecraft.client.gui.components.EditBox box = new net.minecraft.client.gui.components.EditBox(
         this.font, this.x + this.backgroundWidth / 2 - w / 2, this.y + 19, w, 12, Component.translatable("tei.recipes.choose_page")
      );
      box.setMaxLength(String.valueOf(total).length());
      box.setFilter(t -> t.chars().allMatch(Character::isDigit));
      box.setValue(String.valueOf(this.page + 1));
      box.setHighlightPos(0);
      this.pageInput = box;
      this.setFocused(box);
   }

   private void closePageInput(boolean apply) {
      net.minecraft.client.gui.components.EditBox box = this.pageInput;
      this.pageInput = null;
      if (box != null && this.getFocused() == box) {
         this.setFocused(null);
      }

      if (apply && box != null && !box.getValue().isEmpty()) {
         try {
            int n = Integer.parseInt(box.getValue());
            int total = this.tabs.get(this.tab).pages.size();
            this.setPage(this.tabPage, this.tab, Mth.clamp(n, 1, Math.max(1, total)) - 1);
         } catch (NumberFormatException ignored) {
         }
      }
   }

   private static List<ItemStack> ingredientTotals(TeiDisplay d, long tick) {
      List<List<ItemStack>> keys = new ArrayList<>();
      List<ItemStack> out = new ArrayList<>();

      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.INPUT && !s.stacks().isEmpty()) {
            ItemStack shown = s.displayed(tick);
            if (!shown.isEmpty()) {
               int count = s.amount() > 0 ? s.amount() : Math.max(1, shown.getCount());
               int i = 0;
               while (i < keys.size() && !sameStacks(keys.get(i), s.stacks())) {
                  i++;
               }

               if (i < keys.size()) {
                  ItemStack t = out.get(i);
                  t.setCount(t.getCount() + count);
               } else {
                  keys.add(s.stacks());
                  out.add(shown.copyWithCount(count));
               }
            }
         }
      }

      return out;
   }

   private static boolean sameStacks(List<ItemStack> a, List<ItemStack> b) {
      if (a == b) {
         return true;
      } else if (a.size() != b.size()) {
         return false;
      } else {
         for (int i = 0; i < a.size(); i++) {
            if (!ItemStack.isSameItemSameComponents(a.get(i), b.get(i))) {
               return false;
            }
         }

         return true;
      }
   }

   @Nullable
   private List<Component> renderSummary(GuiGraphics g, int mx, int my, long tick) {
      if (!TeiConfig.INGREDIENTS_SUMMARY.get()) {
         this.summaryRecipe = null;
         return null;
      } else {
         boolean overStrip = this.summaryBox != null && in(mx, my, this.summaryBox[0], this.summaryBox[1], this.summaryBox[2], this.summaryBox[3]);
         if (!overStrip) {
            TeiDisplay at = this.recipeAt(mx, my);
            this.summaryRecipe = at != null && this.currentPage.stream().anyMatch(l -> l.d == at) ? at : null;
         }

         this.summaryBox = null;
         TeiDisplay d = this.summaryRecipe;
         if (d == null) {
            return null;
         } else {
            List<ItemStack> totals;
            try {
               totals = ingredientTotals(d, tick);
            } catch (Throwable e) {
               return null;
            }

            int perRow = Math.max(1, (this.backgroundWidth - 8) / 18);
            int rows = (totals.size() + perRow - 1) / perRow;
            int top = this.y + this.backgroundHeight + 2;
            if (totals.isEmpty() || top + rows * 18 + 8 > this.height) {
               return null;
            } else {
               int cols = Math.min(perRow, totals.size());
               int w = cols * 18 + 8;
               int left = this.x + (this.backgroundWidth - w) / 2;
               int h = rows * 18 + 8;
               this.summaryBox = new int[]{left, top, w, h};
               TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, left, top, w, h, 0, 0, 4, 1);
               List<Component> tip = null;

               for (int i = 0; i < totals.size(); i++) {
                  int sx = left + 4 + i % perRow * 18;
                  int sy = top + 4 + i / perRow * 18;
                  ItemStack st = totals.get(i);
                  TeiDraw.slot(g, sx, sy, 18);
                  g.renderItem(st, sx + 1, sy + 1);
                  g.renderItemDecorations(this.font, st, sx + 1, sy + 1, st.getCount() > 1 ? String.valueOf(st.getCount()) : null);
                  if (in(mx, my, sx, sy, 18, 18)) {
                     TeiDraw.slotHighlight(g, sx + 1, sy + 1, 16, 16);
                     this.hoveredStack = st.copyWithCount(1);
                     this.hoveredOutputOf = null;
                     this.tooltipHover = null;
                     tip = getTooltipFromItem(this.minecraft, st);
                  }
               }

               return tip;
            }
         }
      }
   }

   private boolean pinHoveredTooltip() {
      if (this.pinned != null) {
         this.pinned = null;
         return true;
      } else if (this.tooltipHover != null && this.tooltipHover.slot() != null && this.tooltipHover.slot().stacks().size() > 1) {
         this.pinned = new RecipeScreen.PinnedPanel(List.copyOf(this.tooltipHover.slot().stacks()), this.lastMx + 8, this.lastMy - 8, this.width, this.height);
         return true;
      } else {
         return false;
      }
   }

   @Nullable
   private List<Component> renderPinned(GuiGraphics g, int mx, int my, long tick) {
      RecipeScreen.PinnedPanel p = this.pinned;
      if (p == null) {
         return null;
      } else {
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 400.0F);
         TeiDraw.ninePatch(g, TeiDraw.BACKGROUND, p.x, p.y, p.w, p.h, 0, 0, 4, 1);
         List<Component> tip = null;
         boolean over = p.over(mx, my);
         if (over) {
            this.hoveredStack = null;
            this.hoveredFluid = null;
            this.hoveredOutputOf = null;
            this.tooltipHover = null;
         }

         for (int i = 0; i < p.visibleCount(); i++) {
            ItemStack st = p.stacks.get(p.scroll * p.cols + i);
            int sx = p.x + 4 + i % p.cols * 18;
            int sy = p.y + 4 + i / p.cols * 18;
            TeiDraw.slot(g, sx, sy, 18);
            g.renderItem(st, sx + 1, sy + 1);
            g.renderItemDecorations(this.font, st, sx + 1, sy + 1);
            if (in(mx, my, sx, sy, 18, 18)) {
               TeiDraw.slotHighlight(g, sx + 1, sy + 1, 16, 16);
               this.hoveredStack = st;
               tip = new ArrayList<>(getTooltipFromItem(this.minecraft, st));
            }
         }

         if (p.maxScroll() > 0) {
            String more = (p.scroll + 1) + "/" + (p.maxScroll() + 1);
            g.drawString(this.font, more, p.x + p.w - 4 - this.font.width(more), p.y + p.h - 11, 0xFFAAAAAA, false);
         }

         g.pose().popPose();
         return tip;
      }
   }

   private void confirmExportCategory() {
      if (!this.tabs.isEmpty()) {
         TeiCategory cat = this.tabs.get(this.tab).category;
         List<TeiDisplay> all = IndexManager.get().inCategory(cat);
         if (!all.isEmpty()) {
            this.minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
               this.minecraft.setScreen(this);
               if (yes) {
                  RecipeScreenshot.takeAll(cat, all);
               }
            }, Component.translatable("tei.recipes.export_category.title", cat.title()), Component.translatable("tei.recipes.export_category.message", all.size())));
         }
      }
   }

   private List<Component> withHint(List<Component> lines) {
      return lines;
   }

   private void arrow(GuiGraphics g, int bx, int by, int u, int mx, int my, boolean active) {
      TeiDraw.button(g, bx, by, 12, 12, TeiDraw.ARROW_U + u, TeiDraw.ARROW_V, in((double)mx, (double)my, bx, by, 12, 12), active);
   }

   private static List<Component> heartTooltip(DefaultRecipes.Status st, TeiDisplay d) {
      List<Component> lines = new ArrayList<>(
         switch (st) {
            case EMPTY -> List.of(Component.translatable("tei.button.set_default"));
            case PARTIAL -> List.of(
            Component.translatable("tei.button.set_default"), Component.translatable("tei.button.partial_default").withStyle(ChatFormatting.GOLD)
         );
            case FULL -> List.of(Component.translatable("tei.button.unset_default"));
         }
      );
      if (outputCount(d) > 1 && TeiConfig.HELP_LEVEL.get() != TeiConfig.HelpLevel.NONE && TeiKeys.DEFAULT_STACK.isBound()) {
         lines.add(Component.translatable("tei.button.set_default_stack", new Object[]{TeiKeys.DEFAULT_STACK.getBindText()}));
      }

      return lines;
   }

   private static int outputCount(TeiDisplay d) {
      int n = 0;

      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.OUTPUT && !s.stacks().isEmpty()) {
            n++;
         }
      }

      return n;
   }

   private static ItemStack bookmarkStack(TeiDisplay d) {
      ItemStack out = firstOutput(d);
      return out.isEmpty() ? d.category().icon() : out;
   }

   static ItemStack firstOutput(TeiDisplay d) {
      for (TeiSlot s : d.slots()) {
         if (s.role() == TeiSlot.Role.OUTPUT && !s.stacks().isEmpty()) {
            return s.stacks().getFirst();
         }
      }

      return ItemStack.EMPTY;
   }

   @Nullable
   private RecipeScreen.Tab tabAt(double mx, double my) {
      if (mx >= (double)(this.x + 16 + this.tabOff) && mx < (double)(this.x + this.backgroundWidth) && my >= (double)(this.y - 24) && my < (double)this.y) {
         int n = (int)((mx - (double)this.x - 16.0 - (double)this.tabOff) / 24.0) + this.tabPage * this.tabPageSize;
         if (n < this.tabs.size() && n >= this.tabPage * this.tabPageSize && n < (this.tabPage + 1) * this.tabPageSize) {
            return this.tabs.get(n);
         }
      }

      return null;
   }

   private static boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= (double)x && mx < (double)(x + w) && my >= (double)y && my < (double)(y + h);
   }

   @Nullable
   public ItemStack hoveredStack() {
      return this.hoveredStack != null ? this.hoveredStack : this.hoveredFluid;
   }
   public boolean viewHoveredTag(boolean uses) {
      TagKey<Item> tag = this.hoveredTag();
      if (tag != null) {
         return uses ? openTagUses(tag) : openTag(tag);
      } else {
         for (RecipeScreen.Laid l : this.currentPage) {
            double lmx = l.lx((double)this.lastMx);
            double lmy = l.ly((double)this.lastMy);
            if (in(lmx, lmy, l.x, l.y, l.w, l.h)) {
               List<TeiFluidStack> fl = l.d.fluidsAt((int)Math.floor(lmx - (double)l.dx()), (int)Math.floor(lmy - (double)l.dy()));
               TagKey<Fluid> ft = fl == null ? null : TagTooltip.findFluid(fl);
               if (ft != null) {
                  return uses ? openFluidTagUses(ft) : openFluidTag(ft);
               }
            }
         }

         return false;
      }
   }

   @Nullable
   public TeiDisplay hoveredOutputRecipe() {
      return this.hoveredOutputOf;
   }

   private boolean mouseBind(double mx, double my, int button) {
      if (TeiKeys.matchesMouse(TeiKeys.PIN_TOOLTIP, button) && this.pinHoveredTooltip()) {
         return true;
      } else if (TeiKeys.matchesMouse(TeiKeys.EXPORT_CATEGORY, button)) {
         this.confirmExportCategory();
      } else if (TeiKeys.matchesMouse(TeiKeys.EXPORT_RECIPE, button) && this.recipeAt(mx, my) != null) {
         this.click();
         RecipeScreenshot.take(this.recipeAt(mx, my));
      } else if (TeiKeys.matchesMouse(TeiKeys.PAUSE_CYCLING, button)) {
         dev.lorp.tei.client.CycleClock.togglePause();
      } else if (TeiKeys.matchesMouse(TeiKeys.NEXT_RECIPE_PAGE, button)) {
         this.setPage(this.tabPage, this.tab, this.page + 1);
      } else if (TeiKeys.matchesMouse(TeiKeys.PREVIOUS_RECIPE_PAGE, button)) {
         this.setPage(this.tabPage, this.tab, this.page - 1);
      } else if (TeiKeys.matchesMouse(TeiKeys.NEXT_CATEGORY, button)) {
         this.setPage(this.tabPage, this.tab + 1, 0);
      } else if (TeiKeys.matchesMouse(TeiKeys.PREVIOUS_CATEGORY, button)) {
         this.setPage(this.tabPage, this.tab - 1, 0);
      } else if (TeiKeys.matchesMouse(TeiKeys.DISPLAY_ALL_RECIPES, button) && !this.tabs.isEmpty()) {
         openAll(this.tabs.get(this.tab).category);
      } else {
         return false;
      }

      return true;
   }

   public boolean mouseClicked(double mx, double my, int button) {
      if (button >= 2 && this.mouseBind(mx, my, button)) {
         return true;
      }

      if (this.pinned != null) {
         if (this.pinned.over(mx, my)) {
            ItemStack hs = this.hoveredStack;
            if (hs != null && !hs.isEmpty() && !this.cheatInteraction(b -> b.matchesMouse(button)) && (button == 0 || button == 1)) {
               this.pinned = null;
               open(hs, button == 1);
            }
         } else {
            this.pinned = null;
         }

         return true;
      }

      if (this.pageInput != null) {
         if (this.pageInput.isMouseOver(mx, my)) {
            this.pageInput.mouseClicked(mx, my, button);
            return true;
         }

         this.closePageInput(false);
      }

      if (this.tabs.isEmpty()) {
         return super.mouseClicked(mx, my, button);
      } else if (button == 0 && this.tabs.get(this.tab).pages.size() > 1 && this.overPageText(mx, my)) {
         this.click();
         this.openPageInput();
         return true;
      } else if (mx >= (double)(this.x + 19 + this.buttonOff)
         && my >= (double)(this.y + 5)
         && mx < (double)(this.x + this.minimumWidth + this.buttonOff - 19)
         && my <= (double)(this.y + 17)) {
         this.click();
         openAll(this.tabs.get(this.tab).category);
         return true;
      } else {
         int tabExtra = (this.minimumWidth - 32) % 24 / 2;
         if (in(mx, my, this.x + 2 + this.buttonOff + tabExtra, this.y - 18, 12, 12) && this.tabs.size() > this.tabPageSize) {
            this.click();
            this.setPage(this.tabPage - 1, this.tab, this.page);
            return true;
         } else if (in(mx, my, this.x + this.minimumWidth - 14 + this.buttonOff - tabExtra, this.y - 18, 12, 12) && this.tabs.size() > this.tabPageSize) {
            this.click();
            this.setPage(this.tabPage + 1, this.tab, this.page);
            return true;
         } else if (in(mx, my, this.x + 5 + this.buttonOff, this.y + 5, 12, 12) && this.tabs.size() > 1) {
            this.click();
            this.setPage(this.tabPage, this.tab - 1, 0);
            return true;
         } else if (in(mx, my, this.x + this.minimumWidth - 17 + this.buttonOff, this.y + 5, 12, 12) && this.tabs.size() > 1) {
            this.click();
            this.setPage(this.tabPage, this.tab + 1, 0);
            return true;
         } else if (in(mx, my, this.x + 5 + this.buttonOff, this.y + 19, 12, 12)) {
            this.click();
            this.setPage(this.tabPage, this.tab, this.page - 1);
            return true;
         } else if (in(mx, my, this.x + this.minimumWidth - 17 + this.buttonOff, this.y + 19, 12, 12)) {
            this.click();
            this.setPage(this.tabPage, this.tab, this.page + 1);
            return true;
         } else {
            if (resolve != null) {
               int[] rp = this.workstationPos(-1);
               if (in(mx, my, rp[0], rp[1], 18, 18)) {
                  this.click();
                  this.finishResolve(null);
                  return true;
               }
            }

            for (RecipeScreen.Laid l : this.currentPage) {
               for (RecipeScreen.Button b : l.buttons) {
                  if (in(l.lx(mx), l.ly(my), l.x + b.x(), l.y + b.y(), 12, 12)) {
                     if (b.type() == RecipeScreen.ButtonType.FILL) {
                        FillButton.click(l.d);
                        return true;
                     }

                     this.click();
                     if (b.type() == RecipeScreen.ButtonType.BOOKMARK) {
                        Favorites.toggle(new Favorites.Entry(bookmarkStack(l.d), l.d.id(), true));
                     } else if (b.type() == RecipeScreen.ButtonType.TREE) {
                        RecipeTreeScreen.setGoal(l.d, firstOutput(l.d));
                        this.minecraft.setScreen(new RecipeTreeScreen(this));
                     } else if (b.type() == RecipeScreen.ButtonType.SCREENSHOT) {
                        RecipeScreenshot.take(l.d);
                     } else if (b.type() == RecipeScreen.ButtonType.DEFAULT) {
                        DefaultRecipes.toggle(l.d);
                        if (resolve != null) {
                           resolve = null;
                           this.minecraft.setScreen(this.parent);
                        }
                     }

                     return true;
                  }
               }
            }

            for (RecipeScreen.Laid l : this.currentPage) {
               double rx = l.lx(mx) - (double)l.dx();
               double ry = l.ly(my) - (double)l.dy();
               if (in(l.lx(mx), l.ly(my), l.x, l.y, l.w, l.h) && l.d.takesMouse(rx, ry) && l.d.mouseClicked(rx, ry, button)) {
                  this.dragTarget = l;
                  return true;
               }
            }

            if (this.bindInteraction(bind -> bind.matchesMouse(button))) {
               return true;
            } else {
               if (resolve == null && (button == 0 || button == 1)) {
                  for (RecipeScreen.Laid l : this.currentPage) {
                     double lmx = l.lx(mx);
                     double lmy = l.ly(my);
                     if (in(lmx, lmy, l.x, l.y, l.w, l.h)) {
                        List<TeiFluidStack> fl = l.d.fluidsAt((int)Math.floor(lmx - (double)l.dx()), (int)Math.floor(lmy - (double)l.dy()));
                        TagKey<Fluid> ft = fl == null ? null : TagTooltip.findFluid(fl);
                        if (ft != null && (button == 0 ? openFluidTag(ft) : openFluidTagUses(ft))) {
                           return true;
                        }
                     }
                  }
               }

               for (RecipeScreen.Laid lx : this.currentPage) {
                  if (in(lx.lx(mx), lx.ly(my), lx.x, lx.y, lx.w, lx.h) && lx.d.mouseClicked(lx.lx(mx) - (double)lx.dx(), lx.ly(my) - (double)lx.dy(), button)) {
                     this.dragTarget = lx;
                     return true;
                  }
               }

               RecipeScreen.Tab t = this.tabAt(mx, my);
               if (t != null) {
                  this.click();
                  int i = this.tabs.indexOf(t);
                  if (button == 1 && hasShiftDown()) {
                     TeiConfig.setHidden(t.category.id(), true);
                     List<RecipeGroup> rest = new ArrayList<>(this.groups);
                     rest.remove(i);
                     if (rest.isEmpty()) {
                        this.onClose();
                        return true;
                     }

                     this.groups = rest;
                     this.tab = Math.min(this.tab, this.groups.size() - 1);
                     this.init();
                  } else {
                     this.setPage(this.tabPage, i, 0);
                  }

                  return true;
               } else {
                  ItemStack hs = this.hoveredStack();
                  if (hs != null && !hs.isEmpty()) {
                     if (button == 0) {
                        this.slotPress = new Favorites.Entry(hs.copy(), this.hoveredOutputOf != null ? this.hoveredOutputOf.id() : null);
                        this.slotPressRecipe = this.hoveredOutputOf;
                        this.slotPressTag = this.hoveredTag();
                        TeiSlot ps = this.tooltipHover != null ? this.tooltipHover.slot() : null;
                        this.slotPressAlts = this.slotPressTag == null && ps != null && ps.role() != TeiSlot.Role.OUTPUT && ps.stacks().size() > 1
                           ? ps.stacks()
                           : null;
                        this.pressX = mx;
                        this.pressY = my;
                        return true;
                     }

                     if (button == 1) {
                        TagKey<Item> tag = this.hoveredTag();
                        if (tag != null && openTagUses(tag)) {
                           return true;
                        }

                        open(hs, true);
                        return true;
                     }
                  }

                  if (button == 0) {
                     for (RecipeScreen.Laid lxx : this.currentPage) {
                        if (lxx.d.id() != null && in(lxx.lx(mx), lxx.ly(my), lxx.x - 4, lxx.y - 4, lxx.w + 8, lxx.h + 8)) {
                           this.pressed = lxx;
                           this.pressX = mx;
                           this.pressY = my;
                           this.draggingOut = false;
                           return true;
                        }
                     }
                  }

                  return super.mouseClicked(mx, my, button);
               }
            }
         }
      }
   }

   private boolean displayKey(int key, int scan, int mods) {
      for (RecipeScreen.Laid l : this.currentPage) {
         try {
            if (l.d.keyPressed(key, scan, mods)) {
               return true;
            }
         } catch (Throwable ignored) {
         }
      }

      return false;
   }

   public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
      if (this.dragTarget != null) {
         RecipeScreen.Laid t = this.dragTarget;
         t.d.mouseDragged(t.lx(mx) - (double)t.dx(), t.ly(my) - (double)t.dy(), button, dx / (double)t.s, dy / (double)t.s);
         return true;
      } else if (this.slotPress != null && Math.abs(mx - this.pressX) + Math.abs(my - this.pressY) > 3.0) {
         ItemListOverlay.INSTANCE.beginDrag(this.slotPress);
         this.slotPress = null;
         return true;
      } else if (this.pressed != null && button == 0) {
         if (!this.draggingOut && Math.abs(mx - this.pressX) + Math.abs(my - this.pressY) > 4.0) {
            this.draggingOut = true;
         }

         return true;
      } else {
         return super.mouseDragged(mx, my, button, dx, dy);
      }
   }

   public boolean mouseReleased(double mx, double my, int button) {
      if (this.dragTarget != null) {
         RecipeScreen.Laid t = this.dragTarget;
         this.dragTarget = null;

         try {
            t.d.mouseReleased(t.lx(mx) - (double)t.dx(), t.ly(my) - (double)t.dy(), button);
         } catch (Throwable ignored) {
         }

         return true;
      } else if (this.slotPress != null) {
         ItemStack st = this.slotPress.stack();
         this.slotPress = null;
         TeiDisplay rec = this.slotPressRecipe;
         this.slotPressRecipe = null;
         TagKey<Item> tag = this.slotPressTag;
         this.slotPressTag = null;
         List<ItemStack> alts = this.slotPressAlts;
         this.slotPressAlts = null;
         if (pickAlts != null && isAlternatives(rec)) {
            List<Object> treeAlts = pickAlts;
            pickAlts = null;
            Object picked = dev.lorp.tei.core.TreeKey.of(st);
            this.click();
            if (picked != null && treeAlts.contains(picked)) {
               RecipeTreeScreen.setPick(treeAlts, picked);
            }

            this.minecraft.setScreen(this.parent);
            openResolve(st, null);
            return true;
         }

         if (tag != null && resolve == null && openTag(tag)) {
            return true;
         } else if (resolve == null && alts != null && (rec == null || isAlternatives(rec)) && openAlternatives(alts, null)) {
            this.click();
            return true;
         } else if (resolve != null && rec != null) {
            this.click();
            if (st != null && !st.isEmpty() && dev.lorp.tei.core.RecipeTree.alternativeInputs(rec)) {
               List<Object> inputAlts = dev.lorp.tei.core.RecipeTree.alternatives(rec);
               Object picked = dev.lorp.tei.core.TreeKey.of(st);
               if (picked != null && inputAlts.contains(picked)) {
                  RecipeTreeScreen.setPick(inputAlts, picked);
               }
            }

            this.finishResolve(rec);
            return true;
         } else {
            open(st, false);
            return true;
         }
      } else if (this.pressed == null) {
         return super.mouseReleased(mx, my, button);
      } else {
         RecipeScreen.Laid l = this.pressed;
         boolean wasDragging = this.draggingOut;
         this.pressed = null;
         this.draggingOut = false;
         if (wasDragging && l.d.id() != null) {
            if (ItemListOverlay.INSTANCE.isOverFavorites(mx, my)) {
               Favorites.append(new Favorites.Entry(bookmarkStack(l.d), l.d.id(), true));
            } else if (mx < (double)(this.x - 22) || mx > (double)(this.x + this.backgroundWidth)) {
               PinnedRecipes.add(l.d.id(), (int)(mx - (this.pressX - (double)l.dx())), (int)(my - (this.pressY - (double)l.dy())));
            }

            this.click();
         }

         return true;
      }
   }

   private void click() {
      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }

   public boolean mouseScrolled(double mx, double my, double dx, double dy) {
      if (this.pinned != null && this.pinned.over(mx, my)) {
         this.pinned.scroll = Mth.clamp(this.pinned.scroll - (int)Math.signum(dy), 0, this.pinned.maxScroll());
         return true;
      }

      for (RecipeScreen.Laid l : this.currentPage) {
         if (in(l.lx(mx), l.ly(my), l.x, l.y, l.w, l.h) && l.d.mouseScrolled(l.lx(mx) - (double)l.dx(), l.ly(my) - (double)l.dy(), dy)) {
            return true;
         }
      }

      if (mx > (double)this.x && mx < (double)(this.x + this.backgroundWidth) && my < (double)(this.y + this.backgroundHeight)) {
         this.scrollAcc += dy;
         int sa = (int)this.scrollAcc;
         this.scrollAcc %= 1.0;
         if (!hasShiftDown() && !(my < (double)this.y)) {
            this.setPage(this.tabPage, this.tab, this.page - sa);
         } else {
            this.setPage(this.tabPage, this.tab - sa, 0);
         }

         return true;
      } else {
         return super.mouseScrolled(mx, my, dx, dy);
      }
   }

   public boolean charTyped(char c, int mods) {
      if (this.pageInput != null) {
         this.pageInput.charTyped(c, mods);
         return true;
      } else {
         return super.charTyped(c, mods);
      }
   }

   public boolean keyPressed(int key, int scan, int mods) {
      if (this.pageInput != null) {
         if (key == 257 || key == 335) {
            this.closePageInput(true);
         } else if (key == 256) {
            this.closePageInput(false);
         } else {
            this.pageInput.keyPressed(key, scan, mods);
         }

         return true;
      } else if (key == 256 && this.pinned != null) {
         this.pinned = null;
         return true;
      } else if (key == 256) {
         this.onClose();
         return true;
      } else if (this.displayKey(key, scan, mods)) {
         return true;
      } else if (TeiKeys.matches(TeiKeys.PIN_TOOLTIP, key, scan) && this.pinHoveredTooltip()) {
         return true;
      } else if (TeiKeys.matches(TeiKeys.EXPORT_CATEGORY, key, scan)) {
         this.confirmExportCategory();
         return true;
      } else if (TeiKeys.matches(TeiKeys.EXPORT_RECIPE, key, scan) && this.recipeAt(this.lastMx, this.lastMy) != null) {
         this.click();
         RecipeScreenshot.take(this.recipeAt(this.lastMx, this.lastMy));
         return true;
      } else if (TeiKeys.matches(TeiKeys.PAUSE_CYCLING, key, scan)) {
         dev.lorp.tei.client.CycleClock.togglePause();
         return true;
      } else if (TeiKeys.matches(TeiKeys.NEXT_RECIPE_PAGE, key, scan)) {
         this.setPage(this.tabPage, this.tab, this.page + 1);
         return true;
      } else if (TeiKeys.matches(TeiKeys.PREVIOUS_RECIPE_PAGE, key, scan)) {
         this.setPage(this.tabPage, this.tab, this.page - 1);
         return true;
      } else if (TeiKeys.matches(TeiKeys.BACK, key, scan)) {
         this.back();
         return true;
      } else if (TeiKeys.matches(TeiKeys.DISPLAY_ALL_RECIPES, key, scan) && !this.tabs.isEmpty()) {
         openAll(this.tabs.get(this.tab).category);
         return true;
      } else if (this.bindInteraction(bind -> bind.matchesKey(key, scan))) {
         return true;
      } else if (this.minecraft.options.keyInventory.matches(key, scan)) {
         this.onClose();
         return true;
      } else if (TeiKeys.matches(TeiKeys.PREVIOUS_CATEGORY, key, scan)) {
         this.setPage(this.tabPage, this.tab - 1, 0);
         return true;
      } else if (TeiKeys.matches(TeiKeys.NEXT_CATEGORY, key, scan)) {
         this.setPage(this.tabPage, this.tab + 1, 0);
         return true;
      } else {
         return super.keyPressed(key, scan, mods);
      }
   }

   public void back() {
      if (this.history.isEmpty()) {
         this.onClose();
      } else {
         RecipeScreen.Snapshot s = this.history.pop();
         this.forwardHistory.push(this.snapshot());
         this.restore(s);
      }
   }

   public void forward() {
      if (!this.forwardHistory.isEmpty()) {
         this.history.push(this.snapshot());
         trimHistory(this.history);
         this.restore(this.forwardHistory.pop());
      }
   }

   private RecipeScreen.Snapshot snapshot() {
      return new RecipeScreen.Snapshot(this.groups, this.tabPage, this.tab, this.page);
   }

   private void restore(RecipeScreen.Snapshot s) {
      this.groups = s.groups();
      this.tabPage = s.tabPage();
      this.currentPage = List.of();
      this.tab = s.tab();
      this.page = s.page();
      this.rebuild();
   }

   @Nullable
   public TeiDisplay recipeAt(double mx, double my) {
      for (RecipeScreen.Laid l : this.currentPage) {
         if (in(l.lx(mx), l.ly(my), l.x - 4 - l.leftWidth, l.y - 4, l.w + 8 + l.leftWidth + l.rightWidth, l.h + 8)) {
            return l.d;
         }
      }

      return null;
   }

   private boolean cheatInteraction(Predicate<TeiBind> matches) {
      ItemStack stack = this.hoveredStack();
      if (stack != null && !stack.isEmpty() && resolve == null && dev.lorp.tei.client.Cheats.isCheatMode()) {
         int max = stack.getMaxStackSize();
         if (matches.test(TeiKeys.CHEAT_ONE_TO_INVENTORY)) {
            return dev.lorp.tei.client.Cheats.give(stack, 1, 0);
         } else if (matches.test(TeiKeys.CHEAT_STACK_TO_INVENTORY)) {
            return dev.lorp.tei.client.Cheats.give(stack, max, 0);
         } else if (matches.test(TeiKeys.CHEAT_ONE_TO_CURSOR)) {
            return dev.lorp.tei.client.Cheats.give(stack, 1, 1);
         } else {
            return matches.test(TeiKeys.CHEAT_STACK_TO_CURSOR) && dev.lorp.tei.client.Cheats.give(stack, max, 1);
         }
      } else {
         return false;
      }
   }

   private boolean bindInteraction(Predicate<TeiBind> matches) {
      if (this.cheatInteraction(matches)) {
         return true;
      }

      TeiDisplay out = this.hoveredOutputOf;
      ItemStack stack = this.hoveredStack;
      if (out != null && stack != null && !stack.isEmpty() && DefaultRecipes.supports(out)) {
         if (matches.test(TeiKeys.DEFAULT_STACK)) {
            this.click();
            if (resolve != null) {
               DefaultRecipes.toggleStack(out, dev.lorp.tei.core.TreeKey.of(resolve));
               resolve = null;
               this.minecraft.setScreen(this.parent);
            } else {
               DefaultRecipes.toggleStack(out, dev.lorp.tei.core.TreeKey.of(stack));
            }

            return true;
         }

         if (matches.test(TeiKeys.VIEW_STACK_TREE)) {
            RecipeTreeScreen.setGoal(out, stack.copyWithCount(1));
            this.minecraft.setScreen(new RecipeTreeScreen(this));
            return true;
         }
      }

      TeiDisplay recipe = this.recipeAt((double)this.lastMx, (double)this.lastMy);
      if (recipe != null && (matches.test(TeiKeys.CRAFT_HOVERED_RECIPE_ALL) || matches.test(TeiKeys.CRAFT_HOVERED_RECIPE))) {
         int amount = matches.test(TeiKeys.CRAFT_HOVERED_RECIPE_ALL) ? Integer.MAX_VALUE : 1;
         if (dev.lorp.tei.client.transfer.RecipeTransfer.perform(recipe, amount, dev.lorp.tei.client.transfer.Transfer.Destination.NONE)) {
            this.click();
         }

         return true;
      } else if (recipe != null && matches.test(TeiKeys.COPY_RECIPE_ID)) {
         this.click();
         String id = String.valueOf(recipe.id());
         this.minecraft.keyboardHandler.setClipboard(id);
         this.minecraft.gui.setOverlayMessage(Component.translatable("tei.recipes.copied_id", new Object[]{id}), false);
         return true;
      } else if (matches.test(TeiKeys.VIEW_TREE)) {
         this.minecraft.setScreen(new RecipeTreeScreen(this));
         return true;
      } else if (matches.test(TeiKeys.BACK) && !this.history.isEmpty()) {
         this.back();
         return true;
      } else if (matches.test(TeiKeys.FORWARD) && !this.forwardHistory.isEmpty()) {
         this.forward();
         return true;
      } else {
         return false;
      }
   }

   public void refresh() {
      int t = Mth.clamp(this.tab, 0, Math.max(0, this.tabs.size() - 1));
      this.tab = t;
      this.init();
   }

   public static void clearStatics() {
      resolve = null;
      openingResolve = false;
      pickAlts = null;
      RecipeTreeScreen.resetStatics();
   }

   public void onClose() {
      resolve = null;
      this.minecraft.setScreen(this.parent);
   }

   public boolean isPauseScreen() {
      return false;
   }

   private static record Button(RecipeScreen.ButtonType type, int x, int y) {
   }

   static enum ButtonType {
      BOOKMARK,
      TREE,
      DEFAULT,
      SCREENSHOT,
      FILL;
   }


   private static final class PinnedPanel {
      final List<ItemStack> stacks;
      final int cols;
      final int rows;
      final int x;
      final int y;
      final int w;
      final int h;
      int scroll;

      PinnedPanel(List<ItemStack> stacks, int mx, int my, int screenW, int screenH) {
         this.stacks = stacks;
         this.cols = Math.min(9, stacks.size());
         int allRows = (stacks.size() + this.cols - 1) / this.cols;
         this.rows = Math.max(1, Math.min(allRows, Math.min(6, (screenH - 20) / 18)));
         this.w = this.cols * 18 + 8;
         this.h = this.rows * 18 + 8 + (allRows > this.rows ? 10 : 0);
         this.x = Mth.clamp(mx, 2, Math.max(2, screenW - this.w - 2));
         this.y = Mth.clamp(my, 2, Math.max(2, screenH - this.h - 2));
      }

      int maxScroll() {
         return Math.max(0, (this.stacks.size() + this.cols - 1) / this.cols - this.rows);
      }

      int visibleCount() {
         return Math.min(this.rows * this.cols, this.stacks.size() - this.scroll * this.cols);
      }

      boolean over(double mx, double my) {
         return RecipeScreen.in(mx, my, this.x, this.y, this.w, this.h);
      }
   }

   private static final class Laid {
      private static final int INFO_WIDTH = 160;
      private static final ResourceLocation INFO_ID = TrulyEnoughItems.id("information");
      final TeiDisplay d;
      final int w;
      final int h;
      final int bx;
      final int by;
      int rightWidth;
      final int leftWidth;
      final List<RecipeScreen.ButtonType> right = new ArrayList<>();
      final List<RecipeScreen.ButtonType> left = new ArrayList<>();
      int x;
      int y;
      float s = 1.0F;
      int col;
      final List<RecipeScreen.Button> buttons = new ArrayList<>();
      private boolean fillUnknown;

      Laid(TeiDisplay d, boolean later) {
         this.d = d;
         int[] b = d.bounds();
         int boxX = b[0];
         int boxW = b[2];
         if (boxW < INFO_WIDTH && d.category() != null && INFO_ID.equals(d.category().id())) {
            boxX -= (INFO_WIDTH - boxW) / 2;
            boxW = INFO_WIDTH;
         }

         this.bx = boxX;
         this.by = b[1];
         this.w = boxW;
         this.h = b[3];
         this.fillUnknown = later && TeiConfig.RECIPE_FILL_BUTTON.get();
         if (this.fillUnknown || TeiConfig.RECIPE_FILL_BUTTON.get() && FillButton.shows(d)) {
            this.right.add(RecipeScreen.ButtonType.FILL);
         }

         if (d.id() != null) {
            this.right.add(RecipeScreen.ButtonType.BOOKMARK);
         }

         if (DefaultRecipes.supports(d)) {
            if (TeiConfig.RECIPE_TREE_BUTTON.get()) {
               this.right.add(RecipeScreen.ButtonType.TREE);
            }

            if (TeiConfig.RECIPE_DEFAULT_BUTTON.get()) {
               this.right.add(RecipeScreen.ButtonType.DEFAULT);
            }
         }

         if (TeiConfig.RECIPE_SCREENSHOT_BUTTON.get()) {
            this.left.add(RecipeScreen.ButtonType.SCREENSHOT);
         }

         this.rightWidth = this.widthOf(this.right);
         this.leftWidth = this.widthOf(this.left);
      }

      private int widthOf(List<RecipeScreen.ButtonType> types) {
         int rows = this.rows();
         return types.isEmpty() ? 0 : 5 + (types.size() + rows - 1) / rows * 14 - 1;
      }

      void settleFill() {
         if (this.fillUnknown) {
            this.fillUnknown = false;
            if (!FillButton.shows(this.d)) {
               this.right.remove(RecipeScreen.ButtonType.FILL);
               this.rightWidth = this.widthOf(this.right);
            }
         }
      }

      int rows() {
         return Math.max(1, (this.h + 8 + 2) / 14);
      }

      int fullWidth() {
         return this.leftWidth + this.w + this.rightWidth;
      }

      int scaled(int v) {
         return this.s >= 1.0F ? v : (int)Math.ceil((double)((float)v * this.s));
      }

      int sh() {
         return this.scaled(this.h);
      }

      int scaledFullWidth() {
         return this.scaled(this.fullWidth());
      }

      int dx() {
         return this.x - this.bx;
      }

      int dy() {
         return this.y - this.by;
      }

      double lx(double mx) {
         return this.s >= 1.0F ? mx : (double)this.x + (mx - (double)this.x) / (double)this.s;
      }

      double ly(double my) {
         return this.s >= 1.0F ? my : (double)this.y + (my - (double)this.y) / (double)this.s;
      }

      void place(int ax, int ay, int availableWidth, int reserve) {
         int sw = this.scaled(this.w);
         int wx = ax + (availableWidth - sw) / 2;
         this.x = Math.max(ax + this.scaled(this.leftWidth), Math.min(ax + availableWidth - sw - Math.max(this.scaled(this.rightWidth), reserve), wx));
         this.y = ay;
         this.buttons.clear();
         this.addButtons(this.left, -18, -14);
         this.addButtons(this.right, this.w + 5, 14);
      }

      private void addButtons(List<RecipeScreen.ButtonType> types, int bx, int xOff) {
         int rows = this.rows();
         int space = Math.min(8, this.h + 8 - (Math.min(rows, types.size()) * 14 - 2));
         int bottom = this.h + 4 - 12 - space / 2;
         int size = types.size();

         while (size > 0) {
            int used = Math.min(rows, size);
            int yOff = 0;

            for (RecipeScreen.ButtonType t : types.subList(size - used, size)) {
               this.buttons.add(new RecipeScreen.Button(t, bx, bottom - yOff));
               yOff += 14;
            }

            size -= used;
            bx += xOff;
         }
      }
   }

   private static record Snapshot(List<RecipeGroup> groups, int tabPage, int tab, int page) {
   }

   private static final int COLUMN_GAP = 8;

   private static final int FILL_CHECKED_EACH = 300;

   private static final class Tab {
      final TeiCategory category;
      private final RecipeGroup group;
      @Nullable
      private List<RecipeScreen.Laid> displays;
      int width;
      int columnWidth;
      final List<List<RecipeScreen.Laid>> pages = new ArrayList<>();

      Tab(RecipeGroup g) {
         this.category = g.category();
         this.group = g;
         if (g.ready()) {
            this.load();
         }
      }

      boolean loaded() {
         return this.displays != null;
      }

      void load() {
         if (this.displays == null) {
            List<TeiDisplay> list = this.group.displays();
            boolean later = list.size() > FILL_CHECKED_EACH;
            List<RecipeScreen.Laid> laid = new ArrayList<>(list.size());

            for (TeiDisplay d : list) {
               laid.add(new RecipeScreen.Laid(d, later));
            }

            this.displays = laid;
         }
      }

      private int chrome() {
         return 46 + (RecipeScreen.location() == TeiConfig.SidebarSide.BOTTOM && (!RecipeScreen.workstations(this.category).isEmpty() || RecipeScreen.resolve != null) ? 23 : 0);
      }

      int neededHeight() {
         int tallest = 0;
         if (this.displays == null) {
            tallest = this.group.sample().bounds()[3];
         } else {
            for (RecipeScreen.Laid l : this.displays) {
               tallest = Math.max(tallest, l.h);
            }
         }

         return tallest + this.chrome();
      }

      void bake(int backgroundHeight, int maxContentWidth) {
         if (this.displays == null) {
            return;
         }

         int height = backgroundHeight - this.chrome();
         int widest = 0;

         for (RecipeScreen.Laid l : this.displays) {
            float s = 1.0F;
            if (l.h > height && height > 0) {
               s = Math.min(s, (float)height / (float)l.h);
            }

            if (l.fullWidth() > maxContentWidth && maxContentWidth > 0) {
               s = Math.min(s, (float)maxContentWidth / (float)l.fullWidth());
            }

            l.s = Math.max(0.25F, s);
            widest = Math.max(widest, l.scaledFullWidth());
         }

         int want = Math.max(1, TeiConfig.RECIPE_COLUMNS.get());
         int cols = widest <= 0 ? 1 : Math.max(1, Math.min(want, (maxContentWidth + COLUMN_GAP) / (widest + COLUMN_GAP)));
         if (cols > 1) {
            cols = Math.min(cols, this.displays.size());
         }

         this.columnWidth = widest;
         this.width = cols * widest + (cols - 1) * COLUMN_GAP;
         this.pages.clear();
         List<RecipeScreen.Laid> current = new ArrayList<>();
         int h = 0;
         int col = 0;

         for (RecipeScreen.Laid l : this.displays) {
            if (h > 0 && h + l.sh() > height) {
               col++;
               h = 0;
               if (col >= cols) {
                  this.pages.add(current);
                  current = new ArrayList<>();
                  col = 0;
               }
            }

            l.col = col;
            h += l.sh() + 10;
            current.add(l);
         }

         if (!current.isEmpty()) {
            this.pages.add(current);
         }
      }
   }
}
