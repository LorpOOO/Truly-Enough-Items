package dev.lorp.tei.lootview.core.language;

import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

public final class CoreLang {
   public static final Map<String, String> TRANSLATION_MAP = new HashMap<>();

   public static void register(Class<? extends ITooltipKey> enumClass) {
      for (ITooltipKey entry : enumClass.getEnumConstants()) {
         TRANSLATION_MAP.put(entry.singular(), entry.englishSingular());
         TRANSLATION_MAP.put(entry.plural(), entry.englishPlural());
      }
   }

   static {
      register(CoreLang.Utils.class);
   }

   public static enum Utils implements ITooltipKey {
      AUTO_DETECTED("auto_detected", "Auto-detected: %s"),
      NOT_IMPLEMENTED("missing", "Not implemented: %s"),
      REMOVED("removed", "REMOVED"),
      YES("yes", "Yes"),
      NO("no", "No"),
      SHIFT_FOR_DETAILS("shift_for_details", "Hold Shift for details");

      private final Translation translation;

      private Utils(String k, String e) {
         this.translation = new Translation("tei.lootview.core.util." + k, e);
      }

      @NotNull
      @Override
      public Translation getTranslation() {
         return this.translation;
      }
   }
}
