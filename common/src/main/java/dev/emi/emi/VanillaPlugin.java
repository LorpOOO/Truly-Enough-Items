package dev.emi.emi;

import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.EmiRecipeSorting;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.render.EmiRenderable;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.runtime.EmiDrawContext;
import net.minecraft.world.item.Items;

public final class VanillaPlugin {
   public static EmiRecipeCategory TAG = new EmiRecipeCategory(
      EmiPort.id("emi:tag"), EmiStack.of(Items.NAME_TAG), EmiStack.of(Items.NAME_TAG), EmiRecipeSorting.none()
   );
   public static EmiRecipeCategory INGREDIENT = new EmiRecipeCategory(EmiPort.id("emi:ingredient"), EmiStack.of(Items.COMPASS), EmiStack.of(Items.COMPASS));
   public static EmiRecipeCategory RESOLUTION = new EmiRecipeCategory(EmiPort.id("emi:resolution"), EmiStack.of(Items.COMPASS), EmiStack.of(Items.COMPASS));

   private VanillaPlugin() {
   }

   public static void init() {
   }

   static {
      VanillaEmiRecipeCategories.CRAFTING = new EmiRecipeCategory(
         EmiPort.id("minecraft:crafting"), EmiStack.of(Items.CRAFTING_TABLE), EmiStack.of(Items.CRAFTING_TABLE), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.SMELTING = new EmiRecipeCategory(
         EmiPort.id("minecraft:smelting"), EmiStack.of(Items.FURNACE), EmiStack.of(Items.FURNACE), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.BLASTING = new EmiRecipeCategory(
         EmiPort.id("minecraft:blasting"), EmiStack.of(Items.BLAST_FURNACE), EmiStack.of(Items.BLAST_FURNACE), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.SMOKING = new EmiRecipeCategory(
         EmiPort.id("minecraft:smoking"), EmiStack.of(Items.SMOKER), EmiStack.of(Items.SMOKER), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.CAMPFIRE_COOKING = new EmiRecipeCategory(
         EmiPort.id("minecraft:campfire_cooking"), EmiStack.of(Items.CAMPFIRE), EmiStack.of(Items.CAMPFIRE), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.STONECUTTING = new EmiRecipeCategory(
         EmiPort.id("minecraft:stonecutting"), EmiStack.of(Items.STONECUTTER), EmiStack.of(Items.STONECUTTER), EmiRecipeSorting.compareInputThenOutput()
      );
      VanillaEmiRecipeCategories.SMITHING = new EmiRecipeCategory(
         EmiPort.id("minecraft:smithing"), EmiStack.of(Items.SMITHING_TABLE), EmiStack.of(Items.SMITHING_TABLE), EmiRecipeSorting.compareInputThenOutput()
      );
      VanillaEmiRecipeCategories.ANVIL_REPAIRING = new EmiRecipeCategory(
         EmiPort.id("emi:anvil_repairing"), EmiStack.of(Items.ANVIL), EmiStack.of(Items.ANVIL), EmiRecipeSorting.none()
      );
      VanillaEmiRecipeCategories.GRINDING = new EmiRecipeCategory(
         EmiPort.id("emi:grinding"), EmiStack.of(Items.GRINDSTONE), EmiStack.of(Items.GRINDSTONE), EmiRecipeSorting.none()
      );
      VanillaEmiRecipeCategories.BREWING = new EmiRecipeCategory(
         EmiPort.id("minecraft:brewing"), EmiStack.of(Items.BREWING_STAND), EmiStack.of(Items.BREWING_STAND), EmiRecipeSorting.none()
      );
      VanillaEmiRecipeCategories.WORLD_INTERACTION = new EmiRecipeCategory(
         EmiPort.id("emi:world_interaction"), EmiStack.of(Items.GRASS_BLOCK), EmiStack.of(Items.GRASS_BLOCK), EmiRecipeSorting.none()
      );
      EmiRenderable flame = (matrices, x, y, delta) -> EmiTexture.FULL_FLAME.render(matrices, x + 1, y + 1, delta);
      VanillaEmiRecipeCategories.FUEL = new EmiRecipeCategory(EmiPort.id("emi:fuel"), flame, flame, EmiRecipeSorting.compareInputThenOutput());
      VanillaEmiRecipeCategories.COMPOSTING = new EmiRecipeCategory(
         EmiPort.id("emi:composting"), EmiStack.of(Items.COMPOSTER), EmiStack.of(Items.COMPOSTER), EmiRecipeSorting.compareInputThenOutput()
      );
      VanillaEmiRecipeCategories.INFO = new EmiRecipeCategory(
         EmiPort.id("emi:info"), EmiStack.of(Items.WRITABLE_BOOK), EmiStack.of(Items.WRITABLE_BOOK), EmiRecipeSorting.none()
      );
   }
}
