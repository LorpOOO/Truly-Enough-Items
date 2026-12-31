package mezz.jei.library.plugins.vanilla.crafting;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

public class JeiShapedRecipe implements CraftingRecipe {
   private final String group;
   private final CraftingBookCategory category;
   private final ShapedRecipePattern pattern;
   private final List<ItemStack> results;

   public JeiShapedRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, List<ItemStack> results) {
      this.group = group;
      this.category = category;
      this.pattern = pattern;
      this.results = results;
   }

   public int getWidth() {
      return this.pattern.width();
   }

   public int getHeight() {
      return this.pattern.height();
   }

   @Override
   public String getGroup() {
      return this.group;
   }

   @Override
   public CraftingBookCategory category() {
      return this.category;
   }

   @Override
   public NonNullList<Ingredient> getIngredients() {
      return this.pattern.ingredients();
   }

   @Override
   public boolean matches(CraftingInput input, Level level) {
      return this.pattern.matches(input);
   }

   @Override
   public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
      return this.getResultItem(registries).copy();
   }

   @Override
   public boolean canCraftInDimensions(int width, int height) {
      return width >= this.getWidth() && height >= this.getHeight();
   }

   @Override
   public ItemStack getResultItem(HolderLookup.Provider registries) {
      return this.results.getFirst();
   }

   @Override
   public RecipeSerializer<?> getSerializer() {
      return RecipeSerializer.SHAPED_RECIPE;
   }
}
