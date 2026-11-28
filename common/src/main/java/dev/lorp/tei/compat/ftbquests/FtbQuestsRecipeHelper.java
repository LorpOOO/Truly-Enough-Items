package dev.lorp.tei.compat.ftbquests;

import dev.architectury.fluid.FluidStack;
import dev.ftb.mods.ftblibrary.config.Tristate;
import dev.ftb.mods.ftblibrary.ui.input.Key;
import dev.ftb.mods.ftbquests.integration.RecipeModHelper;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.HiddenStacks;
import dev.lorp.tei.client.TeiKeys;
import dev.lorp.tei.client.gui.ItemListOverlay;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * FTB Quests' recipe-mod hook implemented directly, so the per-frame calls it makes while drawing tasks
 * ({@code isRecipeModAvailable} from {@code ItemTask.addMouseOverText}) are plain interface calls instead of a dynamic
 * proxy dispatch. Only used when it implements every abstract method of the installed FTB Quests' interface
 * ({@link #fits()}); otherwise {@link FtbQuestsCompat} keeps its reflective proxy.
 */
final class FtbQuestsRecipeHelper implements RecipeModHelper {
   @Override
   public void refreshAll(RecipeModHelper.Components components) {
      FtbQuestsCompat.scheduleRefresh();
   }

   @Override
   public void refreshRecipes(QuestObjectBase object) {
      FtbQuestsCompat.scheduleRefresh();
   }

   @Override
   public void showRecipes(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         Minecraft.getInstance().execute(() -> ItemListOverlay.openRecipes(stack, false));
      }
   }

   @Override
   public void showRecipes(FluidStack fluid) {
      if (fluid != null && !fluid.isEmpty()) {
         this.showRecipes(FluidIngredients.stack(fluid.getFluid()));
      }
   }

   @Override
   public boolean isRecipeModAvailable() {
      return true;
   }

   @Override
   public Tristate toggleBookmark(ItemStack stack) {
      Favorites.Entry e = new Favorites.Entry(stack.copyWithCount(1), null);
      Favorites.toggle(e);
      return Favorites.contains(e) ? Tristate.TRUE : Tristate.FALSE;
   }

   @Override
   public void updateItemsDynamic(Collection<ItemStack> remove, Collection<ItemStack> add) {
      if (remove != null && !remove.isEmpty()) {
         HiddenStacks.setRuntimeRemoved(remove, true);
      }

      if (add != null && !add.isEmpty()) {
         HiddenStacks.setRuntimeRemoved(add, false);
      }
   }

   @Override
   public boolean isBookmarkKey(Key key) {
      return TeiKeys.matches(TeiKeys.FAVORITE, key.keyCode, key.scanCode);
   }

   @Override
   public String getHelperName() {
      return "TEI";
   }

   @Override
   public String toString() {
      return "TEI recipe helper";
   }

   /** True when this class implements every abstract method of the RecipeModHelper actually installed. */
   static boolean fits() {
      try {
         for (Method m : RecipeModHelper.class.getMethods()) {
            if (Modifier.isAbstract(m.getModifiers())
               && Modifier.isAbstract(FtbQuestsRecipeHelper.class.getMethod(m.getName(), m.getParameterTypes()).getModifiers())) {
               return false;
            }
         }

         return true;
      } catch (Throwable var5) {
         return false;
      }
   }
}
