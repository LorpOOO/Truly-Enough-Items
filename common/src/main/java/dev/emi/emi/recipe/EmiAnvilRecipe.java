package dev.emi.emi.recipe;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * EMI's anvil repair recipe (an internal EMI class, not API). Some mods' EMI plugins construct it directly, e.g. Shield API
 * and Ranged Weapon API. A worn tool plus the repair material gives the tool with a quarter of its durability restored.
 */
public class EmiAnvilRecipe implements EmiRecipe {
   private final EmiStack tool;
   private final EmiIngredient resource;
   private final ResourceLocation id;

   public EmiAnvilRecipe(EmiStack tool, EmiIngredient resource, ResourceLocation id) {
      this.tool = tool;
      this.resource = resource;
      this.id = id;
   }

   @Override
   public EmiRecipeCategory getCategory() {
      return VanillaEmiRecipeCategories.ANVIL_REPAIRING;
   }

   @Nullable
   @Override
   public ResourceLocation getId() {
      return this.id;
   }

   @Override
   public List<EmiIngredient> getInputs() {
      return List.of(this.tool, this.resource);
   }

   @Override
   public List<EmiStack> getOutputs() {
      return List.of(this.tool);
   }

   @Override
   public boolean supportsRecipeTree() {
      return false;
   }

   @Override
   public int getDisplayWidth() {
      return 125;
   }

   @Override
   public int getDisplayHeight() {
      return 18;
   }

   @Override
   public void addWidgets(WidgetHolder widgets) {
      widgets.addTexture(EmiTexture.PLUS, 27, 3);
      widgets.addTexture(EmiTexture.EMPTY_ARROW, 75, 1);
      widgets.addSlot(this.damaged(3, 4), 0, 0);
      widgets.addSlot(this.resource, 49, 0);
      widgets.addSlot(this.damaged(1, 2), 107, 0).recipeContext(this);
   }

   private EmiStack damaged(int num, int den) {
      try {
         ItemStack s = this.tool.getItemStack().copy();
         int max = s.getMaxDamage();
         if (max > 0) {
            s.set(DataComponents.DAMAGE, max * num / den);
            return EmiStack.of(s);
         }
      } catch (Throwable ignored) {
      }

      return this.tool;
   }
}
