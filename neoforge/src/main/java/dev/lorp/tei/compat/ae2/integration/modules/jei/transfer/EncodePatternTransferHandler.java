package dev.lorp.tei.compat.ae2.integration.modules.jei.transfer;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.core.localization.ItemModText;
import appeng.integration.modules.itemlists.EncodingHelper;
import appeng.integration.modules.itemlists.TransferHelper;
import appeng.menu.me.common.GridInventoryEntry;
import appeng.menu.me.common.IClientRepo;
import appeng.menu.me.items.PatternEncodingTermMenu;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.lorp.tei.compat.ae2.integration.modules.jei.GenericEntryStackHelper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import mezz.jei.api.runtime.IIngredientVisibility;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

public class EncodePatternTransferHandler<T extends PatternEncodingTermMenu> extends AbstractTransferHandler implements IUniversalRecipeTransferHandler<T> {
   private static final int CRAFTING_GRID_WIDTH = 3;
   private static final int CRAFTING_GRID_HEIGHT = 3;
   private final MenuType<T> menuType;
   private final Class<T> menuClass;
   private final IRecipeTransferHandlerHelper helper;
   private final IIngredientVisibility ingredientVisibility;

   public EncodePatternTransferHandler(
      MenuType<T> menuType, Class<T> menuClass, IRecipeTransferHandlerHelper helper, IIngredientVisibility ingredientVisibility
   ) {
      this.menuType = menuType;
      this.menuClass = menuClass;
      this.helper = helper;
      this.ingredientVisibility = ingredientVisibility;
   }

   @Nullable
   public IRecipeTransferError transferRecipe(T menu, Object recipeBase, IRecipeSlotsView slotsView, Player player, boolean maxTransfer, boolean doTransfer) {
      Recipe<?> recipe = null;
      RecipeHolder<?> recipeHolder = null;
      if (recipeBase instanceof RecipeHolder) {
         recipeHolder = (RecipeHolder<?>)recipeBase;
         recipe = recipeHolder.value();
      }

      boolean craftingRecipe = EncodingHelper.isSupportedCraftingRecipe(recipe);
      if (craftingRecipe && !this.fitsIn3x3Grid(recipe)) {
         return this.helper.createUserErrorWithTooltip(ItemModText.RECIPE_TOO_LARGE.text());
      } else if (doTransfer) {
         if (craftingRecipe) {
            EncodingHelper.encodeCraftingRecipe(menu, recipeHolder, this.getGuiIngredientsForCrafting(slotsView), this::isIngredientVisible);
         } else {
            EncodingHelper.encodeProcessingRecipe(menu, GenericEntryStackHelper.ofInputs(slotsView), GenericEntryStackHelper.ofOutputs(slotsView));
         }

         return null;
      } else {
         List<IRecipeSlotView> craftableSlots = this.findCraftableSlots(menu, slotsView);
         return new EncodePatternTransferHandler.ErrorRenderer(craftableSlots);
      }
   }

   private boolean isIngredientVisible(ItemStack itemStack) {
      return this.ingredientVisibility.isIngredientVisible(VanillaTypes.ITEM_STACK, itemStack);
   }

   private List<List<GenericStack>> getGuiIngredientsForCrafting(IRecipeSlotsView recipeLayout) {
      List<IRecipeSlotView> recipeSlots = recipeLayout.getSlotViews();
      ArrayList<List<GenericStack>> result = new ArrayList<>(9);

      for (int i = 0; i < 9; i++) {
         if (i < recipeSlots.size()) {
            IRecipeSlotView slot = recipeSlots.get(i);
            result.add(slot.getIngredients(VanillaTypes.ITEM_STACK).<GenericStack>map(GenericStack::fromItemStack).filter(Objects::nonNull).toList());
         } else {
            result.add(Collections.emptyList());
         }
      }

      return result;
   }

   private List<IRecipeSlotView> findCraftableSlots(T menu, IRecipeSlotsView slotsView) {
      IClientRepo repo = menu.getClientRepo();
      if (repo == null) {
         return List.of();
      } else {
         Set<AEKey> craftableKeys = repo.getAllEntries()
            .stream()
            .filter(GridInventoryEntry::isCraftable)
            .<AEKey>map(GridInventoryEntry::getWhat)
            .collect(Collectors.toSet());
         return slotsView.getSlotViews(RecipeIngredientRole.INPUT).stream().filter(slotView -> slotView.getAllIngredients().anyMatch(ingredient -> {
               GenericStack stack = GenericEntryStackHelper.ingredientToStack((ITypedIngredient<?>)ingredient);
               return stack != null && craftableKeys.contains(stack.what());
            })).toList();
      }
   }

   @Override
   public Optional<MenuType<T>> getMenuType() {
      return Optional.of(this.menuType);
   }

   @Override
   public Class<? extends T> getContainerClass() {
      return this.menuClass;
   }

   private static record ErrorRenderer(List<IRecipeSlotView> craftableSlots) implements IRecipeTransferError {
      @Override
      public IRecipeTransferError.Type getType() {
         return IRecipeTransferError.Type.COSMETIC;
      }

      @Override
      public int getButtonHighlightColor() {
         return 0;
      }

      @Override
      public void showError(GuiGraphics guiGraphics, int mouseX, int mouseY, IRecipeSlotsView recipeSlotsView, int recipeX, int recipeY) {
         PoseStack poseStack = guiGraphics.pose();
         poseStack.pushPose();
         poseStack.translate((float)recipeX, (float)recipeY, 0.0F);

         for (IRecipeSlotView slotView : this.craftableSlots) {
            slotView.drawHighlight(guiGraphics, 1073742079);
         }

         poseStack.popPose();
      }

      @Override
      public void getTooltip(ITooltipBuilder tooltip) {
         tooltip.addAll(TransferHelper.createEncodingTooltip(!this.craftableSlots.isEmpty(), true));
      }
   }
}
