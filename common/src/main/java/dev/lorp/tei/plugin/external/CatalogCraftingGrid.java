package dev.lorp.tei.plugin.external;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

final class CatalogCraftingGrid implements ICraftingGridHelper {
   static final CatalogCraftingGrid INSTANCE = new CatalogCraftingGrid();
   static final int OUTPUT_X = 95;
   static final int OUTPUT_Y = 19;

   private CatalogCraftingGrid() {
   }

   private static List<IRecipeSlotBuilder> grid(IRecipeLayoutBuilder builder) {
      List<IRecipeSlotBuilder> slots = new ArrayList<>(9);

      for (int row = 0; row < 3; row++) {
         for (int col = 0; col < 3; col++) {
            slots.add(builder.addSlot(RecipeIngredientRole.INPUT, 1 + col * 18, 1 + row * 18).setStandardSlotBackground());
         }
      }

      return slots;
   }

   private static void markShapeless(IRecipeLayoutBuilder builder, int width, int height) {
      if (width <= 0 || height <= 0) {
         builder.setShapeless();
      }
   }

   @Override
   public int getCraftingIndex(int inputIndex, int width, int height) {
      if (width > 0 && height > 0) {
         int col = inputIndex % width;
         int row = inputIndex / width;
         return col <= 2 && row <= 2 ? row * 3 + col : -1;
      } else {
         return inputIndex;
      }
   }

   @Override
   public <T> void setInputs(List<IRecipeSlotBuilder> slotBuilders, IIngredientType<T> ingredientType, List<List<T>> inputs, int width, int height) {
      for (int i = 0; i < inputs.size(); i++) {
         int index = this.getCraftingIndex(i, width, height);
         if (index >= 0 && index < slotBuilders.size()) {
            List<T> list = inputs.get(i);
            if (list != null) {
               List<T> clean = new ArrayList<>();

               for (T t : list) {
                  if (t != null) {
                     clean.add(t);
                  }
               }

               if (!clean.isEmpty()) {
                  slotBuilders.get(index).addIngredients(ingredientType, clean);
               }
            }
         }
      }
   }

   @Override
   public <T> List<IRecipeSlotBuilder> createAndSetInputs(
      IRecipeLayoutBuilder builder, IIngredientType<T> ingredientType, List<List<T>> inputs, int width, int height
   ) {
      List<IRecipeSlotBuilder> slots = grid(builder);
      markShapeless(builder, width, height);
      this.setInputs(slots, ingredientType, inputs, width, height);
      return slots;
   }

   @Override
   public <T> List<IRecipeSlotBuilder> createAndSetNamedInputs(
      IRecipeLayoutBuilder builder, IIngredientType<T> ingredientType, List<Pair<String, List<T>>> namedInputs, int width, int height
   ) {
      List<IRecipeSlotBuilder> slots = grid(builder);
      markShapeless(builder, width, height);
      List<List<T>> inputs = new ArrayList<>();

      for (int i = 0; i < namedInputs.size(); i++) {
         Pair<String, List<T>> p = namedInputs.get(i);
         inputs.add(p == null ? null : (List)p.getSecond());
         int index = this.getCraftingIndex(i, width, height);
         if (p != null && p.getFirst() != null && index >= 0 && index < slots.size()) {
            slots.get(index).setSlotName((String)p.getFirst());
         }
      }

      this.setInputs(slots, ingredientType, inputs, width, height);
      return slots;
   }

   @Override
   public List<IRecipeSlotBuilder> createAndSetNamedIngredients(
      IRecipeLayoutBuilder builder, List<Pair<String, Ingredient>> namedIngredients, int width, int height
   ) {
      List<IRecipeSlotBuilder> slots = grid(builder);
      markShapeless(builder, width, height);

      for (int i = 0; i < namedIngredients.size(); i++) {
         int index = this.getCraftingIndex(i, width, height);
         Pair<String, Ingredient> p = namedIngredients.get(i);
         if (p != null && index >= 0 && index < slots.size()) {
            if (p.getFirst() != null) {
               slots.get(index).setSlotName((String)p.getFirst());
            }

            if (p.getSecond() != null && !((Ingredient)p.getSecond()).isEmpty()) {
               slots.get(index).addIngredients((Ingredient)p.getSecond());
            }
         }
      }

      return slots;
   }

   @Override
   public void createAndSetIngredients(IRecipeLayoutBuilder builder, List<Ingredient> ingredients, int width, int height) {
      List<IRecipeSlotBuilder> slots = grid(builder);
      markShapeless(builder, width, height);

      for (int i = 0; i < ingredients.size(); i++) {
         int index = this.getCraftingIndex(i, width, height);
         Ingredient ing = ingredients.get(i);
         if (ing != null && !ing.isEmpty() && index >= 0 && index < slots.size()) {
            slots.get(index).addIngredients(ing);
         }
      }
   }

   @Override
   public <T> IRecipeSlotBuilder createAndSetOutputs(IRecipeLayoutBuilder builder, IIngredientType<T> ingredientType, @Nullable List<T> outputs) {
      IRecipeSlotBuilder out = builder.addSlot(RecipeIngredientRole.OUTPUT, 95, 19).setOutputSlotBackground();
      if (outputs != null) {
         List<T> clean = new ArrayList<>();

         for (T t : outputs) {
            if (t != null) {
               clean.add(t);
            }
         }

         if (!clean.isEmpty()) {
            out.addIngredients(ingredientType, clean);
         }
      }

      return out;
   }
}
