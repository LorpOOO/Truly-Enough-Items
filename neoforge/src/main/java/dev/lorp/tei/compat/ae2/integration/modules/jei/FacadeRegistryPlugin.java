package dev.lorp.tei.compat.ae2.integration.modules.jei;

import appeng.items.parts.FacadeItem;
import java.util.List;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

class FacadeRegistryPlugin implements ISimpleRecipeManagerPlugin<RecipeHolder<CraftingRecipe>> {
   private final IVanillaRecipeFactory vanillaRecipeFactory;
   private final FacadeItem itemFacade;
   private final ItemStack cableAnchor;

   FacadeRegistryPlugin(IVanillaRecipeFactory vanillaRecipeFactory, FacadeItem itemFacade, ItemStack cableAnchor) {
      this.vanillaRecipeFactory = vanillaRecipeFactory;
      this.itemFacade = itemFacade;
      this.cableAnchor = cableAnchor;
   }

   @Override
   public boolean isHandledInput(ITypedIngredient<?> input) {
      ItemStack stackFocus = input.getItemStack().orElse(ItemStack.EMPTY);
      return !this.itemFacade.createFacadeForItem(stackFocus, true).isEmpty();
   }

   @Override
   public boolean isHandledOutput(ITypedIngredient<?> output) {
      ItemStack stackFocus = output.getItemStack().orElse(ItemStack.EMPTY);
      return stackFocus.getItem() instanceof FacadeItem;
   }

   @Override
   public List<RecipeHolder<CraftingRecipe>> getRecipesForInput(ITypedIngredient<?> input) {
      ItemStack focusStack = input.getItemStack().orElse(ItemStack.EMPTY);
      ItemStack facade = this.itemFacade.createFacadeForItem(focusStack, false);
      return !facade.isEmpty() ? List.of(this.make(focusStack, this.cableAnchor, facade)) : List.of();
   }

   @Override
   public List<RecipeHolder<CraftingRecipe>> getRecipesForOutput(ITypedIngredient<?> output) {
      ItemStack focusStack = output.getItemStack().orElse(ItemStack.EMPTY);
      if (focusStack.getItem() instanceof FacadeItem facadeItem) {
         ItemStack textureItem = facadeItem.getTextureItem(focusStack);
         return List.of(this.make(textureItem, this.cableAnchor, focusStack));
      } else {
         return List.of();
      }
   }

   @Override
   public List<RecipeHolder<CraftingRecipe>> getAllRecipes() {
      return List.of();
   }

   private RecipeHolder<CraftingRecipe> make(ItemStack textureItem, ItemStack cableAnchor, ItemStack result) {
      ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(textureItem.getItem());
      ResourceLocation id = ResourceLocation.fromNamespaceAndPath("ae2", "facade/" + itemId.getNamespace() + "/" + itemId.getPath());
      ItemStack output = result.copyWithCount(4);
      CraftingRecipe recipe = this.vanillaRecipeFactory
         .createShapedRecipeBuilder(CraftingBookCategory.MISC, List.of(output))
         .define('a', Ingredient.of(new ItemStack[]{cableAnchor}))
         .define('i', Ingredient.of(new ItemStack[]{textureItem}))
         .pattern(" a ")
         .pattern("aia")
         .pattern(" a ")
         .build();
      return new RecipeHolder(id, recipe);
   }
}
