package dev.lorp.tei.lootview.core.api;

import org.jetbrains.annotations.NotNull;

public interface ICoreCommonUtils<TConfig> {
   @NotNull
   TConfig getConfiguration();
}
