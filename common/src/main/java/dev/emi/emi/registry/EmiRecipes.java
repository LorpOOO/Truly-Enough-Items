package dev.emi.emi.registry;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.EmiRecipeManager;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public class EmiRecipes {
   public static volatile EmiRecipeManager manager = new EmiRecipes.Manager(List.of(), Map.of(), List.of());
   public static volatile Map<ResourceLocation, ResourceLocation> categoryIds = Map.of();
   public static volatile Map<EmiRecipe, ResourceLocation> recipeIds = new IdentityHashMap<>();

   public static ResourceLocation teiCategoryId(EmiRecipeCategory category) {
      ResourceLocation id = category.getId();
      return categoryIds.getOrDefault(id, id);
   }

   @Nullable
   public static ResourceLocation teiRecipeId(EmiRecipe recipe) {
      ResourceLocation id = recipeIds.get(recipe);
      return id != null ? id : recipe.getId();
   }

   public static class Manager implements EmiRecipeManager {
      private final List<EmiRecipeCategory> categories;
      private final Map<EmiRecipeCategory, List<EmiIngredient>> workstations;
      private final List<EmiRecipe> recipes;
      private final Map<EmiRecipeCategory, List<EmiRecipe>> byCategory = new LinkedHashMap<>();
      private final Map<ResourceLocation, EmiRecipe> byId = new LinkedHashMap<>();

      public Manager(List<EmiRecipeCategory> categories, Map<EmiRecipeCategory, List<EmiIngredient>> workstations, List<EmiRecipe> recipes) {
         this.categories = List.copyOf(categories);
         this.workstations = workstations;
         this.recipes = List.copyOf(recipes);

         for (EmiRecipe r : recipes) {
            try {
               this.byCategory.computeIfAbsent(r.getCategory(), k -> new ArrayList<>()).add(r);
               if (r.getId() != null) {
                  this.byId.putIfAbsent(r.getId(), r);
               }
            } catch (Throwable var7) {
            }
         }
      }

      @Override
      public List<EmiRecipeCategory> getCategories() {
         return this.categories;
      }

      @Override
      public List<EmiIngredient> getWorkstations(EmiRecipeCategory category) {
         return this.workstations.getOrDefault(category, List.of());
      }

      @Override
      public List<EmiRecipe> getRecipes() {
         return this.recipes;
      }

      @Override
      public List<EmiRecipe> getRecipes(EmiRecipeCategory category) {
         return this.byCategory.getOrDefault(category, List.of());
      }

      @Nullable
      @Override
      public EmiRecipe getRecipe(ResourceLocation id) {
         return this.byId.get(id);
      }

      @Override
      public List<EmiRecipe> getRecipesByInput(EmiStack stack) {
         List<EmiRecipe> out = new ArrayList<>();

         for (EmiRecipe r : this.recipes) {
            try {
               if (contains(r.getInputs(), stack) || contains(r.getCatalysts(), stack)) {
                  out.add(r);
               }
            } catch (Throwable var6) {
            }
         }

         return out;
      }

      @Override
      public List<EmiRecipe> getRecipesByOutput(EmiStack stack) {
         List<EmiRecipe> out = new ArrayList<>();

         for (EmiRecipe r : this.recipes) {
            try {
               for (EmiStack o : r.getOutputs()) {
                  if (o.isEqual(stack)) {
                     out.add(r);
                     break;
                  }
               }
            } catch (Throwable var7) {
            }
         }

         return out;
      }

      private static boolean contains(List<EmiIngredient> list, EmiStack stack) {
         for (EmiIngredient i : list) {
            for (EmiStack s : i.getEmiStacks()) {
               if (s.isEqual(stack)) {
                  return true;
               }
            }
         }

         return false;
      }
   }
}
