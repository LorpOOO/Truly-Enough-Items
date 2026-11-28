package dev.lorp.tei.compat.ae2.integration.modules.jei;

import appeng.api.stacks.GenericStack;
import appeng.client.gui.AEBaseScreen;
import appeng.menu.AEBaseMenu;
import appeng.menu.slot.FakeSlot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

class GhostIngredientHandler implements IGhostIngredientHandler<AEBaseScreen<?>> {
   public <I> List<IGhostIngredientHandler.Target<I>> getTargetsTyped(AEBaseScreen<?> gui, ITypedIngredient<I> ingredient, boolean doStart) {
      ItemStack wrapped = wrapDraggedItem(ingredient.getType(), ingredient.getIngredient());
      if (wrapped == null) {
         return Collections.emptyList();
      } else {
         List<IGhostIngredientHandler.Target<I>> targets = new ArrayList<>();
         addItemStackTargets(gui, targets, wrapped, ingredient.getType());
         return targets;
      }
   }

   @Nullable
   private static <T> ItemStack wrapDraggedItem(IIngredientType<T> type, T ingredient) {
      return VanillaTypes.ITEM_STACK.castIngredient(ingredient).or(() -> {
         GenericStack genericStack = GenericEntryStackHelper.ingredientToStack(type, ingredient);
         return genericStack != null ? Optional.of(GenericStack.wrapInItemStack(genericStack)) : Optional.empty();
      }).orElse(null);
   }

   private static <I> void addItemStackTargets(
      AEBaseScreen<?> gui, List<IGhostIngredientHandler.Target<I>> targets, ItemStack draggedStack, IIngredientType<I> type
   ) {
      for (Slot slot : ((AEBaseMenu)gui.getMenu()).slots) {
         if (slot.isActive() && slot instanceof FakeSlot) {
            FakeSlot fakeSlot = (FakeSlot)slot;
            if (fakeSlot.canSetFilterTo(draggedStack)) {
               targets.add(new GhostIngredientHandler.ItemSlotTarget<>(type, gui, fakeSlot));
            }
         }
      }
   }

   @Override
   public void onComplete() {
   }

   private static class ItemSlotTarget<I> implements IGhostIngredientHandler.Target<I> {
      private final IIngredientType<I> type;
      private final FakeSlot slot;
      private final Rect2i area;

      public ItemSlotTarget(IIngredientType<I> type, AEBaseScreen<?> screen, FakeSlot slot) {
         this.type = type;
         this.slot = slot;
         this.area = new Rect2i(screen.getGuiLeft() + slot.x, screen.getGuiTop() + slot.y, 16, 16);
      }

      @Override
      public Rect2i getArea() {
         return this.area;
      }

      @Override
      public void accept(I ingredient) {
         ItemStack wrapped = GhostIngredientHandler.wrapDraggedItem(this.type, ingredient);
         if (wrapped != null) {
            this.slot.setFilterTo(wrapped);
         }
      }
   }
}
