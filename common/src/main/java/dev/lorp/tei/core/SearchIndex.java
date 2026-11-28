package dev.lorp.tei.core;

import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.TeiAliases;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.platform.Services;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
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
   private final Map<String, String> modNames = new HashMap<>();
   private volatile String[] names;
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
      IntStream.range(0, n.length).parallel().forEach(i -> {
         try {
            n[i] = ModIngredientStacks.hoverName(this.items.get(i)).getString().toLowerCase(Locale.ROOT);
         } catch (Throwable var4) {
            n[i] = "";
         }
      });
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

   private static String tooltipOf(ItemStack stack) {
      StringBuilder sb = new StringBuilder();

      try {
         Minecraft mc = Minecraft.getInstance();
         TooltipContext ctx = TooltipContext.of(mc.level);

         for (Component line : stack.getTooltipLines(ctx, mc.player, Default.NORMAL)) {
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

   /**
    * Main thread only (like {@link #tickTooltips}). Seeds this index's tooltip text with what {@code prev} already
    * computed for the same stack instances, so the items-only index of a build does not get its tooltips redone.
    */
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
      synchronized (QUERY_CACHE) {
         tagGeneration++;
         tagNames = null;
         QUERY_CACHE.clear();
      }
   }

   private static boolean option(int which) {
      try {
         return switch (which) {
            case 0 -> TeiConfig.SEARCH_TOOLTIP_BY_DEFAULT.get();
            case 1 -> TeiConfig.SEARCH_MOD_NAME_BY_DEFAULT.get();
            default -> TeiConfig.SEARCH_TAGS_BY_DEFAULT.get();
         };
      } catch (Throwable var2) {
         return false;
      }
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

         if (j < n && "@#$".indexOf(q.charAt(j)) >= 0) {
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
      String key = "" + (option(0) ? 49 : 48) + (option(1) ? 49 : 48) + (option(2) ? 49 : 48) + raw;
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

      for (String tok : tokens(raw.trim())) {
         if (tok.equals("|")) {
            if (!current.isEmpty()) {
               alternatives.add(current);
            }

            current = new ArrayList<>();
         } else if (!tok.equals("&")) {
            boolean neg = tok.startsWith("-") && tok.length() > 1;
            String t = neg ? tok.substring(1) : tok;
            SearchIndex.Kind kind = SearchIndex.Kind.DEFAULT;
            if (t.startsWith("@")) {
               kind = SearchIndex.Kind.MOD;
            } else if (t.startsWith("#")) {
               kind = SearchIndex.Kind.TAG;
            } else if (t.startsWith("$")) {
               kind = SearchIndex.Kind.TOOLTIP;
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
            return t.match(s.namespace()) || t.match(s.modName());
         case TOOLTIP:
            return t.match(s.tooltip());
         case TAG:
            return tagMatch(t, s.stack());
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
               return !q.modByDefault || !t.match(s.namespace()) && !t.match(s.modName()) ? q.tagsByDefault && tagMatch(t, s.stack()) : true;
            }
      }
   }

   private static boolean tagMatch(SearchIndex.Term t, ItemStack stack) {
      return t.tagItems != null && t.tagItems.contains(stack.getItem());
   }

   private static Set<Item> tagItems(SearchIndex.Term t) {
      // Items compare by identity, so an open-addressing identity set gives the same answers with no per-entry nodes.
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
         // One sequential pass with a single reusable subject: the fields are precomputed lowercase strings, so this
         // is cheaper than fanning out over the common pool and avoids a subject object + stream buffers per item.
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
         return this.names[this.i];
      }

      @Override
      public String namespace() {
         return this.index.namespaces[this.i];
      }

      @Override
      public String modName() {
         return this.index.modNames.getOrDefault(this.index.namespaces[this.i], "");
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
               return SearchIndex.this.modNames.computeIfAbsent(this.namespace(), SearchIndex::modName);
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
      TAG;
   }

   public static final class Query {
      private final List<List<SearchIndex.Term>> alternatives;
      final boolean tooltipByDefault;
      final boolean modByDefault;
      final boolean tagsByDefault;
      final boolean needsTooltips;

      private Query(List<List<SearchIndex.Term>> alternatives) {
         this.alternatives = alternatives;
         this.tooltipByDefault = SearchIndex.option(0);
         this.modByDefault = SearchIndex.option(1);
         this.tagsByDefault = SearchIndex.option(2);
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

      boolean match(String s) {
         if (s == null) {
            return false;
         } else {
            return this.regex != null ? this.regex.matcher(s).find() : s.contains(this.text);
         }
      }

      boolean matchTag(SearchIndex.TagName t) {
         return this.match(t.id) || t.name != null && this.match(t.name);
      }
   }
}
