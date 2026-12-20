package dev.lorp.tei.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TeiConfigSpec {
   private static final Logger LOG = LoggerFactory.getLogger("tei");
   private final List<TeiConfigSpec.ConfigValue<?>> values;
   private final Map<List<String>, String> comments;
   private final List<Runnable> loadListeners = new ArrayList<>();
   private final Map<String, String[]> unknown = new LinkedHashMap<>();
   @Nullable
   private Path file;
   private boolean loaded;

   private TeiConfigSpec(List<TeiConfigSpec.ConfigValue<?>> values, Map<List<String>, String> comments) {
      this.values = values;
      this.comments = comments;
   }

   public List<TeiConfigSpec.ConfigValue<?>> values() {
      return this.values;
   }

   public boolean isLoaded() {
      return this.loaded;
   }

   public void onLoad(Runnable listener) {
      this.loadListeners.add(listener);
      if (this.loaded) {
         listener.run();
      }
   }

   public void load(Path path) {
      this.file = path;
      if (Files.isRegularFile(path)) {
         try {
            Map<String, String[]> parts = new LinkedHashMap<>();
            Map<String, String> raw = TeiConfigSpec.Toml.read(Files.readString(path, StandardCharsets.UTF_8), parts);
            this.unknown.clear();

            for (TeiConfigSpec.ConfigValue<?> v : this.values) {
               String key = String.join(".", v.path);
               String text = raw.remove(key);
               if (text != null && !v.parseInto(text)) {
                  LOG.warn("[TEI] Ignoring invalid value {} = {} in {}; using {}", key, text, path.getFileName(), TeiConfigSpec.Toml.write(v.get()));
               }
            }

            for (Map.Entry<String, String> e : raw.entrySet()) {
               String[] sk = parts.get(e.getKey());
               if (sk != null && !sk[0].isEmpty()) {
                  this.unknown.put(e.getKey(), new String[]{sk[0], sk[1], e.getValue()});
               }
            }
         } catch (Exception var6) {
            LOG.warn("[TEI] Could not read {} ({}); using defaults for what could not be read", path, var6.toString());
            dev.lorp.tei.client.ConfigIO.backupCorrupt(path);
         }
      }

      this.loaded = true;
      this.save();

      for (Runnable r : this.loadListeners) {
         r.run();
      }
   }

   public void save() {
      if (this.file != null) {
         StringBuilder out = new StringBuilder();
         List<String> section = null;

         for (TeiConfigSpec.ConfigValue<?> v : this.values) {
            List<String> parent = v.path.subList(0, v.path.size() - 1);
            if (!parent.equals(section)) {
               section = parent;
               String c = this.comments.get(parent);
               out.append('\n');
               if (c != null) {
                  for (String line : c.split("\n")) {
                     out.append('#').append(line).append('\n');
                  }
               }

               if (!parent.isEmpty()) {
                  out.append('[').append(String.join(".", parent)).append("]\n");
               }
            }

            String indent = "\t".repeat(Math.max(0, parent.size()));
            out.append(indent).append(v.path.getLast()).append(" = ").append(TeiConfigSpec.Toml.write(v.get())).append('\n');
         }

         if (!this.unknown.isEmpty()) {
            out.append("\n#Keys this TEI version does not know (kept as they were)\n");
            String last = null;

            for (String[] u : this.unknown.values()) {
               if (!u[0].equals(last)) {
                  last = u[0];
                  out.append('[').append(u[0]).append("]\n");
               }

               String key = u[1].matches("[A-Za-z0-9_-]+") ? u[1] : TeiConfigSpec.Toml.quote(u[1]);
               out.append('\t').append(key).append(" = ").append(u[2]).append('\n');
            }
         }

         try {
            dev.lorp.tei.client.ConfigIO.writeAtomic(this.file, out.toString().stripLeading());
         } catch (IOException var11) {
            LOG.warn("[TEI] Could not write {}: {}", this.file, var11.toString());
         }
      }
   }

   public static final class BooleanValue extends TeiConfigSpec.ConfigValue<Boolean> {
      BooleanValue(List<String> path, boolean def) {
         super(path, def, o -> o instanceof Boolean);
      }
   }

   public static final class Builder {
      private final List<String> stack = new ArrayList<>();
      private final List<TeiConfigSpec.ConfigValue<?>> values = new ArrayList<>();
      private final Map<List<String>, String> comments = new LinkedHashMap<>();
      @Nullable
      private String pendingComment;

      public TeiConfigSpec.Builder comment(String comment) {
         this.pendingComment = comment;
         return this;
      }

      public TeiConfigSpec.Builder push(String path) {
         this.stack.add(path);
         if (this.pendingComment != null) {
            this.comments.put(List.copyOf(this.stack), this.pendingComment);
         }

         this.pendingComment = null;
         return this;
      }

      public TeiConfigSpec.Builder pop() {
         this.stack.removeLast();
         return this;
      }

      private List<String> path(String name) {
         this.pendingComment = null;
         List<String> p = new ArrayList<>(this.stack);
         p.add(name);
         return p;
      }

      private <V extends TeiConfigSpec.ConfigValue<?>> V add(V v) {
         this.values.add(v);
         return v;
      }

      public TeiConfigSpec.BooleanValue define(String path, boolean def) {
         return this.add(new TeiConfigSpec.BooleanValue(this.path(path), def));
      }

      public <T> TeiConfigSpec.ConfigValue<T> define(String path, T def, Predicate<Object> validator) {
         return this.add(new TeiConfigSpec.ConfigValue<>(this.path(path), def, validator));
      }

      public TeiConfigSpec.IntValue defineInRange(String path, int def, int min, int max) {
         return this.add(new TeiConfigSpec.IntValue(this.path(path), def, min, max));
      }

      public <E extends Enum<E>> TeiConfigSpec.EnumValue<E> defineEnum(String path, E def) {
         return this.add(new TeiConfigSpec.EnumValue<>(this.path(path), def));
      }

      public <T> TeiConfigSpec.ConfigValue<List<? extends T>> defineListAllowEmpty(
         String path, List<? extends T> def, Supplier<T> newElement, Predicate<Object> elementValidator
      ) {
         return this.add(new TeiConfigSpec.ConfigValue<>(this.path(path), def, o -> {
            if (o instanceof List<?> l && l.stream().allMatch(elementValidator)) {
               return true;
            }

            return false;
         }));
      }

      public TeiConfigSpec build() {
         return new TeiConfigSpec(List.copyOf(this.values), Map.copyOf(this.comments));
      }
   }

   public static class ConfigValue<T> {
      final List<String> path;
      private final T def;
      private final Predicate<Object> validator;
      private T value;

      ConfigValue(List<String> path, T def, Predicate<Object> validator) {
         this.path = List.copyOf(path);
         this.def = def;
         this.validator = validator;
         this.value = def;
      }

      public T get() {
         return this.value;
      }

      public void set(T value) {
         this.value = value;
      }

      public T getDefault() {
         return this.def;
      }

      public boolean isValid(Object value) {
         return value != null && this.validator.test(value);
      }

      public List<String> getPath() {
         return this.path;
      }

      public void save() {
      }

      boolean parseInto(String text) {
         Object parsed = TeiConfigSpec.Toml.parse(text, this.def);
         if (parsed != null && this.validator.test(parsed)) {
            this.value = (T)parsed;
            return true;
         } else {
            return false;
         }
      }
   }

   public static final class EnumValue<E extends Enum<E>> extends TeiConfigSpec.ConfigValue<E> {
      EnumValue(List<String> path, E def) {
         super(path, def, o -> def.getDeclaringClass().isInstance(o));
      }
   }

   public static final class IntValue extends TeiConfigSpec.ConfigValue<Integer> {
      IntValue(List<String> path, int def, int min, int max) {
         super(path, def, o -> {
            if (o instanceof Integer i && i >= min && i <= max) {
               return true;
            }

            return false;
         });
      }
   }

   static final class Toml {
      private Toml() {
      }

      static Map<String, String> read(String text, @Nullable Map<String, String[]> parts) {
         Map<String, String> out = new LinkedHashMap<>();
         String section = "";
         String pendingKey = null;
         StringBuilder pending = null;

         for (String raw : text.split("\\R")) {
            String line = stripComment(raw).trim();
            if (pending != null) {
               pending.append(' ').append(line);
               if (balanced(pending)) {
                  out.put(pendingKey, pending.toString().trim());
                  pending = null;
               }
            } else if (!line.isEmpty()) {
               if (line.startsWith("[") && line.endsWith("]") && !line.contains("=")) {
                  section = line.substring(1, line.length() - 1).trim();
               } else {
                  int eq = line.indexOf(61);
                  if (eq > 0) {
                     String key = line.substring(0, eq).trim();
                     if (key.startsWith("\"") && key.endsWith("\"") && key.length() >= 2) {
                        key = key.substring(1, key.length() - 1);
                     }

                     String full = section.isEmpty() ? key : section + "." + key;
                     if (parts != null) {
                        parts.put(full, new String[]{section, key});
                     }

                     String value = line.substring(eq + 1).trim();
                     if (value.startsWith("[") && !balanced(new StringBuilder(value))) {
                        pendingKey = full;
                        pending = new StringBuilder(value);
                     } else {
                        out.put(full, value);
                     }
                  }
               }
            }
         }

         return out;
      }

      private static boolean balanced(CharSequence s) {
         int depth = 0;
         boolean str = false;

         for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '"' || i != 0 && s.charAt(i - 1) == '\\') {
               if (!str && c == '[') {
                  depth++;
               } else if (!str && c == ']') {
                  depth--;
               }
            } else {
               str = !str;
            }
         }

         return depth <= 0;
      }

      private static String stripComment(String line) {
         boolean str = false;

         for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' && (i == 0 || line.charAt(i - 1) != '\\')) {
               str = !str;
            } else if (c == '#' && !str) {
               return line.substring(0, i);
            }
         }

         return line;
      }

      @Nullable
      static Object parse(String text, Object def) {
         try {
            if (def instanceof Boolean) {
               return text.equals("true") ? Boolean.TRUE : (text.equals("false") ? Boolean.FALSE : null);
            }

            if (def instanceof Integer) {
               return Integer.parseInt(text);
            }

            if (def instanceof Enum<?> e) {
               String name = unquote(text);
               for (Enum<?> c : e.getDeclaringClass().getEnumConstants()) {
                  if (c.name().equalsIgnoreCase(name)) {
                     return c;
                  }
               }

               return null;
            }

            if (def instanceof List) {
               String inner = text.trim();
               if (inner.startsWith("[") && inner.endsWith("]")) {
                  inner = inner.substring(1, inner.length() - 1).trim();
                  List<String> out = new ArrayList<>();
                  if (inner.isEmpty()) {
                     return out;
                  }

                  StringBuilder cur = new StringBuilder();
                  boolean str = false;

                  for (int i = 0; i < inner.length(); i++) {
                     char c = inner.charAt(i);
                     if (c == '\\' && str && i + 1 < inner.length()) {
                        cur.append(inner.charAt(++i));
                     } else if (c == '"') {
                        str = !str;
                     } else if (c == ',' && !str) {
                        out.add(cur.toString().trim());
                        cur.setLength(0);
                     } else if (str || !Character.isWhitespace(c)) {
                        cur.append(c);
                     }
                  }

                  if (!cur.isEmpty()) {
                     out.add(cur.toString().trim());
                  }

                  return out;
               }

               return null;
            }

            if (def instanceof String) {
               return unquote(text);
            }
         } catch (RuntimeException var8) {
         }

         return null;
      }

      private static String unquote(String s) {
         s = s.trim();
         if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length() - 1);
         }

         return s.replace("\\\"", "\"").replace("\\\\", "\\");
      }

      static String write(Object v) {
         if (v instanceof String s) {
            return quote(s);
         } else if (v instanceof Enum<?> e) {
            return quote(e.name());
         } else if (v instanceof List<?> l) {
            StringBuilder sb = new StringBuilder("[");

            for (int i = 0; i < l.size(); i++) {
               if (i > 0) {
                  sb.append(", ");
               }

               sb.append(quote(String.valueOf(l.get(i))));
            }

            return sb.append(']').toString();
         } else {
            return String.valueOf(v);
         }
      }

      static String quote(String s) {
         return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
      }
   }
}
