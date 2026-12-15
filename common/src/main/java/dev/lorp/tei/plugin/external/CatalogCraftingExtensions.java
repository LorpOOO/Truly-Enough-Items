package dev.lorp.tei.plugin.external;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.IExtendableCraftingRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

final class CatalogCraftingExtensions implements IRecipeCategory<RecipeHolder<CraftingRecipe>> {
   private final List<CatalogCraftingExtensions.Entry> entries = new ArrayList<>();
   private final IDrawable icon = new CatalogDrawables.Item(new ItemStack(Items.CRAFTING_TABLE));

   IExtendableCraftingRecipeCategory registration() {
      return CatalogProxy.of(IExtendableCraftingRecipeCategory.class, Map.of("addExtension", (p, a) -> {
         if (a.length >= 2 && a[0] instanceof Class<?> cls && a[1] instanceof ICraftingCategoryExtension<?> ext) {
            this.entries.add(new CatalogCraftingExtensions.Entry(cls, ext));
         }

         return null;
      }));
   }

   boolean isEmpty() {
      return this.entries.isEmpty();
   }

   void clear() {
      this.entries.clear();
   }

   @Nullable
   ICraftingCategoryExtension<CraftingRecipe> extensionFor(RecipeHolder<CraftingRecipe> holder) {
      CatalogCraftingExtensions.Entry best = null;
      Class<?> cls = ((CraftingRecipe)holder.value()).getClass();

      for (CatalogCraftingExtensions.Entry e : this.entries) {
         if (e.recipeClass().isAssignableFrom(cls) && (best == null || best.recipeClass().isAssignableFrom(e.recipeClass()))) {
            best = e;
         }
      }

      if (best == null) {
         return null;
      } else {
         ICraftingCategoryExtension ext = best.extension();

         try {
            return !ext.isHandled(holder) ? null : ext;
         } catch (Throwable var6) {
            return null;
         }
      }
   }

   List<RecipeHolder<CraftingRecipe>> recipes(@Nullable RecipeManager manager) {
      List<RecipeHolder<CraftingRecipe>> out = new ArrayList<>();
      if (manager != null && !this.entries.isEmpty()) {
         for (RecipeHolder<?> h : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (this.extensionFor((RecipeHolder<CraftingRecipe>)h) != null) {
               out.add((RecipeHolder<CraftingRecipe>)h);
            }
         }

         return out;
      } else {
         return out;
      }
   }

   @Override
   public mezz.jei.api.recipe.RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
      return RecipeTypes.CRAFTING;
   }

   @Override
   public Component getTitle() {
      return Component.translatable("tei.category.minecraft.crafting");
   }

   @Override
   public int getWidth() {
      return 116;
   }

   @Override
   public int getHeight() {
      return 54;
   }

   @Override
   public IDrawable getIcon() {
      return this.icon;
   }

   public boolean isHandled(RecipeHolder<CraftingRecipe> recipe) {
      return this.extensionFor(recipe) != null;
   }

   public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<CraftingRecipe> recipe, IFocusGroup focuses) {
      ICraftingCategoryExtension<CraftingRecipe> ext = this.extensionFor(recipe);
      if (ext != null) {
         int w = ext.getWidth(recipe);
         int h = ext.getHeight(recipe);
         if (w <= 0 || h <= 0) {
            builder.setShapeless();
         }

         ext.setRecipe(recipe, builder, CatalogCraftingGrid.INSTANCE, focuses);
      }
   }

   public void draw(RecipeHolder<CraftingRecipe> recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics, double mouseX, double mouseY) {
      CatalogDrawables.widget(44, 0, 24, 17).draw(guiGraphics, 61, 19);
      ICraftingCategoryExtension<CraftingRecipe> ext = this.extensionFor(recipe);
      if (ext != null) {
         ext.drawInfo(recipe, this.getWidth(), this.getHeight(), guiGraphics, mouseX, mouseY);
      }
   }

   public void getTooltip(ITooltipBuilder tooltip, RecipeHolder<CraftingRecipe> recipe, IRecipeSlotsView recipeSlotsView, double mouseX, double mouseY) {
      ICraftingCategoryExtension<CraftingRecipe> ext = this.extensionFor(recipe);
      if (ext != null) {
         ext.getTooltip(tooltip, recipe, mouseX, mouseY);
      }
   }

   @Nullable
   public ResourceLocation getRegistryName(RecipeHolder<CraftingRecipe> recipe) {
      return recipe.id();
   }

   private static record Entry(Class<?> recipeClass, ICraftingCategoryExtension<?> extension) {
   }
}
