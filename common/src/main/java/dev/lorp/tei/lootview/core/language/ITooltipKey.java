package dev.lorp.tei.lootview.core.language;

import org.jetbrains.annotations.NotNull;

public interface ITooltipKey extends IMultiKey {
   @NotNull
   @Override
   default String singular() {
      return this.getTranslation().singular();
   }

   @NotNull
   @Override
   default String plural() {
      return this.getTranslation().plural();
   }

   @NotNull
   Translation getTranslation();

   @NotNull
   default String englishSingular() {
      return this.getTranslation().sEng();
   }

   @NotNull
   default String englishPlural() {
      return this.getTranslation().pEng();
   }
}
