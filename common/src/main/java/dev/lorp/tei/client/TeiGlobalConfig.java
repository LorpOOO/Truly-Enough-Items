package dev.lorp.tei.client;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.config.TeiConfigSpec;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.Util;
import org.slf4j.Logger;

public final class TeiGlobalConfig {
   private static final Logger LOG = LogUtils.getLogger();
   public static boolean useGlobalConfig = false;
   private static boolean startupHandled;

   private TeiGlobalConfig() {
   }

   public static File getGlobalFolder() {
      String s = switch (Util.getPlatform()) {
         case WINDOWS -> {
            String appData = System.getenv("APPDATA");
            yield (appData != null && !appData.isBlank() ? appData : System.getProperty("user.home") + "/AppData/Roaming") + "/.minecraft";
         }
         case OSX -> System.getProperty("user.home") + "/Library/Application Support/minecraft";
         default -> System.getProperty("user.home") + "/.minecraft";
      };
      return new File(s + "/global/tei");
   }

   private static File flagFile() {
      return new File(getGlobalFolder(), "global.css");
   }

   private static File configFile() {
      return new File(getGlobalFolder(), "tei.css");
   }

   public static void startup() {
      if (!startupHandled) {
         startupHandled = true;

         try {
            File flag = flagFile();
            if (flag.isFile()) {
               String text = Files.readString(flag.toPath(), StandardCharsets.UTF_8);
               useGlobalConfig = text.replaceAll("\\s", "").contains("use-global:true");
            }

            if (useGlobalConfig && configFile().isFile()) {
               load();
            }
         } catch (Exception var2) {
            LOG.error("[tei] Error reading global config", var2);
         }

         TeiConfig.captureStartup();
      }
   }

   public static void setGlobalState(boolean useGlobal) {
      try {
         File folder = getGlobalFolder();
         folder.mkdirs();
         ConfigIO.writeAtomic(flagFile().toPath(), "#global {\n\tuse-global: " + useGlobal + ";\n}\n");
         useGlobalConfig = useGlobal;
         if (useGlobal) {
            if (configFile().isFile()) {
               backupLocal();
               load();
            } else {
               write();
            }
         }
      } catch (Exception var2) {
         LOG.error("[tei] Error writing global config", var2);
      }
   }

   public static boolean hasGlobalFile() {
      try {
         return configFile().isFile();
      } catch (Exception var1) {
         return false;
      }
   }

   private static void backupLocal() {
      try {
         java.nio.file.Path local = dev.lorp.tei.platform.Services.PLATFORM.configDir().resolve("tei-client.toml");
         if (Files.isRegularFile(local)) {
            Files.copy(local, local.resolveSibling("tei-client.toml.before-global.bak"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (Exception var1) {
         LOG.warn("[tei] Could not back up the local config before switching to the global one", var1);
      }
   }

   public static void save() {
      if (useGlobalConfig) {
         try {
            write();
         } catch (Exception var1) {
            LOG.error("[tei] Error writing global config", var1);
         }
      }
   }

   private static void write() throws Exception {
      Map<String, StringBuilder> sections = new LinkedHashMap<>();

      for (TeiConfigSpec.ConfigValue<?> v : TeiConfig.values()) {
         List<String> path = v.getPath();
         String section = path.size() > 1 ? String.join(".", path.subList(0, path.size() - 1)) : "general";
         String key = path.get(path.size() - 1);
         StringBuilder sb = sections.computeIfAbsent(section, sx -> new StringBuilder());
         Object value = v.get();
         if (value instanceof List) {
            List<?> list = (List<?>)value;
            if (list.isEmpty()) {
               sb.append('\t').append(key).append(": [];\n");
            }

            for (Object o : list) {
               sb.append('\t').append(key).append(": \"").append(escape(String.valueOf(o))).append("\";\n");
            }
         } else if (value instanceof String s) {
            sb.append('\t').append(key).append(": \"").append(escape(s)).append("\";\n");
         } else if (value instanceof Enum<?> e) {
            sb.append('\t').append(key).append(": ").append(e.name()).append(";\n");
         } else {
            sb.append('\t').append(key).append(": ").append(value).append(";\n");
         }
      }

      StringBuilder out = new StringBuilder("/** TEI Config */\n");

      for (Entry<String, StringBuilder> e : sections.entrySet()) {
         out.append("\n#").append(e.getKey()).append(" {\n").append(e.getValue()).append("}\n");
      }

      getGlobalFolder().mkdirs();
      ConfigIO.writeAtomic(configFile().toPath(), out.toString());
   }

   private static void load() throws Exception {
      Map<String, List<String>> raw = new LinkedHashMap<>();
      String section = "";

      for (String line : Files.readAllLines(configFile().toPath(), StandardCharsets.UTF_8)) {
         String t = line.trim();
         if (t.startsWith("#")) {
            section = t.substring(1).replace("{", "").trim();
         } else if (t.contains(":") && t.endsWith(";") && !t.startsWith("/") && !t.startsWith("*")) {
            int c = t.indexOf(58);
            String key = section + "." + t.substring(0, c).trim();
            String value = t.substring(c + 1, t.length() - 1).trim();
            raw.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
         }
      }

      for (TeiConfigSpec.ConfigValue<?> v : TeiConfig.values()) {
         String key = String.join(".", v.getPath());
         List<String> values = raw.get(key);
         if (values != null && !values.isEmpty()) {
            try {
               apply(v, values);
            } catch (Exception var8) {
               LOG.warn("[tei] Ignoring bad global config value {} ({})", key, var8.toString());
            }
         }
      }
   }

   private static String escape(String s) {
      return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
   }

   private static String unquote(String s) {
      if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
         String in = s.substring(1, s.length() - 1);
         if (in.indexOf('\\') < 0) {
            return in;
         }

         StringBuilder out = new StringBuilder(in.length());

         for (int i = 0; i < in.length(); i++) {
            char c = in.charAt(i);
            if (c == '\\' && i + 1 < in.length()) {
               char n = in.charAt(++i);
               out.append(n == 'n' ? '\n' : n);
            } else {
               out.append(c);
            }
         }

         return out.toString();
      } else {
         return s;
      }
   }

   private static void apply(TeiConfigSpec.ConfigValue<?> v, List<String> values) {
      Object current = v.get();
      Object parsed;
      if (current instanceof List) {
         List<String> list = new ArrayList<>();

         for (String s : values) {
            if (!s.equals("[]")) {
               list.add(unquote(s));
            }
         }

         parsed = list;
      } else if (current instanceof Boolean) {
         String b = values.get(0).trim();
         if (!b.equals("true") && !b.equals("false")) {
            throw new IllegalArgumentException("not a boolean: " + b);
         }

         parsed = Boolean.parseBoolean(b);
      } else if (current instanceof Integer) {
         parsed = Integer.parseInt(values.get(0));
      } else if (current instanceof Enum<?> e) {
         parsed = Enum.valueOf(e.getDeclaringClass(), values.get(0));
      } else {
         parsed = unquote(values.get(0));
      }

      if (!v.isValid(parsed)) {
         throw new IllegalArgumentException("out of range: " + parsed);
      }

      ((TeiConfigSpec.ConfigValue<Object>)v).set(parsed);
   }
}
