package dev.lorp.tei.compat.ae2.integration.modules.jei.transfer;

import net.minecraft.world.item.crafting.Recipe;

public abstract class AbstractTransferHandler {
   protected static final int CRAFTING_GRID_WIDTH = 3;
   protected static final int CRAFTING_GRID_HEIGHT = 3;

   protected final boolean fitsIn3x3Grid(Recipe<?> recipe) {
      return recipe.canCraftInDimensions(3, 3);
   }
}
