package dev.lorp.tei.plugin.external;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin;
import dev.lorp.tei.plugin.vanilla.VanillaPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.extensions.vanilla.smithing.IExtendableSmithingRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.smithing.ISmithingCategoryExtension;
import mezz.jei.api.recipe.vanilla.IJeiGrindstoneRecipe;
import mezz.jei.library.util.RecipeUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({"rawtypes", "unchecked"})
final class CatalogVanillaRecipes {
   private final List<Map.Entry<Class<?>, ISmithingCategoryExtension<?>>> smithing = new ArrayList<>();

   IExtendableSmithingRecipeCategory smithingRegistration() {
      return CatalogProxy.of(IExtendableSmithingRecipeCategory.class, Map.of("addExtension", (p, a) -> {
         if (a[0] instanceof Class<?> cls && a[1] instanceof ISmithingCategoryExtension<?> ext) {
            this.smithing.add(Map.entry(cls, ext));
         }

         return null;
      }));
   }

   void clear() {
      this.smithing.clear();
   }

   List<TeiDisplay> displays(@Nullable RecipeManager manager, List<Object> grindstone) {
      List<TeiDisplay> out = new ArrayList<>();
      if (manager != null && !this.smithing.isEmpty()) {
         for (RecipeHolder<SmithingRecipe> h : manager.getAllRecipesFor(RecipeType.SMITHING)) {
            ISmithingCategoryExtension ext = this.extensionFor(h.value());
            if (ext != null) {
               try {
                  TeiDisplay d = smithing(h, ext);
                  if (d != null) {
                     out.add(d);
                  }
               } catch (Throwable t) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] JEI smithing extension failed on {}: {}", h.id(), t.toString());
               }
            }
         }
      }

      int index = 0;
      for (Object o : grindstone) {
         if (o instanceof IJeiGrindstoneRecipe r) {
            ResourceLocation id = r.getUid() != null ? r.getUid() : TrulyEnoughItems.id("jei/minecraft/grindstone/" + index);
            index++;
            List<ItemStack> outputs = filled(r.getOutputs());
            if (!outputs.isEmpty()) {
               out.add(ExtraVanillaPlugin.grind(id, filled(r.getTopInputs()), filled(r.getBottomInputs()), outputs));
            }
         }
      }

      return out;
   }

   @Nullable
   private ISmithingCategoryExtension<?> extensionFor(SmithingRecipe recipe) {
      if (recipe instanceof SmithingTransformRecipe || recipe instanceof SmithingTrimRecipe) {
         return null;
      }

      Map.Entry<Class<?>, ISmithingCategoryExtension<?>> best = null;
      for (Map.Entry<Class<?>, ISmithingCategoryExtension<?>> e : this.smithing) {
         if (e.getKey().isInstance(recipe) && (best == null || best.getKey().isAssignableFrom(e.getKey()))) {
            best = e;
         }
      }

      return best == null ? null : best.getValue();
   }

   @Nullable
   private static TeiDisplay smithing(RecipeHolder<SmithingRecipe> h, ISmithingCategoryExtension ext) {
      CatalogLayout layout = new CatalogLayout();
      IRecipeLayoutBuilder b = layout.builder();
      ext.setTemplate(h.value(), b.addSlot(RecipeIngredientRole.INPUT, 0, 0));
      ext.setBase(h.value(), b.addSlot(RecipeIngredientRole.INPUT, 18, 0));
      ext.setAddition(h.value(), b.addSlot(RecipeIngredientRole.INPUT, 36, 0));
      ext.setOutput(h.value(), b.addSlot(RecipeIngredientRole.OUTPUT, 94, 0));
      List<ItemStack> template = filled(layout.slots.get(0).stacks);
      List<ItemStack> base = filled(layout.slots.get(1).stacks);
      List<ItemStack> addition = filled(layout.slots.get(2).stacks);
      List<ItemStack> outputs = new ArrayList<>(filled(layout.slots.get(3).stacks));
      if (outputs.isEmpty()) {
         for (ItemStack each : base) {
            ItemStack made = RecipeUtil.assembleResultItem(new SmithingRecipeInput(first(template), each, first(addition)), h.value());
            if (!made.isEmpty()) {
               outputs.add(made);
            }
         }
      }

      return outputs.isEmpty()
         ? null
         : SimpleDisplay.builder(VanillaPlugin.SMITHING, h.id())
            .slot(TeiSlot.input(0, 0, template))
            .slot(TeiSlot.input(18, 0, base))
            .slot(TeiSlot.input(36, 0, addition))
            .slot(TeiSlot.output(94, 0, List.copyOf(outputs)))
            .decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 62, y + 1))
            .build();
   }

   private static ItemStack first(List<ItemStack> stacks) {
      return stacks.isEmpty() ? ItemStack.EMPTY : stacks.getFirst();
   }

   private static List<ItemStack> filled(@Nullable List<ItemStack> stacks) {
      return stacks == null ? List.of() : stacks.stream().filter(s -> s != null && !s.isEmpty()).toList();
   }
}
