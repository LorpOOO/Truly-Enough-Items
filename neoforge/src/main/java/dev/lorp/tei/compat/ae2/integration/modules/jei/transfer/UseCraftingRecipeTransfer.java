package dev.lorp.tei.compat.ae2.integration.modules.jei.transfer;

import appeng.core.localization.ItemModText;
import appeng.integration.modules.itemlists.CraftingHelper;
import appeng.integration.modules.itemlists.TransferHelper;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.CraftingTermMenu.MissingIngredientSlots;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

public class UseCraftingRecipeTransfer<T extends CraftingTermMenu>
   extends AbstractTransferHandler
   implements IRecipeTransferHandler<T, RecipeHolder<CraftingRecipe>> {
   private final Class<T> menuClass;
   private final MenuType<T> menuType;
   private final IRecipeTransferHandlerHelper helper;

   public UseCraftingRecipeTransfer(Class<T> menuClass, MenuType<T> menuType, IRecipeTransferHandlerHelper helper) {
      this.menuClass = menuClass;
      this.menuType = menuType;
      this.helper = helper;
   }

   public IRecipeTransferError transferRecipe(
      T menu, RecipeHolder<CraftingRecipe> recipeHolder, IRecipeSlotsView display, Player player, boolean maxTransfer, boolean doTransfer
   ) {
      CraftingRecipe recipe = (CraftingRecipe)recipeHolder.value();
      if (recipe.getType() != RecipeType.CRAFTING) {
         return this.helper.createInternalError();
      } else if (recipe.getIngredients().isEmpty()) {
         return this.helper.createUserErrorWithTooltip(ItemModText.INCOMPATIBLE_RECIPE.text());
      } else if (!recipe.canCraftInDimensions(3, 3)) {
         return this.helper.createUserErrorWithTooltip(ItemModText.RECIPE_TOO_LARGE.text());
      } else {
         boolean craftMissing = AbstractContainerScreen.hasControlDown();
         List<IRecipeSlotView> inputSlots = display.getSlotViews(RecipeIngredientRole.INPUT);
         Map<Integer, Ingredient> slotToIngredientMap = this.helper.getGuiSlotIndexToIngredientMap(recipeHolder);
         MissingIngredientSlots missingSlots = menu.findMissingIngredients(slotToIngredientMap);
         if (missingSlots.missingSlots().size() == slotToIngredientMap.size()) {
            List<IRecipeSlotView> missingSlotViews = missingSlots.missingSlots()
               .stream()
               .map(idx -> idx < inputSlots.size() ? inputSlots.get(idx) : null)
               .filter(Objects::nonNull)
               .toList();
            return this.helper.createUserErrorForMissingSlots(ItemModText.NO_ITEMS.text(), missingSlotViews);
         } else {
            if (!doTransfer) {
               if (missingSlots.totalSize() != 0) {
                  int color = missingSlots.anyMissing() ? -2130729728 : -2142943745;
                  return new UseCraftingRecipeTransfer.ErrorRenderer(missingSlots, craftMissing, color);
               }
            } else {
               CraftingHelper.performTransfer(menu, recipeHolder.id(), recipe, craftMissing);
            }

            return null;
         }
      }
   }

   @Override
   public Class<T> getContainerClass() {
      return this.menuClass;
   }

   @Override
   public Optional<MenuType<T>> getMenuType() {
      return Optional.of(this.menuType);
   }

   @Override
   public mezz.jei.api.recipe.RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
      return RecipeTypes.CRAFTING;
   }

   private static record ErrorRenderer(MissingIngredientSlots indices, boolean craftMissing, int color) implements IRecipeTransferError {
      @Override
      public IRecipeTransferError.Type getType() {
         return IRecipeTransferError.Type.COSMETIC;
      }

      @Override
      public int getButtonHighlightColor() {
         return this.color;
      }

      @Override
      public void showError(GuiGraphics guiGraphics, int mouseX, int mouseY, IRecipeSlotsView slots, int recipeX, int recipeY) {
         PoseStack poseStack = guiGraphics.pose();
         poseStack.pushPose();
         poseStack.translate((float)recipeX, (float)recipeY, 0.0F);
         List<IRecipeSlotView> slotViews = slots.getSlotViews(RecipeIngredientRole.INPUT);

         for (int i = 0; i < slotViews.size(); i++) {
            IRecipeSlotView slotView = slotViews.get(i);
            boolean missing = this.indices.missingSlots().contains(i);
            boolean craftable = this.indices.craftableSlots().contains(i);
            if (missing || craftable) {
               slotView.drawHighlight(guiGraphics, missing ? 1727987712 : 1073742079);
            }
         }

         poseStack.popPose();
      }

      @Override
      public int getMissingCountHint() {
         return this.indices.missingSlots().size();
      }

      @Override
      public void getTooltip(ITooltipBuilder tooltip) {
         tooltip.addAll(TransferHelper.createCraftingTooltip(this.indices, this.craftMissing, true));
      }
   }
}
