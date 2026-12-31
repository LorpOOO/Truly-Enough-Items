package dev.lorp.tei.core;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.platform.Services;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

public final class RecipeIndex {
   public static final RecipeIndex EMPTY = new RecipeIndex(List.of(), List.of(), List.of());
   private final List<TeiCategory> categories;
   private final Map<ResourceLocation, TeiCategory> categoryById;
   private final List<TeiDisplay> displays;
   private final Map<Item, int[]> byOutput;
   private final Map<Item, int[]> byInput;
   private final Map<ResourceLocation, int[]> byCategory;
   private final Map<ResourceLocation, TeiDisplay> byRecipeId;
   private final boolean anyRows;
   private final Map<ResourceLocation, TeiDisplay> rowsById = new ConcurrentHashMap<>();
   private final Set<ResourceLocation> notRows = ConcurrentHashMap.newKeySet();
   private final Map<Item, List<TeiCategory>> workstationOf;
   private final List<ItemStack> itemList;
   private final SearchIndex search;
   private final RecipeTree tree;
   @Nullable
   public static volatile Predicate<TeiDisplay> removalFilter;
   private volatile Set<TeiDisplay> hidden = Set.of();
   private volatile List<TeiDisplay> added = List.of();
   private volatile List<TeiCategory> addedCategories = List.of();
   private volatile Map<Item, Integer> variants;
   private static final int[] NO_INDICES = new int[0];
   private static final RecipeIndex.Workstation NO_WORKSTATION = new RecipeIndex.Workstation(List.of(), Set.of());
   private final Map<Item, RecipeIndex.Workstation> workstationCache = new ConcurrentHashMap<>();
   private volatile int workstationCacheVersion = Integer.MIN_VALUE;

   private RecipeIndex(List<TeiCategory> categories, List<TeiDisplay> displays, List<ItemStack> itemList) {
      this(categories, displays, itemList, null);
   }

   public RecipeIndex withoutRecipes() {
      return new RecipeIndex(List.of(), List.of(), this.itemList, this.search);
   }

   private RecipeIndex(List<TeiCategory> categories, List<TeiDisplay> displays, List<ItemStack> itemList, @Nullable SearchIndex search) {
      this.categories = categories;
      this.displays = displays;
      this.itemList = itemList;
      this.categoryById = new HashMap<>();

      for (TeiCategory c : categories) {
         this.categoryById.put(c.id(), c);
      }

      Reference2ObjectOpenHashMap<Item, int[]> outs = new Reference2ObjectOpenHashMap();
      Reference2ObjectOpenHashMap<Item, int[]> ins = new Reference2ObjectOpenHashMap();
      group(displays, outs, ins);
      this.byOutput = outs;
      this.byInput = ins;
      Map<ResourceLocation, IntArrayList> cat = new HashMap<>();
      Map<ResourceLocation, TeiDisplay> ids = new HashMap<>();
      boolean rows = false;

      for (int i = 0; i < displays.size(); i++) {
         TeiDisplay d = displays.get(i);
         cat.computeIfAbsent(d.category().id(), k -> new IntArrayList()).add(i);
         rows |= d.hasRows();
         if (d.id() != null) {
            ids.putIfAbsent(d.id(), d);
         }
      }

      this.byCategory = new HashMap<>();
      cat.forEach((k, v) -> this.byCategory.put(k, v.toIntArray()));
      this.byRecipeId = ids;
      this.anyRows = rows;
      Reference2ObjectOpenHashMap<Item, List<TeiCategory>> ws = new Reference2ObjectOpenHashMap();

      for (TeiCategory c : categories) {
         for (ItemStack s : c.workstations()) {
            ((List)ws.computeIfAbsent(s.getItem(), k -> new ArrayList())).add(c);
         }
      }

      this.workstationOf = ws;
      this.search = search != null ? search : new SearchIndex(itemList);
      this.tree = new RecipeTree(this);
   }

   private static String recipeNamespace(ResourceLocation id) {
      if (!id.getNamespace().equals("tei")) {
         return id.getNamespace();
      } else {
         String[] parts = id.getPath().split("/");
         return parts.length < 3 || !ResourceLocation.isValidNamespace(parts[1]) || !parts[1].equals("minecraft") && !Services.PLATFORM.isModLoaded(parts[1])
            ? "tei"
            : parts[1];
      }
   }

   private static int namespaceRank(TeiDisplay d) {
      if (d.id() == null) {
         return 3;
      } else {
         String ns = d.id().getNamespace();
         return ns.equals("minecraft") ? 0 : (ns.equals("tei") ? 1 : 2);
      }
   }

   private static String sortKey(TeiDisplay d) {
      if (d.id() == null) {
         for (TeiSlot slot : d.slots()) {
            if (slot.role() == TeiSlot.Role.OUTPUT && !slot.stacks().isEmpty()) {
               ItemStack first = slot.stacks().getFirst();
               if (!first.isEmpty()) {
                  return "~" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(first.getItem()) + "x" + first.getCount();
               }
            }
         }

         return "~";
      } else {
         String ns = recipeNamespace(d.id());
         return (ns.equals("minecraft") ? "" : ns) + ":" + d.id().getPath();
      }
   }

   private static String categoryMod(TeiCategory c) {
      String ns = c.id().getNamespace();
      if (ns.equals("tei") && c.id().getPath().startsWith("ftb_")) {
         return "ftbquests";
      } else {
         return ns;
      }
   }

   private static int categoryRank(TeiCategory c) {
      String mod = categoryMod(c);
      return mod.equals("minecraft") ? 0 : (mod.equals("tei") ? 1 : 2);
   }

   private static String categoryModKey(TeiCategory c) {
      String mod = categoryMod(c);

      try {
         return Services.PLATFORM.modName(mod).map(n -> n.toLowerCase(Locale.ROOT)).orElse(mod);
      } catch (Throwable var3) {
         return mod;
      }
   }

   public static RecipeIndex build(List<ITeiPlugin> plugins, final RecipeManager recipes, final RegistryAccess access, List<ItemStack> itemList) {
      return build(plugins, recipes, access, itemList, removalFilter, () -> false);
   }

   public static RecipeIndex build(
      List<ITeiPlugin> plugins,
      final RecipeManager recipes,
      final RegistryAccess access,
      List<ItemStack> itemList,
      @Nullable Predicate<TeiDisplay> removed,
      java.util.function.BooleanSupplier cancelled
   ) {
      long start = System.nanoTime();
      final Map<ResourceLocation, TeiCategory> cats = new ConcurrentHashMap<>();
      final ConcurrentLinkedQueue<TeiDisplay> out = new ConcurrentLinkedQueue<>();
      TeiRegistry registry = new TeiRegistry() {
         @Override
         public RecipeManager recipeManager() {
            return recipes;
         }

         @Override
         public RegistryAccess registryAccess() {
            return access;
         }

         @Override
         public void addCategory(TeiCategory category) {
            cats.putIfAbsent(category.id(), category);
         }

         @Override
         public void addDisplay(TeiDisplay display) {
            out.add(display);
         }
      };
      plugins.parallelStream().forEach(p -> {
         if (cancelled.getAsBoolean()) {
            return;
         }

         long ps = System.nanoTime();

         try {
            p.register(registry);
         } catch (Throwable var5) {
            TrulyEnoughItems.LOGGER.error("[TEI] Plugin {} failed", p.id(), var5);
         }

         IndexTimings.REGISTER_NS.put(p.id().toString(), System.nanoTime() - ps);
      });
      if (cancelled.getAsBoolean()) {
         TrulyEnoughItems.LOGGER.info("[TEI] Stale index build stopped after plugin registration");
         return EMPTY;
      }

      List<TeiCategory> categories = new ArrayList<>(cats.values());
      categories.sort(
         Comparator.comparingInt(RecipeIndex::categoryRank)
            .thenComparing(RecipeIndex::categoryModKey)
            .thenComparingInt(TeiCategory::order)
            .thenComparing(c -> c.id().toString())
      );
      Map<ResourceLocation, Integer> order = new HashMap<>();

      for (int i = 0; i < categories.size(); i++) {
         order.put(categories.get(i).id(), i);
      }

      java.util.concurrent.atomic.AtomicInteger broken = new java.util.concurrent.atomic.AtomicInteger();
      List<TeiDisplay> displays = out.parallelStream()
         .map(d -> safeKeyed(d, order, removed, broken))
         .filter(java.util.Objects::nonNull)
         .sorted(
            Comparator.comparingInt(RecipeIndex.SortKeyed::category)
               .thenComparingInt(RecipeIndex.SortKeyed::rank)
               .thenComparing(RecipeIndex.SortKeyed::key)
         )
         .map(RecipeIndex.SortKeyed::display)
         .toList();
      RecipeIndex index = new RecipeIndex(List.copyOf(categories), displays, List.copyOf(itemList));
      TrulyEnoughItems.LOGGER
         .info(
            "[TEI] Indexed {} displays in {} categories, {} items in {} ms",
            new Object[]{displays.size(), categories.size(), itemList.size(), (System.nanoTime() - start) / 1000000L}
         );
      return index;
   }

   private static RecipeIndex.SortKeyed safeKeyed(
      TeiDisplay d, Map<ResourceLocation, Integer> order, Predicate<TeiDisplay> removed, java.util.concurrent.atomic.AtomicInteger broken
   ) {
      try {
         Integer cat = order.get(d.category().id());
         if (cat == null || removed != null && isRemoved(removed, d)) {
            return null;
         }

         dev.lorp.tei.api.TeiMenus.Menu menu = dev.lorp.tei.api.TeiMenus.get(d.category().id());
         if (menu != null
            && menu.replace()
            && !(d instanceof dev.lorp.tei.api.SimpleDisplay sd && sd.menuOwned())
            && !d.getClass().getName().startsWith("dev.lorp.tei.plugin.external.")) {
            return null;
         }

         for (TeiSlot slot : d.slots()) {
            slot.role();
            slot.stacks();
         }

         return new RecipeIndex.SortKeyed(d, cat, namespaceRank(d), sortKey(d));
      } catch (Throwable var6) {
         if (broken.getAndIncrement() == 0) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Dropping a display that threw while indexing (further ones counted silently)", var6);
         }

         return null;
      }
   }

   private static record SortKeyed(TeiDisplay display, int category, int rank, String key) {
   }

   private static final java.util.concurrent.atomic.AtomicBoolean REMOVAL_FAILED = new java.util.concurrent.atomic.AtomicBoolean();

   private static boolean isRemoved(Predicate<TeiDisplay> filter, TeiDisplay d) {
      try {
         return filter.test(d);
      } catch (Throwable var3) {
         if (!REMOVAL_FAILED.getAndSet(true)) {
            TrulyEnoughItems.LOGGER.warn("[TEI] A recipe removal filter threw; the display is kept (logged once)", var3);
         }

         return false;
      }
   }

   private static void group(List<TeiDisplay> displays, Reference2ObjectOpenHashMap<Item, int[]> outs, Reference2ObjectOpenHashMap<Item, int[]> ins) {
      Reference2ObjectOpenHashMap<Item, IntArrayList> o = new Reference2ObjectOpenHashMap();
      Reference2ObjectOpenHashMap<Item, IntArrayList> in = new Reference2ObjectOpenHashMap();

      int broken = 0;

      for (int i = 0; i < displays.size(); i++) {
         try {
            for (TeiSlot s : displays.get(i).slots()) {
               Reference2ObjectOpenHashMap<Item, IntArrayList> target = s.role() == TeiSlot.Role.OUTPUT ? o : in;

               for (ItemStack st : s.stacks()) {
                  if (!st.isEmpty()) {
                     IntArrayList l = target.get(st.getItem());
                     if (l == null) {
                        l = new IntArrayList(4);
                        target.put(st.getItem(), l);
                     }

                     if (l.isEmpty() || l.getInt(l.size() - 1) != i) {
                        l.add(i);
                     }
                  }
               }
            }
         } catch (Throwable t) {
            if (broken++ == 0) {
               TrulyEnoughItems.LOGGER.warn("[TEI] A display threw while grouping its slots (further ones counted silently)", t);
            }
         }
      }

      outs.ensureCapacity(o.size());
      o.forEach((item, l) -> outs.put(item, l.toIntArray()));
      ins.ensureCapacity(in.size());
      in.forEach((item, l) -> ins.put(item, l.toIntArray()));
   }

   public List<TeiCategory> categories() {
      return this.userOrdered(dev.lorp.tei.client.PackData.orderCategories(this.categoriesInOwnOrder()));
   }

   private record Ordered(List<TeiCategory> base, List<? extends String> order, List<TeiCategory> result) {
   }

   private volatile RecipeIndex.Ordered ordered;

   private List<TeiCategory> userOrdered(List<TeiCategory> base) {
      List<? extends String> order;
      try {
         order = dev.lorp.tei.client.TeiConfig.CATEGORY_ORDER.get();
      } catch (Throwable t) {
         return base;
      }

      if (order.isEmpty()) {
         return base;
      }

      RecipeIndex.Ordered cached = this.ordered;
      if (cached != null && cached.base() == base && cached.order() == order) {
         return cached.result();
      } else {
         Map<String, Integer> rank = new HashMap<>();

         for (int i = 0; i < order.size(); i++) {
            rank.putIfAbsent(order.get(i), i);
         }

         List<TeiCategory> out = new ArrayList<>(base);
         out.sort(Comparator.comparingInt(c -> rank.getOrDefault(c.id().toString(), Integer.MAX_VALUE)));
         List<TeiCategory> result = List.copyOf(out);
         this.ordered = new RecipeIndex.Ordered(base, order, result);
         return result;
      }
   }

   private List<TeiCategory> categoriesInOwnOrder() {
      List<TeiCategory> extra = this.addedCategories;
      if (extra.isEmpty() && !RecipeVisibility.anyCategoryHidden()) {
         return this.categories;
      } else {
         List<TeiCategory> out = new ArrayList<>(this.categories.size() + extra.size());

         for (TeiCategory c : this.categories) {
            if (!RecipeVisibility.isCategoryHidden(c.id())) {
               out.add(c);
            }
         }

         for (TeiCategory cx : extra) {
            if (!RecipeVisibility.isCategoryHidden(cx.id())) {
               out.add(cx);
            }
         }

         if (!extra.isEmpty()) {
            out.sort(Comparator.comparingInt(TeiCategory::order).thenComparing(cxx -> cxx.id().toString()));
         }

         return out;
      }
   }

   public TeiCategory category(ResourceLocation id) {
      TeiCategory c = this.categoryById.get(id);
      if (c != null) {
         return c;
      } else {
         for (TeiCategory a : this.addedCategories) {
            if (a.id().equals(id)) {
               return a;
            }
         }

         return null;
      }
   }

   private volatile it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<TeiDisplay> positions;

   public int positionOf(TeiDisplay d) {
      it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<TeiDisplay> pos = this.positions;
      if (pos == null) {
         synchronized (this) {
            pos = this.positions;
            if (pos == null) {
               List<TeiDisplay> all = this.displays;
               pos = new it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<>(all.size());
               pos.defaultReturnValue(-1);
               for (int i = 0; i < all.size(); i++) {
                  pos.put(all.get(i), i);
               }

               this.positions = pos;
            }
         }
      }

      return pos.getInt(d);
   }

   public List<TeiDisplay> displays() {
      return this.displays;
   }

   public List<TeiDisplay> visibleDisplays() {
      if (this.plain()) {
         return this.displays;
      } else {
         List<TeiDisplay> out = new ArrayList<>(this.displays.size());

         for (TeiDisplay d : this.displays) {
            if (this.isVisible(d)) {
               out.add(d);
            }
         }

         for (TeiDisplay dx : this.added) {
            if (this.isVisible(dx)) {
               out.add(dx);
            }
         }

         return out;
      }
   }

   private boolean plain() {
      return this.hidden.isEmpty() && this.added.isEmpty() && !RecipeVisibility.anyCategoryHidden();
   }

   public boolean isVisible(TeiDisplay d) {
      Set<TeiDisplay> h = this.hidden;
      return (h.isEmpty() || !h.contains(d)) && !RecipeVisibility.isCategoryHidden(d.category().id());
   }

   public synchronized void hideDisplays(Collection<? extends TeiDisplay> list) {
      if (!list.isEmpty()) {
         Set<TeiDisplay> next = RecipeIndex.Collections2.identitySet(new ArrayList<>(this.hidden));
         if (next.addAll(list)) {
            this.hidden = Collections.unmodifiableSet(next);
            RecipeVisibility.bump();
         }
      }
   }

   public synchronized void unhideDisplays(Collection<? extends TeiDisplay> list) {
      if (!list.isEmpty() && !this.hidden.isEmpty()) {
         Set<TeiDisplay> next = RecipeIndex.Collections2.identitySet(new ArrayList<>(this.hidden));
         if (next.removeAll(list)) {
            this.hidden = next.isEmpty() ? Set.of() : Collections.unmodifiableSet(next);
            RecipeVisibility.bump();
         }
      }
   }

   public synchronized void removeDisplays(Collection<? extends TeiDisplay> list) {
      if (!list.isEmpty()) {
         Set<TeiDisplay> inAdded = RecipeIndex.Collections2.identitySet(this.added);
         List<TeiDisplay> base = new ArrayList<>();
         Set<TeiDisplay> drop = RecipeIndex.Collections2.identitySet(List.of());

         for (TeiDisplay d : list) {
            if (inAdded.contains(d)) {
               drop.add(d);
            } else {
               base.add(d);
            }
         }

         if (!drop.isEmpty()) {
            List<TeiDisplay> kept = new ArrayList<>(this.added.size());

            for (TeiDisplay d : this.added) {
               if (!drop.contains(d)) {
                  kept.add(d);
               }
            }

            this.added = kept.isEmpty() ? List.of() : List.copyOf(kept);
            if (!this.hidden.isEmpty()) {
               Set<TeiDisplay> next = RecipeIndex.Collections2.identitySet(new ArrayList<>(this.hidden));
               if (next.removeAll(drop)) {
                  this.hidden = next.isEmpty() ? Set.of() : Collections.unmodifiableSet(next);
               }
            }

            RecipeVisibility.bump();
         }

         this.hideDisplays(base);
      }
   }

   public synchronized void addDisplays(List<? extends TeiDisplay> list) {
      if (!list.isEmpty()) {
         List<TeiDisplay> next = new ArrayList<>(this.added);
         next.addAll(list);
         List<TeiCategory> cats = new ArrayList<>(this.addedCategories);

         for (TeiDisplay d : list) {
            TeiCategory c = d.category();
            if (!this.categoryById.containsKey(c.id()) && cats.stream().noneMatch(o -> o.id().equals(c.id()))) {
               cats.add(c);
            }
         }

         this.added = List.copyOf(next);
         this.addedCategories = List.copyOf(cats);
         RecipeVisibility.bump();
      }
   }

   private List<TeiDisplay> visible(List<TeiDisplay> list) {
      if (this.plain()) {
         return list;
      } else {
         List<TeiDisplay> out = new ArrayList<>(list.size());

         for (TeiDisplay d : list) {
            if (this.isVisible(d)) {
               out.add(d);
            }
         }

         return out;
      }
   }

   private void addedWith(List<TeiDisplay> out, ItemStack stack, Predicate<TeiSlot.Role> roles) {
      boolean carrier = ModIngredientStacks.isCarrier(stack);

      label48:
      for (TeiDisplay d : this.added) {
         if (this.isVisible(d)) {
            for (TeiSlot s : d.slots()) {
               if (roles.test(s.role())) {
                  for (ItemStack st : s.stacks()) {
                     if (carrier ? dev.lorp.tei.core.StackIdentity.same(st, stack) : st.is(stack.getItem())) {
                        out.add(d);
                        continue label48;
                     }
                  }
               }
            }
         }
      }
   }

   public List<ItemStack> itemList() {
      return this.itemList;
   }

   private int variantCount(Item item) {
      Map<Item, Integer> v = this.variants;
      if (v == null) {
         v = new HashMap<>();

         for (ItemStack st : this.itemList) {
            v.merge(st.getItem(), 1, Integer::sum);
         }

         this.variants = v;
      }

      return v.getOrDefault(item, 0);
   }

   public SearchIndex search() {
      return this.search;
   }

   public RecipeTree tree() {
      return this.tree;
   }

   @Nullable
   private TeiDisplay rowById(ResourceLocation id) {
      TeiDisplay known = this.rowsById.get(id);
      if (known != null) {
         return known;
      } else if (this.notRows.contains(id)) {
         return null;
      }

      String path = id.getPath();
      for (int cut = path.lastIndexOf('/'); cut > 0; cut = path.lastIndexOf('/', cut - 1)) {
         TeiDisplay parent = this.byRecipeId.get(id.withPath(path.substring(0, cut)));
         if (parent != null && parent.hasRows()) {
            TeiDisplay row = this.isVisible(parent) ? parent.row(path.substring(cut + 1)) : null;
            if (row != null) {
               if (this.rowsById.size() >= 256) {
                  this.rowsById.clear();
               }

               this.rowsById.put(id, row);
            }

            return row;
         }
      }

      if (this.notRows.size() >= 256) {
         this.notRows.clear();
      }

      this.notRows.add(id);
      return null;
   }

   public TeiDisplay byRecipeId(ResourceLocation id) {
      TeiDisplay d = this.byRecipeId.get(id);
      if (d == null && this.anyRows) {
         d = this.rowById(id);
      }

      if (this.plain()) {
         return d;
      } else {
         if (d == null) {
            for (TeiDisplay a : this.added) {
               if (id.equals(a.id())) {
                  d = a;
                  break;
               }
            }
         }

         return d != null && this.isVisible(d) ? d : null;
      }
   }

   int[] outputIndices(Item item) {
      return this.byOutput.getOrDefault(item, NO_INDICES);
   }

   public List<TeiDisplay> recipesFor(ItemStack stack) {
      List<TeiDisplay> base = this.exact(this.byOutput.get(stack.getItem()), stack, r -> r == TeiSlot.Role.OUTPUT);
      if (this.plain()) {
         return base;
      } else {
         List<TeiDisplay> out = this.visible(base);
         this.addedWith(out, stack, r -> r == TeiSlot.Role.OUTPUT);
         return out;
      }
   }

   public List<TeiDisplay> usesOf(ItemStack stack) {
      RecipeIndex.Workstation ws = this.workstationRecipes(stack.getItem());
      List<TeiDisplay> result = new ArrayList<>(ws.list());
      Set<TeiDisplay> seen = RecipeIndex.Collections2.identitySet(List.of());

      for (TeiDisplay d : this.exact(this.byInput.get(stack.getItem()), stack, r -> r != TeiSlot.Role.OUTPUT)) {
         if (!ws.set().contains(d) && seen.add(d) && this.isVisible(d)) {
            result.add(d);
         }
      }

      if (!this.added.isEmpty()) {
         List<TeiDisplay> extra = new ArrayList<>();
         this.addedWith(extra, stack, r -> r != TeiSlot.Role.OUTPUT);

         for (TeiDisplay dx : extra) {
            if (!ws.set().contains(dx) && seen.add(dx)) {
               result.add(dx);
            }
         }
      }

      return result;
   }

   private RecipeIndex.Workstation workstationRecipes(Item item) {
      List<TeiCategory> cats = this.workstationOf.get(item);
      if (cats != null && !cats.isEmpty()) {
         int v = RecipeVisibility.version();
         if (v != this.workstationCacheVersion) {
            this.workstationCache.clear();
            this.workstationCacheVersion = v;
         }

         RecipeIndex.Workstation w = this.workstationCache.get(item);
         if (w != null) {
            return w;
         } else {
            List<TeiDisplay> list = new ArrayList<>();

            for (TeiCategory c : cats) {
               list.addAll(this.inCategory(c));
            }

            w = new RecipeIndex.Workstation(Collections.unmodifiableList(list), Collections.unmodifiableSet(RecipeIndex.Collections2.identitySet(list)));
            if (RecipeVisibility.version() == v) {
               this.workstationCache.put(item, w);
            }

            return w;
         }
      } else {
         return NO_WORKSTATION;
      }
   }

   public List<TeiDisplay> inCategory(TeiCategory category) {
      if (RecipeVisibility.isCategoryHidden(category.id())) {
         return List.of();
      } else {
         int[] idx = this.byCategory.get(category.id());
         List<TeiDisplay> list = new ArrayList<>(idx == null ? 0 : idx.length);
         if (idx != null) {
            for (int i : idx) {
               list.add(this.displays.get(i));
            }
         }

         if (this.plain()) {
            return list;
         } else {
            List<TeiDisplay> out = this.visible(list);

            for (TeiDisplay d : this.added) {
               if (d.category().id().equals(category.id()) && this.isVisible(d)) {
                  out.add(d);
               }
            }

            return out;
         }
      }
   }

   private List<TeiDisplay> exact(int[] idx, ItemStack stack, Predicate<TeiSlot.Role> roles) {
      if (idx == null) {
         return List.of();
      } else {
         List<TeiDisplay> all = new ArrayList<>(idx.length);
         List<TeiDisplay> exact = new ArrayList<>();
         boolean carrier = ModIngredientStacks.isCarrier(stack);
         if (carrier) {
            List<TeiDisplay> own = new ArrayList<>();

            for (int i : idx) {
               TeiDisplay d = this.displays.get(i);
               if (matchesExactly(d, stack, roles)) {
                  own.add(d);
               }
            }

            return own;
         } else {
            boolean hasComponents = !stack.getComponentsPatch().isEmpty() && this.variantCount(stack.getItem()) > 1;

            for (int ix : idx) {
               TeiDisplay d = this.displays.get(ix);
               all.add(d);
               if (hasComponents && matchesExactly(d, stack, roles)) {
                  exact.add(d);
               }
            }

            return hasComponents && !exact.isEmpty() ? exact : all;
         }
      }
   }

   public static volatile java.util.function.Function<ItemStack, Object> subtypeKey = st -> null;

   private final java.util.concurrent.ConcurrentHashMap<List<Object>, TeiDisplay> lookedUp = new java.util.concurrent.ConcurrentHashMap<>();
   private volatile int lookedUpVersion = -1;

   @Nullable
   public TeiDisplay byRecipeId(ResourceLocation id, ItemStack made) {
      TeiDisplay d = this.byRecipeId(id);
      if (d == null || made.isEmpty() || made.getComponentsPatch().isEmpty()) {
         return d;
      }

      int version = RecipeVisibility.version();
      if (version != this.lookedUpVersion) {
         this.lookedUp.clear();
         this.lookedUpVersion = version;
      }

      List<Object> key = List.of(id, made.getItem(), made.getComponentsPatch());
      TeiDisplay known = this.lookedUp.get(key);
      if (known == null) {
         if (this.lookedUp.size() >= 256) {
            this.lookedUp.clear();
         }

         known = d.forLookup(made, false);
         this.lookedUp.put(key, known);
      }

      return known;
   }

   public static boolean sameVariant(ItemStack a, ItemStack b) {
      if (a.getItem() != b.getItem()) {
         return false;
      }

      Object key = subtypeKey.apply(a);
      return key != null ? key.equals(subtypeKey.apply(b)) : dev.lorp.tei.core.StackIdentity.same(a, b);
   }

   private static boolean matchesExactly(TeiDisplay d, ItemStack stack, Predicate<TeiSlot.Role> roles) {
      Object key = subtypeKey.apply(stack);
      for (TeiSlot s : d.slots()) {
         if (roles.test(s.role())) {
            for (ItemStack st : s.stacks()) {
               if (key != null ? st.getItem() == stack.getItem() && key.equals(subtypeKey.apply(st)) : dev.lorp.tei.core.StackIdentity.same(st, stack)) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   static final class Collections2 {
      static <T> Set<T> identitySet(List<T> initial) {
         Set<T> set = Collections.newSetFromMap(new IdentityHashMap<>());
         set.addAll(initial);
         return set;
      }
   }

   private static record Workstation(List<TeiDisplay> list, Set<TeiDisplay> set) {
   }
}
