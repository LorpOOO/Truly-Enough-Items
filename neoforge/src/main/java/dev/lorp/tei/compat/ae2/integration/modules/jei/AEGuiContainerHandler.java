package dev.lorp.tei.compat.ae2.integration.modules.jei;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.StackWithBounds;
import appeng.client.gui.implementations.InscriberScreen;
import dev.lorp.tei.compat.ae2.integration.modules.jei.categories.InscriberRecipeCategory;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.client.renderer.Rect2i;

class AEGuiContainerHandler implements IGuiContainerHandler<AEBaseScreen<?>> {
   private final IIngredientManager ingredientManager;

   public AEGuiContainerHandler(IIngredientManager ingredientManager) {
      this.ingredientManager = ingredientManager;
   }

   public List<Rect2i> getGuiExtraAreas(AEBaseScreen<?> screen) {
      return screen.getExclusionZones();
   }

   public Optional<IClickableIngredient<?>> getClickableIngredientUnderMouse(AEBaseScreen<?> screen, double mouseX, double mouseY) {
      StackWithBounds stackWithBounds = screen.getStackUnderMouse(mouseX, mouseY);
      return stackWithBounds != null ? this.makeClickableIngredient(stackWithBounds) : Optional.empty();
   }

   public Collection<IGuiClickableArea> getGuiClickableAreas(AEBaseScreen<?> screen, double mouseX, double mouseY) {
      return screen instanceof InscriberScreen ? List.of(IGuiClickableArea.createBasic(82, 39, 26, 16, InscriberRecipeCategory.RECIPE_TYPE)) : List.of();
   }

   private Optional<IClickableIngredient<?>> makeClickableIngredient(StackWithBounds stackWithBounds) {
      IClickableIngredient<?> ingredient = GenericEntryStackHelper.stackToClickableIngredient(this.ingredientManager, stackWithBounds);
      return Optional.ofNullable(ingredient);
   }
}
