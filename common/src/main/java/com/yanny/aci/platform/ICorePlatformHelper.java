package com.yanny.aci.platform;

import com.yanny.aci.api.ICorePlugin;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.HolderLookup.Provider;
import org.jetbrains.annotations.NotNull;

public interface ICorePlatformHelper<T extends ICorePlugin<?, ?, ?>> {
   @NotNull
   List<T> getPlugins();

   @NotNull
   Path getConfiguration();

   @NotNull
   Provider getLookupProvider();
}
