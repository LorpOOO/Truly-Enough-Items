package mezz.jei.common.util;

import java.util.Locale;
import net.minecraft.client.resources.language.I18n;

public final class Translator {
   private Translator() {
   }

   public static String translateToLocal(String key) {
      return I18n.get(key);
   }

   public static String translateToLocalFormatted(String key, Object... format) {
      return I18n.get(key, format);
   }

   public static String toLowercaseWithLocale(String string) {
      return string.toLowerCase(Locale.ROOT);
   }
}
