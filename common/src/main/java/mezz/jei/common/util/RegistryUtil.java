package mezz.jei.common.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;

public class RegistryUtil {
   public static <T> Registry<T> getRegistry(ResourceKey<? extends Registry<T>> key) {
      return getRegistryAccess().registryOrThrow(key);
   }

   public static RegistryAccess getRegistryAccess() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         throw new IllegalStateException("Registry access is unavailable because the level is null");
      }

      return mc.level.registryAccess();
   }
}
