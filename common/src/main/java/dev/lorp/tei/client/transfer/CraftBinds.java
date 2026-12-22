package dev.lorp.tei.client.transfer;

import com.mojang.datafixers.util.Either;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.Craftables;
import dev.lorp.tei.client.DefaultRecipes;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.History;
import dev.lorp.tei.client.TeiBind;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiKeys;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.plugin.vanilla.VanillaPlugin;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class CraftBinds {
   private CraftBinds() {
   }

   private static double mouseX() {
      Minecraft mc = Minecraft.getInstance();
      return mc.mouseHandler.xpos() * (double)mc.getWindow().getGuiScaledWidth() / (double)mc.getWindow().getScreenWidth();
   }

   private static double mouseY() {
      Minecraft mc = Minecraft.getInstance();
      return mc.mouseHandler.ypos() * (double)mc.getWindow().getGuiScaledHeight() / (double)mc.getWindow().getScreenHeight();
   }

   public static boolean onMouse(Screen screen, double mouseX, double mouseY, int button) {
      return !ItemListOverlay.INSTANCE.overSelection(mouseX, mouseY) && handle(screen, mouseX, mouseY, b -> b.matchesMouse(button));
   }

   public static boolean onKey(Screen screen, int keyCode, int scanCode) {
      return ItemListOverlay.INSTANCE.searchFocused() ? false : handle(screen, mouseX(), mouseY(), b -> b.matchesKey(keyCode, scanCode));
   }

   private static boolean handle(Screen screen, double mx, double my, Predicate<TeiBind> pressed) {
      if (ItemListOverlay.supports(screen) && !ItemListOverlay.INSTANCE.isDragging()) {
         AbstractContainerScreen<?> hs = RecipeTransfer.handledScreen();
         if (hs != null && hs.getMenu().getCarried().isEmpty()) {
            Favorites.Entry open = ItemListOverlay.INSTANCE.openRecipeAt(mx, my);
            if (open != null && open.recipe() != null) {
               return pinned(open, pressed, ItemListOverlay.INSTANCE.openRecipeHover() == null);
            }

            Favorites.Entry entry = ItemListOverlay.INSTANCE.hovered(mx, my);
            if (entry != null && entry.display() && entry.recipe() != null) {
               return pinned(entry, pressed, true);
            }

            if (entry != null && !entry.display() && Favorites.folderOf(entry.stack()) == null
               && (pressed.test(TeiKeys.QUICK_CRAFT_ALL) || pressed.test(TeiKeys.QUICK_CRAFT))) {
               TeiDisplay recipe = entry.recipe() != null ? IndexManager.get().byRecipeId(entry.recipe(), entry.stack()) : preferred(entry.stack(), true);
               int amount = pressed.test(TeiKeys.QUICK_CRAFT_ALL) ? Integer.MAX_VALUE : 1;
               if (recipe != null && RecipeTransfer.perform(recipe, amount, Transfer.Destination.NONE)) {
                  Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                  return true;
               } else {
                  return false;
               }
            }

            if (entry != null && !entry.display() && Favorites.folderOf(entry.stack()) == null) {
               Transfer.Destination destination = null;
               boolean all = false;
               if (pressed.test(TeiKeys.CRAFT_ALL_TO_INVENTORY)) {
                  destination = Transfer.Destination.INVENTORY;
                  all = true;
               } else if (pressed.test(TeiKeys.CRAFT_ONE_TO_INVENTORY)) {
                  destination = Transfer.Destination.INVENTORY;
               } else if (pressed.test(TeiKeys.CRAFT_ONE_TO_CURSOR)) {
                  destination = Transfer.Destination.CURSOR;
               } else if (pressed.test(TeiKeys.CRAFT_ALL)) {
                  destination = Transfer.Destination.NONE;
                  all = true;
               } else if (pressed.test(TeiKeys.CRAFT_ONE)) {
                  destination = Transfer.Destination.NONE;
               }

               if (destination == null) {
                  return false;
               } else {
                  boolean craftable = isCraftable(screen, entry);
                  TeiDisplay recipe = entry.recipe() != null
                     ? IndexManager.get().byRecipeId(entry.recipe(), entry.stack())
                     : (craftable ? preferred(entry.stack(), true) : null);
                  if (recipe == null) {
                     return false;
                  } else if (RecipeTransfer.perform(recipe, all ? Integer.MAX_VALUE : 1, destination)) {
                     if (craftable && TeiConfig.MISCRAFT_PREVENTION.get()) {
                        Craftables.hold(mx, my);
                     }

                     Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                     return true;
                  } else {
                     return false;
                  }
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean pinned(Favorites.Entry open, Predicate<TeiBind> pressed, boolean offSlot) {
      Transfer.Destination destination = null;
      boolean all = false;
      if (pressed.test(TeiKeys.CRAFT_ALL_TO_INVENTORY)) {
         destination = Transfer.Destination.INVENTORY;
         all = true;
      } else if (pressed.test(TeiKeys.CRAFT_ALL)) {
         destination = Transfer.Destination.NONE;
         all = true;
      } else if (offSlot && pressed.test(TeiKeys.CRAFT_ONE_TO_INVENTORY)) {
         destination = Transfer.Destination.INVENTORY;
      } else if (offSlot && pressed.test(TeiKeys.CRAFT_ONE_TO_CURSOR)) {
         destination = Transfer.Destination.CURSOR;
      }

      if (destination == null) {
         return false;
      } else {
         TeiDisplay recipe = IndexManager.get().byRecipeId(open.recipe(), open.stack());
         if (recipe != null && RecipeTransfer.perform(recipe, all ? Integer.MAX_VALUE : 1, destination)) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
         } else {
            return false;
         }
      }
   }

   private static boolean isCraftable(Screen screen, Favorites.Entry entry) {
      if (entry.recipe() != null) {
         return false;
      } else {
         for (ItemStack s : Craftables.get(screen)) {
            if (s == entry.stack()) {
               return true;
            }
         }

         for (ItemStack sx : History.crafts()) {
            if (sx == entry.stack()) {
               return true;
            }
         }

         return false;
      }
   }

   @Nullable
   public static TeiDisplay preferred(ItemStack stack, boolean requireCraftable) {
      TeiDisplay best = null;
      int bestWeight = -1;
      ResourceLocation def = DefaultRecipes.get(stack);

      for (TeiDisplay d : IndexManager.get().recipesFor(stack)) {
         if (d.usableForRecipeTree()) {
            Transfer t = RecipeTransfer.find(d);
            if (t != null) {
               int weight = 0;
               if (t.canCraft()) {
                  weight += 16;
               } else if (requireCraftable) {
                  continue;
               }

               if (def != null && def.equals(d.id())) {
                  weight += 4;
               }

               if (d.category() == VanillaPlugin.CRAFTING) {
                  weight += 2;
               }

               if (weight > bestWeight) {
                  bestWeight = weight;
                  best = d;
               }
            }
         }
      }

      return best;
   }

   public static void onTooltip(ItemStack hovered, List<Either<FormattedText, TooltipComponent>> elements) {
   }

   @Nullable
   static Component bindText(List<TeiBind> preference) {
      for (TeiBind b : preference) {
         if (b.isBound()) {
            return b.getBindText();
         }
      }

      return null;
   }
}
