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
      EmiPort.id("emi:tag"), EmiStack.of(Items.NAME_TAG), simplifiedRenderer(240, 208), EmiRecipeSorting.none()
   );
   public static EmiRecipeCategory INGREDIENT = new EmiRecipeCategory(EmiPort.id("emi:ingredient"), EmiStack.of(Items.COMPASS), simplifiedRenderer(240, 208));
   public static EmiRecipeCategory RESOLUTION = new EmiRecipeCategory(EmiPort.id("emi:resolution"), EmiStack.of(Items.COMPASS), simplifiedRenderer(240, 208));

   private VanillaPlugin() {
   }

   public static void init() {
   }

   private static EmiRenderable simplifiedRenderer(int u, int v) {
      return (raw, x, y, delta) -> {
         EmiDrawContext context = EmiDrawContext.wrap(raw);
         context.drawTexture(EmiRenderHelper.WIDGETS, x, y, u, v, 16, 16);
      };
   }

   static {
      VanillaEmiRecipeCategories.CRAFTING = new EmiRecipeCategory(
         EmiPort.id("minecraft:crafting"), EmiStack.of(Items.CRAFTING_TABLE), simplifiedRenderer(240, 240), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.SMELTING = new EmiRecipeCategory(
         EmiPort.id("minecraft:smelting"), EmiStack.of(Items.FURNACE), simplifiedRenderer(224, 240), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.BLASTING = new EmiRecipeCategory(
         EmiPort.id("minecraft:blasting"), EmiStack.of(Items.BLAST_FURNACE), simplifiedRenderer(208, 240), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.SMOKING = new EmiRecipeCategory(
         EmiPort.id("minecraft:smoking"), EmiStack.of(Items.SMOKER), simplifiedRenderer(192, 240), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.CAMPFIRE_COOKING = new EmiRecipeCategory(
         EmiPort.id("minecraft:campfire_cooking"), EmiStack.of(Items.CAMPFIRE), simplifiedRenderer(176, 240), EmiRecipeSorting.compareOutputThenInput()
      );
      VanillaEmiRecipeCategories.STONECUTTING = new EmiRecipeCategory(
         EmiPort.id("minecraft:stonecutting"), EmiStack.of(Items.STONECUTTER), simplifiedRenderer(160, 240), EmiRecipeSorting.compareInputThenOutput()
      );
      VanillaEmiRecipeCategories.SMITHING = new EmiRecipeCategory(
         EmiPort.id("minecraft:smithing"), EmiStack.of(Items.SMITHING_TABLE), simplifiedRenderer(240, 224), EmiRecipeSorting.compareInputThenOutput()
      );
      VanillaEmiRecipeCategories.ANVIL_REPAIRING = new EmiRecipeCategory(
         EmiPort.id("emi:anvil_repairing"), EmiStack.of(Items.ANVIL), simplifiedRenderer(240, 224), EmiRecipeSorting.none()
      );
      VanillaEmiRecipeCategories.GRINDING = new EmiRecipeCategory(
         EmiPort.id("emi:grinding"), EmiStack.of(Items.GRINDSTONE), simplifiedRenderer(192, 224), EmiRecipeSorting.none()
      );
      VanillaEmiRecipeCategories.BREWING = new EmiRecipeCategory(
         EmiPort.id("minecraft:brewing"), EmiStack.of(Items.BREWING_STAND), simplifiedRenderer(224, 224), EmiRecipeSorting.none()
      );
      VanillaEmiRecipeCategories.WORLD_INTERACTION = new EmiRecipeCategory(
         EmiPort.id("emi:world_interaction"), EmiStack.of(Items.GRASS_BLOCK), simplifiedRenderer(208, 224), EmiRecipeSorting.none()
      );
      EmiRenderable flame = (matrices, x, y, delta) -> EmiTexture.FULL_FLAME.render(matrices, x + 1, y + 1, delta);
      VanillaEmiRecipeCategories.FUEL = new EmiRecipeCategory(EmiPort.id("emi:fuel"), flame, flame, EmiRecipeSorting.compareInputThenOutput());
      VanillaEmiRecipeCategories.COMPOSTING = new EmiRecipeCategory(
         EmiPort.id("emi:composting"), EmiStack.of(Items.COMPOSTER), EmiStack.of(Items.COMPOSTER), EmiRecipeSorting.compareInputThenOutput()
      );
      VanillaEmiRecipeCategories.INFO = new EmiRecipeCategory(
         EmiPort.id("emi:info"), EmiStack.of(Items.WRITABLE_BOOK), simplifiedRenderer(208, 224), EmiRecipeSorting.none()
      );
   }
}
