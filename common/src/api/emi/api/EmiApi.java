package dev.emi.emi.api;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.EmiRecipeManager;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import dev.emi.emi.registry.EmiRecipes;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.transfer.RecipeTransfer;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class EmiApi {
   private static final Minecraft client = Minecraft.getInstance();

   public static List<EmiStack> getIndexStacks() {
      try {
         return IndexManager.get().itemList().stream().map(EmiStack::of).toList();
      } catch (Throwable var1) {
         return List.of();
      }
   }

   public static EmiRecipeManager getRecipeManager() {
      return EmiRecipes.manager;
   }

   public static boolean isCheatMode() {
      return false;
   }

   // The search box is TEI's item list search: AE2's "synchronise with EMI search" and the like read and write it here.
   public static String getSearchText() {
      try {
         String s = dev.lorp.tei.client.gui.ItemListOverlay.INSTANCE.searchText();
         return s == null ? "" : s;
      } catch (Throwable t) {
         return "";
      }
   }

   public static void setSearchText(String text) {
      try {
         String next = text == null ? "" : text;
         if (!next.equals(getSearchText())) {
            dev.lorp.tei.client.gui.ItemListOverlay.INSTANCE.setSearchText(next);
         }
      } catch (Throwable ignored) {
      }
   }

   public static boolean isSearchFocused() {
      try {
         return dev.lorp.tei.client.gui.ItemListOverlay.INSTANCE.searchFocused();
      } catch (Throwable t) {
         return false;
      }
   }

   public static EmiStackInteraction getHoveredStack(int mouseX, int mouseY, boolean includeStandard) {
      return getHoveredStack(includeStandard);
   }

   public static EmiStackInteraction getHoveredStack(boolean includeStandard) {
      try {
         if (client.screen instanceof RecipeScreen rs) {
            ItemStack st = rs.hoveredStack();
            if (st != null && !st.isEmpty()) {
               return new EmiStackInteraction(EmiStack.of(st));
            }
         } else if (includeStandard && client.screen instanceof AbstractContainerScreen<?> hs) {
            Slot slot = hs.hoveredSlot;
            if (slot != null && slot.hasItem()) {
               return new EmiStackInteraction(EmiStack.of(slot.getItem()), null, false);
            }
         }
      } catch (Throwable var4) {
      }

      return EmiStackInteraction.EMPTY;
   }

   @Nullable
   public static EmiRecipe getRecipeContext(EmiIngredient stack) {
      return null;
   }

   public static AbstractContainerScreen<?> getHandledScreen() {
      return RecipeTransfer.handledScreen();
   }

   public static void displayAllRecipes() {
      RecipeIndex index = IndexManager.get();
      if (!index.categories().isEmpty()) {
         RecipeScreen.openAll(index.categories().get(0));
      }
   }

   public static void displayRecipeCategory(EmiRecipeCategory category) {
      TeiCategory c = IndexManager.get().category(EmiRecipes.teiCategoryId(category));
      if (c != null) {
         RecipeScreen.openCategory(c);
      }
   }

   public static void displayRecipe(EmiRecipe recipe) {
      ResourceLocation id = EmiRecipes.teiRecipeId(recipe);
      if (id != null) {
         ItemStack fallback = ItemStack.EMPTY;

         for (EmiStack s : recipe.getOutputs()) {
            if (!s.getItemStack().isEmpty()) {
               fallback = s.getItemStack();
               break;
            }
         }

         RecipeScreen.openPinned(id, fallback);
      }
   }

   public static void displayRecipes(EmiIngredient stack) {
      ItemStack st = firstItem(stack);
      if (!st.isEmpty()) {
         RecipeScreen.open(st, false);
      }
   }

   public static void displayUses(EmiIngredient stack) {
      ItemStack st = firstItem(stack);
      if (!st.isEmpty()) {
         RecipeScreen.open(st, true);
      }
   }

   public static void viewRecipeTree() {
   }

   public static void focusRecipe(EmiRecipe recipe) {
   }

   private static ItemStack firstItem(EmiIngredient stack) {
      if (stack == null) {
         return ItemStack.EMPTY;
      } else {
         for (EmiStack s : stack.getEmiStacks()) {
            ItemStack is = s.getItemStack();
            if (!is.isEmpty()) {
               return is;
            }
         }

         return ItemStack.EMPTY;
      }
   }
}
