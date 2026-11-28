package dev.lorp.tei.client.transfer;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.TeiKeys;
import dev.lorp.tei.core.IndexManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class SyntheticFavorites {
   private SyntheticFavorites() {
   }

   public static List<Component> tooltip(Favorites.Entry entry) {
      if (entry != null && entry.recipe() != null && !entry.display()) {
         AbstractContainerScreen<?> hs = RecipeTransfer.handledScreen();
         if (hs == null) {
            return List.of();
         } else {
            TeiDisplay d = IndexManager.get().byRecipeId(entry.recipe());
            if (d == null) {
               return List.of();
            } else {
               Transfer t = RecipeTransfer.find(d);
               long batches = t != null ? t.batches() : -1L;
               if (batches < 0L) {
                  batches = inventoryBatches(d);
               }

               List<Component> out = new ArrayList<>();
               Component craftKey = null;
               if (t != null && TeiConfig.HELP_LEVEL.get() != TeiConfig.HelpLevel.NONE) {
                  craftKey = CraftBinds.bindText(List.of(TeiKeys.CRAFT_ALL_TO_INVENTORY, TeiKeys.CRAFT_ALL));
               }

               if (batches <= 0L) {
                  out.add(Component.translatableWithFallback("tooltip.emi.synfav.uncraftable", "Unable to craft §cany§r batches"));
               } else if (t != null && !t.canCraft()) {
                  out.add(Component.translatableWithFallback("tooltip.emi.synfav.partially_craftable", "Able to craft §dsome§r batches"));
               } else {
                  out.add(Component.translatableWithFallback("tooltip.emi.synfav.fully_craftable", "Able to craft §aall %s§r batches", new Object[]{batches}));
                  if (craftKey != null) {
                     out.add(
                        Component.translatableWithFallback(
                           "tooltip.emi.synfav.craft_all", "Press %s to craft all §9%s§r batches", new Object[]{craftKey, batches}
                        )
                     );
                  }
               }

               return out;
            }
         }
      } else {
         return List.of();
      }
   }

   private static long inventoryBatches(TeiDisplay d) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return 0L;
      } else {
         List<List<ItemStack>> ingredients = new ArrayList<>();

         for (TeiSlot s : d.slots()) {
            if (s.role() == TeiSlot.Role.INPUT && !s.stacks().isEmpty()) {
               ingredients.add(s.stacks());
            }
         }

         List<ItemStack> inv = new ArrayList<>();

         for (ItemStack sx : player.getInventory().items) {
            if (!sx.isEmpty()) {
               inv.add(sx);
            }
         }

         return SlotFill.maxBatches(ingredients, inv);
      }
   }
}
