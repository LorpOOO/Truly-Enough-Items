package mezz.jei.library.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/** The part of JEI's internal RecipeUtil that JEI plugins call directly (e.g. Eternal Starlight's drying and geyser pages). */
public final class RecipeUtil {
   private RecipeUtil() {
   }

   public static ItemStack getResultItem(Recipe<?> recipe) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return ItemStack.EMPTY;
      }

      RegistryAccess access = mc.level.registryAccess();
      ItemStack out = recipe.getResultItem(access);
      return out == null ? ItemStack.EMPTY : out;
   }

   public static ItemStack getResultItem(RecipeHolder<?> holder) {
      return getResultItem(holder.value());
   }
}
