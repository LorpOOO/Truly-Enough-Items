package dev.lorp.tei.lootview.core.language;

import org.jetbrains.annotations.NotNull;

public interface IMultiKey {
   @NotNull
   String singular();

   @NotNull
   String plural();
}
