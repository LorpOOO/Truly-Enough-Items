package mezz.jei.api.recipe.vanilla;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IVanillaRecipeFactory {
   IJeiAnvilRecipe createAnvilRecipe(ItemStack var1, List<ItemStack> var2, List<ItemStack> var3, @Nullable ResourceLocation var4);

   IJeiAnvilRecipe createAnvilRecipe(List<ItemStack> var1, List<ItemStack> var2, List<ItemStack> var3, ResourceLocation var4);

   IJeiGrindstoneRecipe createGrindstoneRecipe(List<ItemStack> var1, List<ItemStack> var2, List<ItemStack> var3, int var4, int var5, ResourceLocation var6);

   default RecipeHolder<SmeltingRecipe> createSmeltingRecipe(Ingredient input, ItemStack output, int cookingTime, float experience, ResourceLocation uid) {
      return this.createSmeltingRecipe(input, Ingredient.EMPTY, ItemStack.EMPTY, output, cookingTime, experience, uid);
   }

   RecipeHolder<SmeltingRecipe> createSmeltingRecipe(
      Ingredient var1, Ingredient var2, ItemStack var3, ItemStack var4, int var5, float var6, ResourceLocation var7
   );

   IJeiBrewingRecipe createBrewingRecipe(List<ItemStack> var1, ItemStack var2, ItemStack var3, ResourceLocation var4);

   IJeiBrewingRecipe createBrewingRecipe(List<ItemStack> var1, List<ItemStack> var2, ItemStack var3, ResourceLocation var4);

   IJeiShapedRecipeBuilder createShapedRecipeBuilder(CraftingBookCategory var1, List<ItemStack> var2);

   @Deprecated(
      since = "19.1.0"
   )
   IJeiAnvilRecipe createAnvilRecipe(ItemStack var1, List<ItemStack> var2, List<ItemStack> var3);

   @Deprecated(
      since = "19.1.0"
   )
   IJeiAnvilRecipe createAnvilRecipe(List<ItemStack> var1, List<ItemStack> var2, List<ItemStack> var3);

   @Deprecated(
      since = "19.1.0"
   )
   IJeiBrewingRecipe createBrewingRecipe(List<ItemStack> var1, ItemStack var2, ItemStack var3);

   @Deprecated(
      since = "19.1.0"
   )
   IJeiBrewingRecipe createBrewingRecipe(List<ItemStack> var1, List<ItemStack> var2, ItemStack var3);
}
