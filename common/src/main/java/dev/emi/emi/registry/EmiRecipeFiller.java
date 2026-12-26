package dev.emi.emi.registry;

import com.google.common.collect.Lists;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.transfer.SlotFill;
import dev.lorp.tei.client.transfer.Transfer;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "IfStatementWithIdenticalBranches", "rawtypes", "unchecked", "unused"
})
public class EmiRecipeFiller {
   public static volatile Map<MenuType<?>, List<EmiRecipeHandler<?>>> handlers = Map.of();

   public static <T extends AbstractContainerMenu> List<EmiRecipeHandler<T>> getAllHandlers(AbstractContainerScreen<T> screen) {
      if (screen == null) {
         return List.of();
      } else {
         try {
            MenuType<?> type = screen.getMenu().getType();
            List<EmiRecipeHandler<?>> list = handlers.get(type);
            if (list != null) {
               return Lists.newArrayList((Iterable)list);
            }
         } catch (Throwable ignored) {
         }

         return List.of();
      }
   }

   public static <T extends AbstractContainerMenu> EmiRecipeHandler<T> getFirstValidHandler(EmiRecipe recipe, AbstractContainerScreen<T> screen) {
      for (EmiRecipeHandler handler : getAllHandlers(screen)) {
         try {
            if (handler.supportsRecipe(recipe)) {
               return handler;
            }
         } catch (Throwable ignored) {
         }
      }

      return null;
   }

   public static boolean isSupported(EmiRecipe recipe) {
      for (List<EmiRecipeHandler<?>> list : handlers.values()) {
         for (EmiRecipeHandler<?> handler : list) {
            if (handler.supportsRecipe(recipe) && handler.alwaysDisplaySupport(recipe)) {
               return true;
            }
         }
      }

      AbstractContainerScreen<?> hs = EmiApi.getHandledScreen();
      return hs != null && getFirstValidHandler(recipe, hs) != null;
   }

   public static <T extends AbstractContainerMenu> boolean performFill(
      EmiRecipe recipe, AbstractContainerScreen<T> screen, EmiCraftContext.Type type, EmiCraftContext.Destination destination, int amount
   ) {
      EmiRecipeHandler<T> handler = getFirstValidHandler(recipe, screen);
      if (handler != null && handler.supportsRecipe(recipe)) {
         EmiPlayerInventory inv = handler.getInventory(screen);
         EmiCraftContext<T> context = new EmiCraftContext<>(screen, inv, type, destination, amount);
         if (handler.canCraft(recipe, context)) {
            boolean crafted = handler.craft(recipe, context);
            if (crafted && Minecraft.getInstance().screen != screen) {
               Minecraft.getInstance().setScreen(screen);
            }

            return crafted;
         }
      }

      return false;
   }

   @Nullable
   private static List<ItemStack> spread(List<ItemStack> desired, List<EmiRecipeFiller.DiscoveredItem> discovered, List<Slot> sources, List<Slot> crafting) {
      return dev.lorp.tei.client.transfer.SlotFill.everything()
         ? dev.lorp.tei.client.transfer.SlotFill.spread(desired, i -> discovered.get(i) != null && discovered.get(i).catalyst(), sources, crafting)
         : desired;
   }

   @Nullable
   public static <T extends AbstractContainerMenu> List<ItemStack> getStacks(
      StandardRecipeHandler<T> handler, EmiRecipe recipe, AbstractContainerScreen<T> screen, int amount
   ) {
      try {
         T menu = screen.getMenu();
         if (handler != null) {
            List<Slot> slots = handler.getInputSources(menu);
            List<Slot> craftingSlots = handler.getCraftingSlots(recipe, menu);
            List<EmiIngredient> ingredients = recipe.getInputs();
            List<EmiRecipeFiller.DiscoveredItem> discovered = Lists.newArrayList();
            Object2IntMap<EmiStack> weightDivider = new Object2IntOpenHashMap();

            for (int i = 0; i < ingredients.size(); i++) {
               List<EmiRecipeFiller.DiscoveredItem> d = Lists.newArrayList();
               EmiIngredient ingredient = ingredients.get(i);
               List<EmiStack> emiStacks = ingredient.getEmiStacks();
               if (ingredient.isEmpty()) {
                  discovered.add(null);
               } else {
                  for (EmiStack stack : emiStacks) {
                     label146:
                     for (Slot s : slots) {
                        ItemStack ss = s.getItem();
                        if (EmiStack.of(s.getItem()).isEqual(stack)) {
                           for (EmiRecipeFiller.DiscoveredItem di : d) {
                              if (ItemStack.isSameItemSameComponents(ss, di.stack)) {
                                 di.amount = di.amount + ss.getCount();
                                 continue label146;
                              }
                           }

                           d.add(new EmiRecipeFiller.DiscoveredItem(stack, ss, ss.getCount(), (int)ingredient.getAmount(), ss.getMaxStackSize()));
                        }
                     }
                  }

                  EmiRecipeFiller.DiscoveredItem biggest = null;

                  for (EmiRecipeFiller.DiscoveredItem dix : d) {
                     if (biggest == null) {
                        biggest = dix;
                     } else if (dev.lorp.tei.client.transfer.SlotFill.isDirty(biggest.stack, biggest.ingredient.getItemStack())
                        != dev.lorp.tei.client.transfer.SlotFill.isDirty(dix.stack, dix.ingredient.getItemStack())) {
                        if (dev.lorp.tei.client.transfer.SlotFill.isDirty(biggest.stack, biggest.ingredient.getItemStack())) {
                           biggest = dix;
                        }
                     } else {
                        int a = dix.amount / (weightDivider.getOrDefault(dix.ingredient, 0) + dix.consumed);
                        int ba = biggest.amount / (weightDivider.getOrDefault(biggest.ingredient, 0) + biggest.consumed);
                        if (ba < a) {
                           biggest = dix;
                        }
                     }
                  }

                  if (biggest == null || i >= craftingSlots.size()) {
                     return null;
                  }

                  Slot slot = craftingSlots.get(i);
                  if (slot == null) {
                     return null;
                  }

                  weightDivider.put(biggest.ingredient, weightDivider.getOrDefault(biggest.ingredient, 0) + biggest.consumed);
                  biggest.max = Math.min(biggest.max, slot.getMaxStackSize());
                  discovered.add(biggest);
               }
            }

            if (discovered.isEmpty()) {
               return null;
            }

            List<EmiRecipeFiller.DiscoveredItem> unique = Lists.newArrayList();

            label114:
            for (EmiRecipeFiller.DiscoveredItem dixx : discovered) {
               if (dixx != null) {
                  for (EmiRecipeFiller.DiscoveredItem ui : unique) {
                     if (ItemStack.isSameItemSameComponents(dixx.stack, ui.stack)) {
                        ui.consumed = ui.consumed + dixx.consumed;
                        continue label114;
                     }
                  }

                  unique.add(new EmiRecipeFiller.DiscoveredItem(dixx.ingredient, dixx.stack, dixx.amount, dixx.consumed, dixx.max));
               }
            }

            int maxAmount = Integer.MAX_VALUE;

            for (EmiRecipeFiller.DiscoveredItem uix : unique) {
               if (!uix.catalyst()) {
                  maxAmount = Math.min(maxAmount, uix.amount / Math.max(1, uix.consumed));
                  maxAmount = Math.min(maxAmount, uix.max);
               }
            }

            maxAmount = (int)Math.min(maxAmount, (long)amount + (long)batchesAlreadyPresent(recipe, handler, screen));
            if (maxAmount == 0) {
               return null;
            }

            List<ItemStack> desired = Lists.newArrayList();

            for (EmiRecipeFiller.DiscoveredItem dixxx : discovered) {
               if (dixxx != null) {
                  ItemStack is = dixxx.stack.copy();
                  int a = dixxx.catalyst() ? dixxx.consumed : dixxx.consumed * maxAmount;
                  is.setCount(a);
                  desired.add(is);
               } else {
                  desired.add(ItemStack.EMPTY);
               }
            }

            return spread(desired, discovered, slots, craftingSlots);
         }
      } catch (Exception var21) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Error collecting stacks for EMI recipe fill", var21);
      }

      return null;
   }

   public static <T extends AbstractContainerMenu> int batchesAlreadyPresent(
      EmiRecipe recipe, StandardRecipeHandler<T> handler, AbstractContainerScreen<T> screen
   ) {
      List<EmiIngredient> inputs = recipe.getInputs();
      List<ItemStack> stacks = Lists.newArrayList();
      Slot output = handler.getOutputSlot(screen.getMenu());
      if (output != null
         && !output.getItem().isEmpty()
         && !recipe.getOutputs().isEmpty()
         && !ItemStack.matches(output.getItem(), recipe.getOutputs().getFirst().getItemStack())) {
         return 0;
      } else {
         for (Slot slot : handler.getCraftingSlots(recipe, screen.getMenu())) {
            if (slot != null) {
               stacks.add(slot.getItem());
            } else {
               stacks.add(ItemStack.EMPTY);
            }
         }

         long amount = Long.MAX_VALUE;

         for (int i = 0; i < inputs.size(); i++) {
            EmiIngredient input = inputs.get(i);
            if (i >= stacks.size()) {
               return 0;
            }

            if (input.isEmpty()) {
               if (!stacks.get(i).isEmpty()) {
                  return 0;
               }
            } else {
               EmiStack es = EmiStack.of(stacks.get(i));
               Iterator var11 = input.getEmiStacks().iterator();

               EmiStack v;
               do {
                  if (!var11.hasNext()) {
                     return 0;
                  }

                  v = (EmiStack)var11.next();
               } while (v.isEmpty() || !v.isEqual(es) || es.getAmount() < v.getAmount());

               amount = Math.min(amount, es.getAmount() / Math.max(1L, v.getAmount()));
            }
         }

         return amount < Long.MAX_VALUE && amount > 0L ? (int)amount : 0;
      }
   }

   public static <T extends AbstractContainerMenu> boolean clientFill(
      StandardRecipeHandler<T> handler, EmiRecipe recipe, AbstractContainerScreen<T> screen, List<ItemStack> stacks, EmiCraftContext.Destination destination
   ) {
      T menu = screen.getMenu();
      return SlotFill.clientFill(
         menu,
         handler.getInputSources(menu),
         handler.getCraftingSlots(recipe, menu),
         handler.getOutputSlot(menu),
         stacks,
         Transfer.Destination.values()[destination.ordinal()]
      );
   }

   private static class DiscoveredItem {
      private static final Comparison COMPARISON = Comparison.DEFAULT_COMPARISON;
      public final EmiStack ingredient;
      public final ItemStack stack;
      public int consumed;
      public int amount;
      public int max;

      public DiscoveredItem(EmiStack ingredient, ItemStack stack, int amount, int consumed, int max) {
         this.ingredient = ingredient;
         this.stack = stack.copy();
         this.amount = amount;
         this.consumed = consumed;
         this.max = max;
      }

      public boolean catalyst() {
         try {
            return this.ingredient.getRemainder().isEqual(this.ingredient, COMPARISON);
         } catch (Throwable var2) {
            return false;
         }
      }
   }
}
