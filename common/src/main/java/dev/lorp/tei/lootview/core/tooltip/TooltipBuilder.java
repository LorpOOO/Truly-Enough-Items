package dev.lorp.tei.lootview.core.tooltip;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.language.IMultiKey;
import dev.lorp.tei.lootview.core.manager.CorePluginManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public class TooltipBuilder {
   private static final Logger LOGGER = LogUtils.getLogger();
   static final char TRANSLATE_MARKER = '\ue000';
   static final char FALLBACK_MARKER = '\ue001';
   private IMultiKey translatableKey;
   private String rawKey;
   private String[] values;
   private Component componentValue;
   private boolean isArray = false;
   private boolean isAdvancedOnly = false;
   private boolean isError = false;
   private boolean isEmptyForced = false;
   private boolean forceVisible = false;
   private final List<TooltipNode> children = new ArrayList<>();

   @NotNull
   public static String translate(String key) {
      return "\ue000" + key;
   }

   @NotNull
   public static String translate(String key, String fallback) {
      return "\ue000" + key + "\ue001" + fallback;
   }

   @NotNull
   public static String prettify(String name) {
      String s = name.replace('_', ' ').replace('/', ' ').trim().toLowerCase(Locale.ROOT);
      return s.isEmpty() ? name : Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }

   @NotNull
   static String stringify(Object o) {
      return o instanceof Boolean b ? translate(b ? "tei.lootview.core.util.yes" : "tei.lootview.core.util.no", b ? "Yes" : "No") : String.valueOf(o);
   }

   @NotNull
   public static TooltipBuilder empty() {
      TooltipBuilder builder = new TooltipBuilder();
      builder.isEmptyForced = true;
      return builder;
   }

   @NotNull
   public static TooltipBuilder array(Consumer<TooltipBuilder> logic) {
      TooltipBuilder builder = new TooltipBuilder();
      builder.isArray = true;
      logic.accept(builder);
      return builder;
   }

   @NotNull
   public static TooltipBuilder array(Consumer<TooltipBuilder> logic, IMultiKey key) {
      TooltipBuilder outer = new TooltipBuilder();
      TooltipBuilder inner = new TooltipBuilder();
      inner.isArray = true;
      inner.key(key);
      logic.accept(inner);
      outer.isArray = true;
      outer.add(inner);
      return outer;
   }

   @NotNull
   public static TooltipBuilder branch(Consumer<TooltipBuilder> logic) {
      TooltipBuilder builder = new TooltipBuilder();
      logic.accept(builder);
      return builder;
   }

   @NotNull
   public static TooltipBuilder value(Object... v) {
      TooltipBuilder builder = new TooltipBuilder();
      builder.values = new String[v.length];

      for (int i = 0; i < v.length; i++) {
         builder.values[i] = stringify(v[i]);
      }

      return builder;
   }

   @NotNull
   public static TooltipBuilder keyOnly(String key) {
      return keyOnly(new TooltipBuilder.MultiKey(key, key));
   }

   @NotNull
   public static TooltipBuilder keyOnly(IMultiKey key) {
      TooltipBuilder builder = new TooltipBuilder();
      builder.key(key);
      builder.forceVisible = true;
      return builder;
   }

   @NotNull
   public static TooltipBuilder keyValue(String k, Object... v) {
      TooltipBuilder builder = new TooltipBuilder();
      builder.rawKey = k;
      builder.values = new String[v.length];

      for (int i = 0; i < v.length; i++) {
         builder.values[i] = stringify(v[i]);
      }

      return builder;
   }

   @NotNull
   public static TooltipBuilder error(String msg) {
      TooltipBuilder builder = new TooltipBuilder();
      builder.isError = true;
      builder.values = new String[]{msg};
      return builder;
   }

   @NotNull
   public static TooltipBuilder component(Provider provider, Component component) {
      TooltipBuilder builder = new TooltipBuilder();
      builder.componentValue = component;
      return builder;
   }

   private TooltipBuilder() {
   }

   public TooltipBuilder isAdvancedTooltip() {
      this.isAdvancedOnly = true;
      return this;
   }

   public TooltipBuilder add(TooltipBuilder builder) {
      TooltipNode node = builder.build();
      if (node != TooltipNode.empty()) {
         this.children.add(node);
      }

      return this;
   }

   public TooltipBuilder add(TooltipNode node) {
      if (node != TooltipNode.empty()) {
         this.children.add(node);
      }

      return this;
   }

   public TooltipNode build(String k) {
      return this.key(k).build();
   }

   public TooltipNode build(IMultiKey mk) {
      return this.key(mk).build();
   }

   public TooltipBuilder key(String k) {
      this.translatableKey = new TooltipBuilder.MultiKey(k, k);
      return this;
   }

   public TooltipBuilder key(IMultiKey mk) {
      this.translatableKey = mk;
      return this;
   }

   public TooltipBuilder rawKey(String k) {
      this.rawKey = k;
      return this;
   }

   public void showEmpty() {
      this.forceVisible = true;
   }

   public boolean hasKey() {
      return this.rawKey != null || this.translatableKey != null;
   }

   public TooltipNode build() {
      return this.build(CorePluginManager.INSTANCE.serverRegistry.getTooltipCache());
   }

   /** Builds into the given palette; client-side nodes must pass the client palette (there is no server registry on a remote client). */
   public TooltipNode build(TooltipNodePalette cache) {
      if (this.isEmptyForced) {
         return TooltipNode.empty(cache);
      } else if (!this.forceVisible && this.values == null && this.componentValue == null && this.children.isEmpty()) {
         return TooltipNode.empty(cache);
      } else {
         String finalKeyStr = this.rawKey;
         String[] finalValues = this.values;
         Component finalComponent = this.componentValue;
         short finalFlags = this.getFlags();
         List<TooltipNode> finalChildren = new ArrayList<>(this.children);
         if (this.translatableKey != null && this.rawKey == null) {
            boolean isSingleSimpleChild = !finalChildren.isEmpty() && !finalChildren.getFirst().hasChildren() && !finalChildren.getFirst().hasKey();
            boolean parentIsEligible = finalValues == null && finalComponent == null && !this.isError;
            boolean potentiallyMergeable = parentIsEligible && isSingleSimpleChild;
            boolean canBeMerged = potentiallyMergeable && !this.isArray && finalChildren.size() == 1;
            boolean hasMultiKey = !Objects.equals(this.translatableKey.plural(), this.translatableKey.singular());
            if (canBeMerged && hasMultiKey) {
               TooltipNode child = finalChildren.getFirst();
               finalKeyStr = this.translatableKey.singular();
               finalValues = child.getValues();
               finalComponent = child.getComponent();
               if (finalValues != null) {
                  finalFlags = (short)(finalFlags | 64);
               }

               if (finalComponent != null) {
                  finalFlags = (short)(finalFlags | 128);
               }

               finalChildren.clear();
            } else {
               if (potentiallyMergeable) {
                  if (!hasMultiKey) {
                     LOGGER.info("Tooltip {} could be merged if defined singular form in {}", this.translatableKey.plural(), TooltipContext.get());
                  }

                  if (this.isArray) {
                     LOGGER.info("Tooltip {} could be merged if it wasn't forced to be an array in {}", this.translatableKey.plural(), TooltipContext.get());
                  }
               }

               if (!hasMultiKey || !finalChildren.isEmpty() && this.values == null) {
                  finalKeyStr = this.translatableKey.plural();
               } else {
                  finalKeyStr = this.translatableKey.singular();
               }
            }
         }

         return TooltipNode.getOrCreate(cache, finalKeyStr, finalValues, finalComponent, finalFlags, finalChildren);
      }
   }

   private short getFlags() {
      short flags = 0;
      if (this.isArray) {
         flags = (short)(flags | 1);
      }

      if (this.isAdvancedOnly) {
         flags = (short)(flags | 2);
      }

      if (this.isError) {
         flags = (short)(flags | 4);
      }

      if (this.rawKey != null) {
         flags = (short)(flags | 16);
      }

      if (this.translatableKey != null || this.rawKey != null) {
         flags = (short)(flags | 32);
      }

      if (this.values != null && this.values.length > 0) {
         flags = (short)(flags | 64);
      }

      if (this.componentValue != null) {
         flags = (short)(flags | 128);
      }

      return flags;
   }

   public static record MultiKey(String singular, String plural) implements IMultiKey {
   }
}
