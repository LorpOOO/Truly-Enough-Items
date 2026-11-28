package dev.lorp.tei.compat.ae2.integration.modules.jei.categories;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.network.chat.Component;

public abstract class ViewBasedCategory<T> extends AbstractRecipeCategory<T> {
   protected ViewBasedCategory(RecipeType<T> recipeType, Component title, IDrawable icon, int width, int height) {
      super(recipeType, title, icon, width, height);
   }

   protected abstract ViewBasedCategory.View getView(T var1);

   @Override
   public void setRecipe(IRecipeLayoutBuilder builder, T recipe, IFocusGroup focuses) {
      ViewBasedCategory.View view = this.getView(recipe);
      view.buildSlots(builder);
   }

   @Override
   public void createRecipeExtras(IRecipeExtrasBuilder builder, T recipe, IFocusGroup focuses) {
      ViewBasedCategory.View view = this.getView(recipe);
      view.createRecipeExtras(builder, focuses);
   }

   public interface View {
      default void createRecipeExtras(IRecipeExtrasBuilder builder, IFocusGroup focuses) {
      }

      default void buildSlots(IRecipeLayoutBuilder builder) {
      }
   }
}
