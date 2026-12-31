package dev.lorp.tei.core;

import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.TeiAliases;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.platform.Services;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.TooltipFlag.Default;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

public final class SearchIndex {
   private final List<ItemStack> items;
   private final String[] namespaces;
   private final String[] ids;
   private final Map<String, String> modNames = new java.util.concurrent.ConcurrentHashMap<>();
   private volatile String[] names;
   @Nullable
   private volatile long[] nameRetryAt;
   private static final long NAME_RETRY_NS = 5000000000L;
   private volatile String[] tooltips;
   private volatile String[] aliases;
   private volatile int aliasVersion = -1;
   private volatile String[] partialTooltips;
   private int tooltipsDone;
   private volatile int tooltipVersion;
   private static volatile SearchIndex.TagNames tagNames;
   private static volatile int tagGeneration;
   private static final int QUERY_CACHE_SIZE = 32;
   private static final Map<String, SearchIndex.Query> QUERY_CACHE = new LinkedHashMap<String, SearchIndex.Query>(64, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Entry<String, SearchIndex.Query> eldest) {
         return this.size() > 32;
      }
   };

   public SearchIndex(List<ItemStack> items) {
      this.items = items;
      this.namespaces = new String[items.size()];
      this.ids = new String[items.size()];

      for (int i = 0; i < items.size(); i++) {
         String ns = ModIngredientStacks.namespace(items.get(i));
         if (ns == null) {
            ns = "";
         }

         this.namespaces[i] = ns;
         this.ids[i] = ModIngredientStacks.id(items.get(i));
         this.modNames.computeIfAbsent(ns, SearchIndex::modName);
      }

      this.refreshNames();
   }

   private static String modName(String ns) {
      return Services.PLATFORM.modName(ns).map(n -> n.toLowerCase(Locale.ROOT)).orElse(ns);
   }

   public void refreshNames() {
      String[] n = new String[this.items.size()];
      java.util.concurrent.atomic.AtomicBoolean failed = new java.util.concurrent.atomic.AtomicBoolean();
      IntStream.range(0, n.length).parallel().forEach(i -> {
         try {
            n[i] = ModIngredientStacks.hoverName(this.items.get(i)).getString().toLowerCase(Locale.ROOT);
         } catch (Throwable var4) {
            n[i] = null;
            failed.set(true);
         }
      });
      this.nameRetryAt = failed.get() ? new long[n.length] : null;
      this.names = n;
      this.tooltips = null;
      this.partialTooltips = null;
      this.aliasVersion = -1;
      invalidateTagCache();

      try {
         TeiAliases.invalidate();
      } catch (Throwable var3) {
      }
   }

   private String nameAt(String[] names, int i) {
      String n = names[i];
      if (n != null) {
         return n;
      } else {
         long[] retry = this.nameRetryAt;
         long now = System.nanoTime();
         if (retry == null || retry.length != names.length || now - retry[i] < 0L) {
            return "";
         } else {
            try {
               n = ModIngredientStacks.hoverName(this.items.get(i)).getString().toLowerCase(Locale.ROOT);
               names[i] = n;
               return n;
            } catch (Throwable var7) {
               retry[i] = now + NAME_RETRY_NS;
               return "";
            }
         }
      }
   }

   private static final int REGEX_STEPS = 200000;
   private static final RuntimeException REGEX_BUDGET = new RuntimeException("regex step budget exceeded", null, false, false) {
   };

   @Nullable
   public static Boolean boundedFind(Pattern pattern, CharSequence s) {
      try {
         return pattern.matcher(new SearchIndex.BoundedChars(s, REGEX_STEPS)).find();
      } catch (RuntimeException e) {
         if (e == REGEX_BUDGET) {
            return null;
         } else {
            throw e;
         }
      }
   }

   private static final class BoundedChars implements CharSequence {
      private final CharSequence s;
      private int budget;

      BoundedChars(CharSequence s, int budget) {
         this.s = s;
         this.budget = budget;
      }

      @Override
      public char charAt(int index) {
         if (--this.budget < 0) {
            throw REGEX_BUDGET;
         } else {
            return this.s.charAt(index);
         }
      }

      @Override
      public int length() {
         return this.s.length();
      }

      @Override
      public CharSequence subSequence(int start, int end) {
         return this.s.subSequence(start, end);
      }

      @Override
      public String toString() {
         return this.s.toString();
      }
   }

   private static String tooltipOf(ItemStack stack) {
      StringBuilder sb = new StringBuilder();

      try {
         Minecraft mc = Minecraft.getInstance();
         TooltipContext ctx = TooltipContext.of(mc.level);

         for (Component line : stack.getTooltipLines(ctx, mc.player, dev.lorp.tei.platform.ClientServices.CLIENT.searchTooltipFlag())) {
            sb.append(line.getString()).append('\n');
         }
      } catch (Throwable var6) {
      }

      return sb.toString().toLowerCase(Locale.ROOT);
   }

   private String[] tooltips() {
      String[] t = this.tooltips;
      if (t != null) {
         return t;
      } else {
         String[] p = this.partialTooltips;
         return p != null ? p : new String[this.items.size()];
      }
   }

   public void tickTooltips(long budgetNs) {
      if (this.tooltips == null) {
         String[] p = this.partialTooltips;
         if (p == null || p.length != this.items.size()) {
            p = new String[this.items.size()];
            this.partialTooltips = p;
            this.tooltipsDone = 0;
         }

         for (long end = System.nanoTime() + budgetNs; this.tooltipsDone < p.length && System.nanoTime() < end; this.tooltipsDone++) {
            if (p[this.tooltipsDone] == null) {
               p[this.tooltipsDone] = tooltipOf(this.items.get(this.tooltipsDone));
            }
         }

         if (this.tooltipsDone >= p.length) {
            this.tooltips = p;
            this.partialTooltips = null;
            this.tooltipVersion++;
         }
      }
   }

   public void adoptTooltips(SearchIndex prev) {
      if (prev != this && this.tooltips == null && this.partialTooltips == null) {
         String[] src = prev.tooltips;
         int done;
         if (src != null) {
            done = src.length;
         } else {
            src = prev.partialTooltips;
            if (src == null) {
               return;
            }

            done = Math.min(prev.tooltipsDone, src.length);
         }

         if (done > 0) {
            Map<ItemStack, String> known = new IdentityHashMap<>(done * 2);

            for (int i = 0; i < done && i < prev.items.size(); i++) {
               if (src[i] != null) {
                  known.put(prev.items.get(i), src[i]);
               }
            }

            String[] p = new String[this.items.size()];

            for (int i = 0; i < p.length; i++) {
               p[i] = known.get(this.items.get(i));
            }

            this.tooltipsDone = 0;
            this.partialTooltips = p;
         }
      }
   }

   public int tooltipVersion() {
      return this.tooltipVersion;
   }

   private String[] aliases() {
      int v = TeiAliases.version();
      String[] a = this.aliases;
      if (a != null && this.aliasVersion == v) {
         return a;
      } else {
         a = new String[this.items.size()];

         for (int i = 0; i < a.length; i++) {
            List<String> l = TeiAliases.of(this.items.get(i));
            a[i] = l.isEmpty() ? null : String.join("\n", l);
         }

         this.aliases = a;
         this.aliasVersion = v;
         return a;
      }
   }

   private static SearchIndex.TagNames tagNames() {
      SearchIndex.TagNames t = tagNames;
      if (t != null) {
         return t;
      } else {
         synchronized (SearchIndex.class) {
            if (tagNames != null) {
               return tagNames;
            } else {
               List<SearchIndex.TagName> usable = new ArrayList<>();
               List<SearchIndex.TagName> allItem = new ArrayList<>();
               List<SearchIndex.TagName> blocks = new ArrayList<>();

               try {
                  for (TagKey<Item> tag : TeiTags.itemTags()) {
                     usable.add(SearchIndex.TagName.of(tag));
                  }

                  BuiltInRegistries.ITEM.getTagNames().forEach(tagx -> allItem.add(new SearchIndex.TagName(tagx, tagx.location().toString(), null)));
                  BuiltInRegistries.BLOCK.getTagNames().forEach(tagx -> blocks.add(SearchIndex.TagName.of(tagx)));
               } catch (Throwable var8) {
               }

               t = new SearchIndex.TagNames(List.copyOf(usable), List.copyOf(allItem), List.copyOf(blocks));
               tagNames = t;
               return t;
            }
         }
      }
   }

   public static void invalidateTagCache() {
      creativeTabs = null;
      creativeTabNames = null;
      MOD_ALIASES.clear();
      synchronized (QUERY_CACHE) {
         tagGeneration++;
         tagNames = null;
         QUERY_CACHE.clear();
      }
   }

   private static TeiConfig.SearchMode mode(int which) {
      try {
         return switch (which) {
            case 0 -> TeiConfig.SEARCH_TOOLTIP_BY_DEFAULT.get();
            case 1 -> TeiConfig.SEARCH_MOD_NAME_BY_DEFAULT.get();
            default -> TeiConfig.SEARCH_TAGS_BY_DEFAULT.get();
         };
      } catch (Throwable var2) {
         return TeiConfig.SearchMode.FALSE;
      }
   }

   private static boolean modAliasesOn() {
      try {
         return TeiConfig.SEARCH_MOD_ALIASES.get();
      } catch (Throwable var1) {
         return false;
      }
   }

   private static boolean option(int which) {
      return mode(which) == TeiConfig.SearchMode.TRUE;
   }

   private static boolean prefixOff(int which) {
      return mode(which) == TeiConfig.SearchMode.NEVER;
   }

   private static volatile Map<Item, String> creativeTabs;

   private static volatile Map<Item, List<Component>> creativeTabNames;

   public static List<Component> creativeTabNames(ItemStack stack) {
      Map<Item, List<Component>> m = creativeTabNames;
      if (m == null) {
         m = new IdentityHashMap<>();
         boolean failed = false;

         try {
            for (net.minecraft.world.item.CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
               if (tab.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY) {
                  Component name = tab.getDisplayName();

                  for (ItemStack st : tab.getDisplayItems()) {
                     List<Component> l = m.computeIfAbsent(st.getItem(), k -> new ArrayList<>(1));
                     if (!l.contains(name)) {
                        l.add(name);
                     }
                  }
               }
            }
         } catch (Throwable ignored) {
            failed = true;
         }

         if (!failed && !m.isEmpty()) {
            creativeTabNames = m;
         }
      }

      return m.getOrDefault(stack.getItem(), List.of());
   }

   private static final Map<String, String> MOD_ALIASES = new java.util.concurrent.ConcurrentHashMap<>();

   static String modAliases(String ns) {
      return MOD_ALIASES.computeIfAbsent(ns, n -> {
         String name = modName(n);
         StringBuilder initials = new StringBuilder();
         StringBuilder compact = new StringBuilder();
         String[] words = name.split("[^\\p{L}\\p{N}]+");

         for (String w : words) {
            if (!w.isEmpty()) {
               initials.append(Character.isDigit(w.charAt(0)) ? w : w.substring(0, 1));
               compact.append(w);
            }
         }

         return initials + "\n" + compact;
      });
   }

   private List<SearchIndex.Completion> modsOf(int[] shown) {
      Set<String> mods = new HashSet<>();
      for (int i : shown) {
         if (i < this.namespaces.length && !this.namespaces[i].isEmpty()) {
            mods.add(this.namespaces[i]);
         }
      }

      return mods.stream().map(ns -> {
         String name = Services.PLATFORM.modName(ns).orElse(ns);
         return new SearchIndex.Completion(ns, name.equalsIgnoreCase(ns) ? ns : name + " (" + ns + ")");
      }).sorted(java.util.Comparator.comparing(SearchIndex.Completion::label, String.CASE_INSENSITIVE_ORDER)).toList();
   }

   public static record Completion(String insert, String label) {
   }

   @Nullable
   private volatile List<String> sortedIds;

   public List<SearchIndex.Completion> completions(char prefix, String partial, int limit, int[] shown) {
      String p = partial.toLowerCase(Locale.ROOT);
      List<SearchIndex.Completion> starts = new ArrayList<>();
      List<SearchIndex.Completion> contains = new ArrayList<>();
      Set<String> seen = new HashSet<>();
      java.util.function.BiConsumer<String, String> offer = (insert, label) -> {
         if (seen.contains(insert) || starts.size() >= limit) {
            return;
         }

         String li = insert.toLowerCase(Locale.ROOT);
         String ll = label.toLowerCase(Locale.ROOT);
         if (li.startsWith(p) || ll.startsWith(p)) {
            seen.add(insert);
            starts.add(new SearchIndex.Completion(insert, label));
         } else if (contains.size() < limit && (li.contains(p) || ll.contains(p))) {
            seen.add(insert);
            contains.add(new SearchIndex.Completion(insert, label));
         }
      };

      try {
         switch (prefix) {
            case '@' -> {
               for (SearchIndex.Completion mod : this.modsOf(shown)) {
                  offer.accept(mod.insert(), mod.label());
               }
            }
            case '#' -> {
               SearchIndex.TagNames names = tagNames();

               for (SearchIndex.TagName tn : names.usable()) {
                  offer.accept(tn.id(), tn.name() != null ? tn.id() + " (" + tn.name() + ")" : tn.id());
               }

               for (SearchIndex.TagName tn : names.allItem()) {
                  offer.accept(tn.id(), tn.id());
               }

               for (SearchIndex.TagName tn : names.blocks()) {
                  offer.accept(tn.id(), tn.id());
               }
            }
            case '&' -> {
               List<String> ids = this.sortedIds;
               if (ids == null) {
                  ids = Arrays.stream(this.ids).filter(java.util.Objects::nonNull).distinct().sorted().toList();
                  this.sortedIds = ids;
               }

               for (String id : ids) {
                  offer.accept(id, id);
               }
            }
            case '%' -> {
               for (net.minecraft.world.item.CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
                  if (tab.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY) {
                     String name = tab.getDisplayName().getString();
                     String lower = name.toLowerCase(Locale.ROOT);
                     offer.accept(lower.indexOf(' ') >= 0 ? "\"" + lower + "\"" : lower, name);
                  }
               }
            }
            default -> {
            }
         }
      } catch (Throwable ignored) {
      }

      List<SearchIndex.Completion> out = new ArrayList<>(starts);

      for (SearchIndex.Completion c : contains) {
         if (out.size() >= limit) {
            break;
         }

         out.add(c);
      }

      return out;
   }

   static String creativeTabsOf(ItemStack stack) {
      Map<Item, String> m = creativeTabs;
      if (m == null) {
         m = new IdentityHashMap<>();
         boolean failed = false;

         try {
            for (net.minecraft.world.item.CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
               if (tab.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY) {
                  String name = tab.getDisplayName().getString().toLowerCase(Locale.ROOT);

                  for (ItemStack st : tab.getDisplayItems()) {
                     m.merge(st.getItem(), name, (a, b) -> a.contains(b) ? a : a + "\n" + b);
                  }
               }
            }
         } catch (Throwable ignored) {
            failed = true;
         }

         if (!failed && !m.isEmpty()) {
            creativeTabs = m;
         }
      }

      return m.get(stack.getItem());
   }

   static List<String> tokens(String q) {
      List<String> out = new ArrayList<>();
      int i = 0;
      int n = q.length();

      while (i < n) {
         while (i < n && Character.isWhitespace(q.charAt(i))) {
            i++;
         }

         if (i >= n) {
            break;
         }

         int start = i;
         int j = i;
         if (i < n && q.charAt(i) == '-') {
            j = i + 1;
         }

         if (j < n && "@#$%&".indexOf(q.charAt(j)) >= 0) {
            j++;
         }

         if (j < n && (q.charAt(j) == '/' || q.charAt(j) == '"')) {
            char close = q.charAt(j);

            int k;
            for (k = j + 1; k < n && q.charAt(k) != close; k++) {
               if (close == '/' && q.charAt(k) == '\\' && k + 1 < n) {
                  k++;
               }
            }

            if (k < n) {
               out.add(q.substring(i, k + 1));
               i = k + 1;
               continue;
            }
         }

         while (i < n && !Character.isWhitespace(q.charAt(i))) {
            i++;
         }

         out.add(q.substring(start, i));
      }

      return out;
   }

   public static SearchIndex.Query compile(String raw) {
      String key = "" + mode(0).ordinal() + mode(1).ordinal() + mode(2).ordinal() + (modAliasesOn() ? 1 : 0) + raw;
      synchronized (QUERY_CACHE) {
         SearchIndex.Query q = QUERY_CACHE.get(key);
         if (q != null) {
            return q;
         }
      }

      int gen = tagGeneration;
      SearchIndex.Query q = compileUncached(raw);
      synchronized (QUERY_CACHE) {
         if (gen == tagGeneration) {
            QUERY_CACHE.put(key, q);
         }

         return q;
      }
   }

   private static SearchIndex.Query compileUncached(String raw) {
      List<List<SearchIndex.Term>> alternatives = new ArrayList<>();
      List<SearchIndex.Term> current = new ArrayList<>();

      for (String tok : splitOr(tokens(raw.trim()))) {
         if (tok.equals("|")) {
            if (!current.isEmpty()) {
               alternatives.add(current);
            }

            current = new ArrayList<>();
         } else if (!tok.equals("&")) {
            boolean neg = tok.startsWith("-") && tok.length() > 1;
            String t = neg ? tok.substring(1) : tok;
            SearchIndex.Kind kind = SearchIndex.Kind.DEFAULT;
            if (t.startsWith("@") && !prefixOff(1)) {
               kind = SearchIndex.Kind.MOD;
            } else if (t.startsWith("#") && !prefixOff(2)) {
               kind = SearchIndex.Kind.TAG;
            } else if (t.startsWith("$") && !prefixOff(0)) {
               kind = SearchIndex.Kind.TOOLTIP;
            } else if (t.startsWith("&") && t.length() > 1) {
               kind = SearchIndex.Kind.ID;
            } else if (t.startsWith("%") && t.length() > 1) {
               kind = SearchIndex.Kind.CREATIVE_TAB;
            }

            if (kind != SearchIndex.Kind.DEFAULT) {
               t = t.substring(1);
            }

            Pattern regex = null;
            if (t.length() > 1 && t.startsWith("/") && t.endsWith("/")) {
               try {
                  regex = Pattern.compile(t.substring(1, t.length() - 1), 66);
               } catch (PatternSyntaxException var10) {
                  regex = null;
               }

               if (regex != null) {
                  t = t.substring(1, t.length() - 1);
               }
            } else if (t.length() > 1 && t.startsWith("\"") && t.endsWith("\"")) {
               t = t.substring(1, t.length() - 1);
            }

            t = t.toLowerCase(Locale.ROOT);
            if (!t.isEmpty() || regex != null) {
               current.add(new SearchIndex.Term(kind, neg, t, regex));
            }
         }
      }

      if (!current.isEmpty()) {
         alternatives.add(current);
      }

      return new SearchIndex.Query(alternatives);
   }

   private static List<String> splitOr(List<String> toks) {
      List<String> out = new ArrayList<>(toks.size());

      for (String tok : toks) {
         String body = tok.startsWith("-") ? tok.substring(1) : tok;
         if (!body.isEmpty() && "@#$%&".indexOf(body.charAt(0)) >= 0) {
            body = body.substring(1);
         }

         if (tok.length() > 1 && tok.indexOf('|') >= 0 && !body.startsWith("/") && !body.startsWith("\"")) {
            int start = 0;

            for (int i = 0; i <= tok.length(); i++) {
               if (i == tok.length() || tok.charAt(i) == '|') {
                  if (i > start) {
                     out.add(tok.substring(start, i));
                  }

                  if (i < tok.length()) {
                     out.add("|");
                  }

                  start = i + 1;
               }
            }
         } else {
            out.add(tok);
         }
      }

      return out;
   }

   private static boolean matches(SearchIndex.Query q, SearchIndex.Subject s) {
      if (q.isEmpty()) {
         return true;
      } else {
         label25:
         for (List<SearchIndex.Term> terms : q.alternatives) {
            for (SearchIndex.Term t : terms) {
               if (matchTerm(q, t, s) == t.negated) {
                  continue label25;
               }
            }

            return true;
         }

         return false;
      }
   }

   private static boolean matchTerm(SearchIndex.Query q, SearchIndex.Term t, SearchIndex.Subject s) {
      switch (t.kind) {
         case MOD:
            return t.match(s.namespace()) || t.match(s.modName()) || q.modAliases && t.match(modAliases(s.namespace()));
         case TOOLTIP:
            return t.match(s.tooltip());
         case TAG:
            return tagMatch(t, s.stack());
         case ID:
            return t.match(s.id());
         case CREATIVE_TAB:
            return t.match(creativeTabsOf(s.stack()));
         default:
            if (t.match(s.name())) {
               return true;
            } else if (t.match(s.id())) {
               return true;
            } else if (t.match(s.aliases())) {
               return true;
            } else if (q.tooltipByDefault && t.match(s.tooltip())) {
               return true;
            } else {
               return q.modByDefault && (t.match(s.namespace()) || t.match(s.modName())) || q.tagsByDefault && tagMatch(t, s.stack());
            }
      }
   }

   private static boolean tagMatch(SearchIndex.Term t, ItemStack stack) {
      return t.tagItems != null && t.tagItems.contains(stack.getItem());
   }

   private static Set<Item> tagItems(SearchIndex.Term t) {
      Set<Item> out = new ReferenceOpenHashSet<>();

      try {
         SearchIndex.TagNames names = tagNames();

         for (SearchIndex.TagName tn : names.usable()) {
            if (t.matchTag(tn)) {
               out.addAll(TeiTags.values((TagKey<Item>)tn.key()));
            }
         }

         for (SearchIndex.TagName tnx : names.allItem()) {
            if (t.match(tnx.id())) {
               BuiltInRegistries.ITEM.getTag((TagKey<Item>)tnx.key()).ifPresent(set -> set.forEach(h -> out.add((Item)h.value())));
            }
         }

         for (SearchIndex.TagName tnxx : names.blocks()) {
            if (t.matchTag(tnxx)) {
               BuiltInRegistries.BLOCK.getTag((TagKey<Block>)tnxx.key()).ifPresent(set -> set.forEach(h -> {
                     Item item = ((Block)h.value()).asItem();
                     if (item != Items.AIR) {
                        out.add(item);
                     }
                  }));
            }
         }
      } catch (Throwable var5) {
      }

      return out;
   }

   public int[] query(String raw) {
      SearchIndex.Query q = compile(raw);
      if (q.isEmpty()) {
         return IntStream.range(0, this.items.size()).toArray();
      } else {
         String[] nm = this.names;
         String[] tips = q.needsTooltips ? this.tooltips() : null;
         String[] al = this.aliases();
         SearchIndex.Cursor c = new SearchIndex.Cursor(this, nm, tips, al);
         int n = this.items.size();
         int[] out = new int[n];
         int found = 0;

         for (int i = 0; i < n; i++) {
            c.i = i;
            if (matches(q, c)) {
               out[found++] = i;
            }
         }

         return found == n ? out : Arrays.copyOf(out, found);
      }
   }

   private static final class Cursor implements SearchIndex.Subject {
      private final SearchIndex index;
      private final String[] names;
      @Nullable
      private final String[] tips;
      private final String[] aliases;
      int i;

      Cursor(SearchIndex index, String[] names, @Nullable String[] tips, String[] aliases) {
         this.index = index;
         this.names = names;
         this.tips = tips;
         this.aliases = aliases;
      }

      @Override
      public String name() {
         return this.index.nameAt(this.names, this.i);
      }

      @Override
      public String namespace() {
         return this.index.namespaces[this.i];
      }

      @Override
      public String modName() {
         String ns = this.index.namespaces[this.i];
         return ns == null ? "" : this.index.modNames.getOrDefault(ns, "");
      }

      @Override
      public String tooltip() {
         return this.tips == null ? null : this.tips[this.i];
      }

      @Override
      public String aliases() {
         return this.aliases[this.i];
      }

      @Override
      public String id() {
         return this.index.ids[this.i];
      }

      @Override
      public ItemStack stack() {
         return this.index.items.get(this.i);
      }
   }

   public Predicate<ItemStack> matcher(String raw) {
      SearchIndex.Query q = compile(raw);
      return q.isEmpty() ? s -> true : stack -> stack != null && !stack.isEmpty() ? matches(q, new SearchIndex.Subject() {
            String name;
            String tooltip;
            String ns;

            @Override
            public String name() {
               if (this.name == null) {
                  try {
                     this.name = ModIngredientStacks.hoverName(stack).getString().toLowerCase(Locale.ROOT);
                  } catch (Throwable var2) {
                     this.name = "";
                  }
               }

               return this.name;
            }

            @Override
            public String namespace() {
               if (this.ns == null) {
                  this.ns = ModIngredientStacks.namespace(stack);
               }

               return this.ns;
            }

            @Override
            public String modName() {
               String ns = this.namespace();
               return ns == null ? "" : SearchIndex.this.modNames.computeIfAbsent(ns, SearchIndex::modName);
            }

            @Override
            public String tooltip() {
               if (this.tooltip == null) {
                  this.tooltip = SearchIndex.tooltipOf(stack);
               }

               return this.tooltip;
            }

            @Override
            public String aliases() {
               List<String> l = TeiAliases.of(stack);
               return l.isEmpty() ? null : String.join("\n", l);
            }

            @Override
            public String id() {
               return ModIngredientStacks.id(stack);
            }

            @Override
            public ItemStack stack() {
               return stack;
            }
         }) : false;
   }

   private static enum Kind {
      DEFAULT,
      MOD,
      TOOLTIP,
      TAG,
      ID,
      CREATIVE_TAB;
   }

   public static final class Query {
      private final List<List<SearchIndex.Term>> alternatives;
      final boolean tooltipByDefault;
      final boolean modByDefault;
      final boolean tagsByDefault;
      final boolean modAliases;
      final boolean needsTooltips;

      private Query(List<List<SearchIndex.Term>> alternatives) {
         this.alternatives = alternatives;
         this.tooltipByDefault = SearchIndex.option(0);
         this.modByDefault = SearchIndex.option(1);
         this.tagsByDefault = SearchIndex.option(2);
         this.modAliases = SearchIndex.modAliasesOn();
         boolean tips = false;

         for (List<SearchIndex.Term> l : alternatives) {
            for (SearchIndex.Term t : l) {
               if (t.kind == SearchIndex.Kind.TOOLTIP || t.kind == SearchIndex.Kind.DEFAULT && this.tooltipByDefault) {
                  tips = true;
               }

               if (t.kind == SearchIndex.Kind.TAG || t.kind == SearchIndex.Kind.DEFAULT && this.tagsByDefault) {
                  t.tagItems = SearchIndex.tagItems(t);
               }
            }
         }

         this.needsTooltips = tips;
      }

      public boolean isEmpty() {
         return this.alternatives.isEmpty();
      }
   }

   private interface Subject {
      String name();

      String namespace();

      String modName();

      String tooltip();

      String aliases();

      String id();

      ItemStack stack();
   }

   private static record TagName(TagKey<?> key, String id, String name) {
      static SearchIndex.TagName of(TagKey<?> key) {
         String id = key.location().toString();
         String name = null;

         try {
            if (TeiTags.hasTranslation(key)) {
               name = TeiTags.name(key).getString().toLowerCase(Locale.ROOT);
            }
         } catch (Throwable var4) {
         }

         return new SearchIndex.TagName(key, id, name);
      }
   }

   private static record TagNames(List<SearchIndex.TagName> usable, List<SearchIndex.TagName> allItem, List<SearchIndex.TagName> blocks) {
   }

   private static final class Term {
      final SearchIndex.Kind kind;
      final boolean negated;
      final String text;
      final Pattern regex;
      Set<Item> tagItems;

      Term(SearchIndex.Kind kind, boolean negated, String text, Pattern regex) {
         this.kind = kind;
         this.negated = negated;
         this.text = text;
         this.regex = regex;
      }

      volatile boolean regexTooSlow;

      boolean match(String s) {
         if (s == null) {
            return false;
         } else if (this.regex == null) {
            return s.contains(this.text);
         } else if (this.regexTooSlow) {
            return false;
         } else {
            Boolean found = SearchIndex.boundedFind(this.regex, s);
            if (found == null) {
               this.regexTooSlow = true;
               dev.lorp.tei.TrulyEnoughItems.LOGGER.warn("[TEI] Search regex /{}/ is too expensive and was stopped", this.regex.pattern());
               return false;
            } else {
               return found;
            }
         }
      }

      boolean matchTag(SearchIndex.TagName t) {
         return this.match(t.id) || t.name != null && this.match(t.name);
      }
   }
}
