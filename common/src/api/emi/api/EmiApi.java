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
      try {
         return dev.lorp.tei.client.Cheats.isCheatMode();
      } catch (Throwable t) {
         return false;
      }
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
      try {
         return hovered(mouseX, mouseY, includeStandard);
      } catch (Throwable t) {
         return EmiStackInteraction.EMPTY;
      }
   }

   public static EmiStackInteraction getHoveredStack(boolean includeStandard) {
      double mx = client.mouseHandler.xpos() * (double)client.getWindow().getGuiScaledWidth() / (double)client.getWindow().getScreenWidth();
      double my = client.mouseHandler.ypos() * (double)client.getWindow().getGuiScaledHeight() / (double)client.getWindow().getScreenHeight();
      return getHoveredStack((int)mx, (int)my, includeStandard);
   }

   /**
    * What is under the cursor, in EMI's order: TEI's own panels (item list, bookmarks, pinned windows, the recipe
    * screen), then mods' stack providers, then (with includeStandard) the screen's hovered slot. Fluids are handed out
    * as fluid stacks, a recipe result together with its recipe.
    */
   private static EmiStackInteraction hovered(int mx, int my, boolean includeStandard) {
      ItemStack pinned = dev.lorp.tei.client.gui.PinnedOverlay.INSTANCE.hoveredStack();
      if (pinned != null && !pinned.isEmpty()) {
         return new EmiStackInteraction(emi(pinned));
      }

      dev.lorp.tei.client.Favorites.Entry entry = dev.lorp.tei.client.gui.ItemListOverlay.INSTANCE.hovered(mx, my);
      if (entry != null && !entry.stack().isEmpty()) {
         return new EmiStackInteraction(emi(entry.stack()));
      }

      ItemStack open = dev.lorp.tei.client.gui.ItemListOverlay.INSTANCE.openRecipeHover();
      if (open != null && !open.isEmpty()) {
         return new EmiStackInteraction(emi(open));
      }

      if (client.screen instanceof RecipeScreen rs) {
         ItemStack st = rs.hoveredStack();
         if (st != null && !st.isEmpty()) {
            EmiRecipe context = dev.lorp.tei.plugin.external.WidgetPlugin.emiRecipeOf(rs.hoveredOutputRecipe());
            return new EmiStackInteraction(emi(st), context, false);
         }

         return EmiStackInteraction.EMPTY;
      }

      if (client.screen != null) {
         ItemStack provided = dev.lorp.tei.plugin.external.WidgetPlugin.providedStack(client.screen, mx, my);
         if (provided == null || provided.isEmpty()) {
            provided = dev.lorp.tei.plugin.external.CatalogScreens.ingredientAt(client.screen, mx, my);
         }

         if (provided != null && !provided.isEmpty()) {
            return new EmiStackInteraction(emi(provided));
         }
      }

      if (includeStandard && client.screen instanceof AbstractContainerScreen<?> hs) {
         Slot slot = hs.hoveredSlot;
         if (slot != null && slot.hasItem()) {
            return new EmiStackInteraction(EmiStack.of(slot.getItem()), null, false);
         }
      }

      return EmiStackInteraction.EMPTY;
   }

   /** A TEI stack as EMI sees it: fluids as fluid stacks. */
   private static EmiStack emi(ItemStack stack) {
      EmiStack s = dev.lorp.tei.plugin.external.WidgetPlugin.indexStack(stack);
      return s != null ? s : EmiStack.of(stack);
   }

   @Nullable
   public static EmiRecipe getRecipeContext(EmiIngredient stack) {
      if (client.screen instanceof RecipeScreen rs) {
         return dev.lorp.tei.plugin.external.WidgetPlugin.emiRecipeOf(rs.hoveredOutputRecipe());
      }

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
      client.setScreen(new dev.lorp.tei.client.gui.RecipeTreeScreen(client.screen));
   }

   public static void focusRecipe(EmiRecipe recipe) {
      if (recipe != null) {
         displayRecipe(recipe);
      }
   }

   private static ItemStack firstItem(EmiIngredient stack) {
      if (stack == null) {
         return ItemStack.EMPTY;
      } else {
         for (EmiStack s : stack.getEmiStacks()) {
            // Fluids open TEI's fluid entry, like EMI shows recipes and uses of a fluid.
            if (s.getKey() instanceof net.minecraft.world.level.material.Fluid f && f != net.minecraft.world.level.material.Fluids.EMPTY) {
               return dev.lorp.tei.client.FluidIngredients.stack(f);
            }

            ItemStack is = s.getItemStack();
            if (!is.isEmpty()) {
               return is;
            }
         }

         return ItemStack.EMPTY;
      }
   }
}
