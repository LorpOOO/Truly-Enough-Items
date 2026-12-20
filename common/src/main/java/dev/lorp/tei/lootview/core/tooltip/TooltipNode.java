package dev.lorp.tei.lootview.core.tooltip;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.api.ICoreClientUtils;
import dev.lorp.tei.lootview.core.api.ICoreServerUtils;
import dev.lorp.tei.lootview.core.language.CoreLang;
import dev.lorp.tei.lootview.core.manager.CorePluginManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public class TooltipNode {
   public static final ChatFormatting TEXT_STYLE = ChatFormatting.GOLD;
   public static final ChatFormatting VALUE_STYLE = ChatFormatting.AQUA;
   public static final ChatFormatting ERROR_STYLE = ChatFormatting.RED;
   public static final short FLAG_ARRAY = 1;
   public static final short FLAG_ADVANCED = 2;
   public static final short FLAG_ERROR = 4;
   public static final short FLAG_EMPTY = 8;
   public static final short FLAG_RAW_KEY = 16;
   public static final short FLAG_HAS_KEY = 32;
   public static final short FLAG_HAS_VALUE = 64;
   public static final short FLAG_COMPONENT = 128;
   public static final short FLAG_INDEX_KEY = 256;
   private static final Logger LOGGER = LogUtils.getLogger();
   @Nullable
   private final String key;
   @Nullable
   private final String[] values;
   @Nullable
   private final Component component;
   private final short flags;
   private final List<TooltipNode> children;
   private static final Pattern SNAKE_NAME = Pattern.compile("[a-z][a-z0-9]*(_[a-z0-9]+)*");
   private static final Pattern ENUM_NAME = Pattern.compile("[A-Z][A-Z]{3,}(_[A-Z0-9]+)*|[A-Z][A-Z0-9]*(_[A-Z0-9]+)+");

   TooltipNode(CacheKey cacheKey) {
      this.key = cacheKey.key();
      this.values = cacheKey.values() != null ? cacheKey.values().toArray(new String[0]) : null;
      this.component = cacheKey.componentValue();
      this.flags = cacheKey.flags();
      this.children = cacheKey.children();
   }

   @Nullable
   public String[] getValues() {
      return this.values;
   }

   @Nullable
   public Component getComponent() {
      return this.component;
   }

   public boolean hasChildren() {
      return !this.children.isEmpty();
   }

   public boolean hasKey() {
      return (this.flags & 32) != 0;
   }

   public boolean hasAdvanced() {
      if (this.is((short)8)) {
         return false;
      } else if (this.is((short)2)) {
         return true;
      } else {
         for (TooltipNode child : this.children) {
            if (child.hasAdvanced()) {
               return true;
            }
         }

         return false;
      }
   }

   public boolean isHiddenWithoutDetails() {
      if (!this.is((short)8) && !this.is((short)2)) {
         if (!this.is((short)32) && !this.is((short)64) && !this.is((short)128) && !this.children.isEmpty()) {
            for (TooltipNode child : this.children) {
               if (!child.isHiddenWithoutDetails()) {
                  return false;
               }
            }

            return true;
         } else {
            return false;
         }
      } else {
         return true;
      }
   }

   public boolean isEmpty(boolean isAdvanced) {
      return this.is((short)8) ? true : this.is((short)2) && !isAdvanced;
   }

   public List<Component> getComponents(int indentLevel, boolean isAdvanced) {
      if (this.isEmpty(isAdvanced)) {
         return List.of();
      } else {
         List<Component> lines = new ArrayList<>();
         MutableComponent currentLine = this.indent(indentLevel);
         boolean hasContent = this.is((short)32) || this.is((short)64) || this.is((short)128);
         boolean isBranching = this.is((short)1) || !this.children.isEmpty() || hasContent && indentLevel > 0;
         if (indentLevel > 0 && isBranching) {
            currentLine.append(Component.literal("-> ").withStyle(ChatFormatting.DARK_GRAY));
         }

         if (this.is((short)32)) {
            assert this.key != null;

            if (this.is((short)16)) {
               this.appendRawKey(currentLine);
               this.appendValuesAndComponentWithColon(currentLine);
            } else {
               this.appendTranslatableKeyWithValuesAndComponent(currentLine);
            }
         } else {
            this.appendValuesAncComponentDirectly(currentLine);
         }

         String rawText = currentLine.getString().replace("->", "").trim();
         if (!rawText.isEmpty() || this.is((short)4)) {
            lines.add(currentLine);
         }

         int childIndent = !this.is((short)32) && !this.is((short)64) && !this.is((short)128) ? indentLevel : indentLevel + 1;

         for (TooltipNode child : this.children) {
            lines.addAll(child.getComponents(childIndent, isAdvanced));
         }

         return lines;
      }
   }

   private boolean is(short flag) {
      return (this.flags & flag) != 0;
   }

   private void appendRawKey(MutableComponent line) {
      assert this.key != null;

      if (!this.key.isEmpty() && this.key.charAt(0) == '\ue000') {
         line.append(translateMarked(this.key).withStyle(TEXT_STYLE));
      } else {
         line.append(Component.literal(SNAKE_NAME.matcher(this.key).matches() ? TooltipBuilder.prettify(this.key) : this.key).withStyle(TEXT_STYLE));
         if (!this.children.isEmpty() && !this.is((short)64) || this.is((short)1)) {
            line.append(Component.literal(":").withStyle(TEXT_STYLE));
         }
      }
   }

   private void appendTranslatableKeyWithValuesAndComponent(MutableComponent line) {
      assert this.key != null;

      if (this.is((short)64)) {
         assert this.values != null;

         Object[] valArgs = new Object[this.values.length];

         for (int i = 0; i < this.values.length; i++) {
            valArgs[i] = this.formatValue(this.values[i]);
         }

         line.append(Component.translatable(this.key, valArgs).withStyle(TEXT_STYLE));
      } else if (this.is((short)128)) {
         assert this.component != null;

         line.append(Component.translatable(this.key, new Object[]{this.component.copy().withStyle(VALUE_STYLE)}).withStyle(TEXT_STYLE));
      } else {
         line.append(Component.translatable(this.key).withStyle(TEXT_STYLE));
      }
   }

   private void appendValuesAndComponentWithColon(MutableComponent line) {
      if (this.is((short)64)) {
         assert this.values != null;

         line.append(Component.literal(": ").withStyle(TEXT_STYLE));

         for (int i = 0; i < this.values.length; i++) {
            if (i > 0) {
               line.append(Component.literal(" "));
            }

            line.append(this.formatValue(this.values[i]));
         }
      }

      if (this.is((short)128)) {
         assert this.component != null;

         line.append(Component.literal(": ").withStyle(TEXT_STYLE));
         line.append(this.component).withStyle(VALUE_STYLE);
      }
   }

   private void appendValuesAncComponentDirectly(MutableComponent line) {
      if (this.is((short)64)) {
         assert this.values != null;

         for (int i = 0; i < this.values.length; i++) {
            if (i > 0) {
               line.append(Component.literal(" "));
            }

            line.append(this.formatValue(this.values[i]));
         }
      } else if (this.is((short)128)) {
         assert this.component != null;

         line.append(this.component.copy().withStyle(VALUE_STYLE));
      }
   }

   @NotNull
   private MutableComponent indent(int level) {
      return Component.literal("  ".repeat(level));
   }

   @NotNull
   private MutableComponent formatValue(String value) {
      MutableComponent comp;
      if (!value.isEmpty() && value.charAt(0) == '\ue000') {
         comp = translateMarked(value);
      } else if (!this.is((short)4) && ENUM_NAME.matcher(value).matches()) {
         comp = Component.literal(TooltipBuilder.prettify(value));
      } else {
         comp = Component.literal(value);
      }

      return this.is((short)4) ? comp.withStyle(ERROR_STYLE) : comp.withStyle(VALUE_STYLE);
   }

   @NotNull
   private static MutableComponent translateMarked(String marked) {
      String body = marked.substring(1);
      int sep = body.indexOf(57345);
      return sep >= 0 ? Component.translatableWithFallback(body.substring(0, sep), body.substring(sep + 1)) : Component.translatable(body);
   }

   public void encode(ICoreServerUtils<?> utils, RegistryFriendlyByteBuf buf) {
      int keyIndex = -1;
      short flags = this.flags;
      if (this.key != null) {
         keyIndex = utils.getTranslationKeyIndex(this.key);
         if (keyIndex != -1) {
            flags = (short)(flags | 256);
         }
      }

      buf.writeShort(flags);
      if (!this.is((short)8)) {
         if (this.is((short)32)) {
            if (keyIndex >= 0) {
               buf.writeVarInt(keyIndex);
            } else {
               assert this.key != null;

               buf.writeUtf(this.key);
            }
         }

         if (this.is((short)128)) {
            assert this.component != null;

            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, this.component);
         }

         if (this.is((short)64)) {
            assert this.values != null;

            buf.writeVarInt(this.values.length);

            for (String value : this.values) {
               buf.writeUtf(value);
            }
         }

         buf.writeVarInt(this.children.size());

         for (TooltipNode child : this.children) {
            buf.writeVarInt(utils.getTooltipCache().getNodeId(child));
         }
      }
   }

   @NotNull
   public static RawTooltipNode decodeRaw(ICoreClientUtils<?, ?, ?> utils, RegistryFriendlyByteBuf buf) {
      short flags = buf.readShort();
      String key = null;
      String[] values = null;
      Component component = null;
      if ((flags & 8) != 0) {
         return new RawTooltipNode(null, null, null, flags, List.of());
      } else {
         if ((flags & 32) != 0) {
            if ((flags & 256) != 0) {
               key = utils.getTranslationKey(buf.readVarInt());
               if (key == null) {
                  LOGGER.warn("Unable to decode indexed key! Version mismatch!");
                  key = CoreLang.Utils.NOT_IMPLEMENTED.singular();
               }
            } else {
               key = buf.readUtf();
            }
         }

         if ((flags & 128) != 0) {
            component = (Component)ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
         }

         if ((flags & 64) != 0) {
            int valCount = buf.readVarInt();
            values = new String[valCount];

            for (int i = 0; i < valCount; i++) {
               values[i] = buf.readUtf();
            }
         }

         int childCount = buf.readVarInt();
         List<Integer> children = new ArrayList<>(childCount);

         for (int i = 0; i < childCount; i++) {
            children.add(buf.readVarInt());
         }

         return new RawTooltipNode(key, values, component, flags, children);
      }
   }

   @NotNull
   public static TooltipNode empty() {
      return empty(CorePluginManager.INSTANCE.serverRegistry.getTooltipCache());
   }

   /** Empty node in the given palette; client-side nodes must pass the client palette (there is no server registry on a remote client). */
   @NotNull
   public static TooltipNode empty(TooltipNodePalette cache) {
      return getOrCreate(cache, null, null, null, (short)8, Collections.emptyList());
   }

   @NotNull
   public static TooltipNode getOrCreate(
      TooltipNodePalette cache, @Nullable String key, @Nullable String[] values, @Nullable Component component, short flags, List<TooltipNode> children
   ) {
      if ((flags & 8) != 0) {
         cache.getOrCreate(new CacheKey(null, null, null, (short)8, Collections.emptyList()));
      }

      List<String> valList = null;
      if ((flags & 64) != 0) {
         assert values != null;

         valList = new ArrayList<>(values.length);

         for (String value : values) {
            valList.add(value.intern());
         }
      }

      return cache.getOrCreate(new CacheKey(key != null ? key.intern() : null, valList, component, flags, List.copyOf(children)));
   }
}
