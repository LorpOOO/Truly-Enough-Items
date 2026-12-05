package dev.lorp.tei.compat.descriptions;

import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.List;

public final class VersionRanges {
   private VersionRanges() {
   }

   public static boolean modInRange(String modId, String range) {
      return Services.PLATFORM.modVersion(modId).map(v -> contains(range, v)).orElse(false);
   }

   public static boolean contains(String spec, String version) {
      spec = spec.replace(" ", "");
      if (spec.isEmpty()) {
         return true;
      } else if (!spec.startsWith("[") && !spec.startsWith("(")) {
         return compare(version, spec) >= 0;
      } else {
         for (String r : split(spec)) {
            boolean lowInc = r.startsWith("[");
            boolean highInc = r.endsWith("]");
            String body = r.substring(1, r.length() - 1);
            int comma = body.indexOf(44);
            String low = comma < 0 ? body : body.substring(0, comma);
            String high = comma < 0 ? body : body.substring(comma + 1);
            boolean ok = true;
            if (!low.isEmpty()) {
               int c = compare(version, low);
               ok = lowInc ? c >= 0 : c > 0;
            }

            if (ok && !high.isEmpty()) {
               int c = compare(version, high);
               ok = highInc ? c <= 0 : c < 0;
            }

            if (ok) {
               return true;
            }
         }

         return false;
      }
   }

   private static List<String> split(String spec) {
      List<String> out = new ArrayList<>();
      int start = 0;

      for (int i = 0; i < spec.length(); i++) {
         char c = spec.charAt(i);
         if (c == ']' || c == ')') {
            out.add(spec.substring(start, i + 1));
            start = i + 2;
         }
      }

      return out;
   }

   static int compare(String a, String b) {
      String[] x = a.split("[.\\-+]");
      String[] y = b.split("[.\\-+]");

      for (int i = 0; i < Math.max(x.length, y.length); i++) {
         String p = i < x.length ? x[i] : "0";
         String q = i < y.length ? y[i] : "0";

         int c;
         try {
            c = Long.compare(Long.parseLong(p), Long.parseLong(q));
         } catch (NumberFormatException var9) {
            c = p.compareTo(q);
         }

         if (c != 0) {
            return c;
         }
      }

      return 0;
   }
}
