package dev.lorp.tei.lootview.neoforge.datagen;

import dev.lorp.tei.lootview.datagen.LanguageHolder;
import net.minecraft.data.PackOutput;

class LanguageProvider extends net.neoforged.neoforge.common.data.LanguageProvider {
   public LanguageProvider(PackOutput output, String locale) {
      super(output, "tei", locale);
   }

   protected void addTranslations() {
      LanguageHolder.TRANSLATION_MAP.forEach(this::add);
   }
}
