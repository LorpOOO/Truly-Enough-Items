package mezz.jei.common.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class ErrorUtil {
   private ErrorUtil() {
   }

   public static String getItemStackInfo(@Nullable ItemStack stack) {
      return stack == null
         ? "null"
         : stack + " " + BuiltInRegistries.ITEM.getKey(stack.getItem()) + " components:" + stack.getComponentsPatch();
   }

   public static <T> T checkNotNull(@Nullable T object, String name) {
      if (object == null) {
         throw new NullPointerException(name + " must not be null.");
      }

      return object;
   }
}
