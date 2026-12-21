package dev.lorp.tei.plugin.external;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.EmiRecipeManager;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.emi.emi.registry.EmiRecipes;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.CycleClock;
import dev.lorp.tei.client.gui.DisplayRenderer;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Makes the emulated {@code EmiApi.getRecipeManager()} cover every recipe TEI shows, not only the ones EMI plugins added.
 * Recipes that came from EMI plugins are returned as the plugin's own {@link EmiRecipe}; TEI's native displays (vanilla
 * crafting, smelting, loot, data menus, ...) are wrapped in {@link DisplayRecipe}, whose widgets draw the display exactly as
 * TEI's recipe screen does and expose its slots as {@link SlotWidget}s. Lookups follow TEI's own order. Client only.
 */
public final class TeiEmiBridge {
   public static final EmiRecipeManager MANAGER = new Manager();
   // Adapters for the current index only. (A WeakHashMap would never let go: each adapter holds its display, its key.)
   private static Object cacheOwner;
   private static final Map<TeiDisplay, EmiRecipe> RECIPES = new java.util.IdentityHashMap<>();
   private static final Map<TeiCategory, EmiRecipeCategory> CATEGORIES = new java.util.IdentityHashMap<>();

   private static synchronized void checkOwner() {
      RecipeIndex now = IndexManager.get();
      if (cacheOwner != now) {
         cacheOwner = now;
         RECIPES.clear();
         CATEGORIES.clear();
      }
   }

   private TeiEmiBridge() {
   }

   /** Index swapped: drop the adapters of the previous one (they hold its displays). */
   public static synchronized void onIndexSwap() {
      cacheOwner = null;
      RECIPES.clear();
      CATEGORIES.clear();
   }

   /** The EMI view of a TEI display: the original recipe for EMI-plugin displays, an adapter otherwise. */
   public static EmiRecipe recipe(TeiDisplay d) {
      EmiRecipe own = WidgetDisplay.emiRecipeOf(d);
      if (own != null) {
         return own;
      }

      synchronized (TeiEmiBridge.class) {
         checkOwner();
         return RECIPES.computeIfAbsent(d, DisplayRecipe::new);
      }
   }

   /** The EMI category for a TEI category: the plugin's own category when an EMI plugin made it, an adapter otherwise. */
   public static EmiRecipeCategory category(TeiCategory c) {
      for (EmiRecipeCategory ec : EmiRecipes.manager.getCategories()) {
         try {
            if (c.id().equals(EmiRecipes.teiCategoryId(ec))) {
               return ec;
            }
         } catch (Throwable ignored) {
         }
      }

      synchronized (TeiEmiBridge.class) {
         checkOwner();
         return CATEGORIES.computeIfAbsent(c, CategoryAdapter::new);
      }
   }

   @Nullable
   private static RecipeIndex index() {
      try {
         RecipeIndex idx = IndexManager.get();
         return idx == RecipeIndex.EMPTY ? null : idx;
      } catch (Throwable t) {
         return null;
      }
   }

   private static List<EmiRecipe> map(List<TeiDisplay> displays, RecipeIndex idx) {
      List<EmiRecipe> out = new ArrayList<>(displays.size());
      for (TeiDisplay d : displays) {
         try {
            if (idx.isVisible(d)) {
               out.add(recipe(d));
            }
         } catch (Throwable ignored) {
         }
      }

      return out;
   }

   /** TEI-ordered results first, then any EMI-plugin recipe the index did not list (e.g. fluid lookups). */
   private static List<EmiRecipe> merge(List<EmiRecipe> first, List<EmiRecipe> base) {
      if (base.isEmpty()) {
         return first;
      }

      Set<EmiRecipe> seen = Collections.newSetFromMap(new IdentityHashMap<>());
      seen.addAll(first);
      List<EmiRecipe> out = new ArrayList<>(first);
      for (EmiRecipe r : base) {
         if (seen.add(r)) {
            out.add(r);
         }
      }

      return out;
   }

   private static final class Manager implements EmiRecipeManager {
      private static EmiRecipeManager base() {
         return EmiRecipes.manager;
      }

      @Override
      public List<EmiRecipeCategory> getCategories() {
         RecipeIndex idx = index();
         if (idx == null) {
            return base().getCategories();
         }

         Map<EmiRecipeCategory, Boolean> out = new LinkedHashMap<>();
         for (TeiCategory c : idx.categories()) {
            try {
               out.put(category(c), Boolean.TRUE);
            } catch (Throwable ignored) {
            }
         }

         for (EmiRecipeCategory c : base().getCategories()) {
            out.putIfAbsent(c, Boolean.TRUE);
         }

         return List.copyOf(out.keySet());
      }

      @Override
      public List<EmiIngredient> getWorkstations(EmiRecipeCategory category) {
         if (category instanceof CategoryAdapter a) {
            List<EmiIngredient> out = new ArrayList<>();
            for (ItemStack s : a.category.workstations()) {
               if (!s.isEmpty()) {
                  out.add(EmiStack.of(s));
               }
            }

            return out;
         }

         return base().getWorkstations(category);
      }

      @Override
      public List<EmiRecipe> getRecipes() {
         RecipeIndex idx = index();
         return idx == null ? base().getRecipes() : merge(map(idx.displays(), idx), base().getRecipes());
      }

      @Override
      public List<EmiRecipe> getRecipes(EmiRecipeCategory category) {
         RecipeIndex idx = index();
         if (idx != null) {
            TeiCategory c = category instanceof CategoryAdapter a ? a.category : idx.category(EmiRecipes.teiCategoryId(category));
            if (c != null) {
               return merge(map(idx.inCategory(c), idx), base().getRecipes(category));
            }
         }

         return base().getRecipes(category);
      }

      @Nullable
      @Override
      public EmiRecipe getRecipe(ResourceLocation id) {
         RecipeIndex idx = index();
         if (idx != null && id != null) {
            try {
               TeiDisplay d = idx.byRecipeId(id);
               if (d != null) {
                  return recipe(d);
               }
            } catch (Throwable ignored) {
            }
         }

         return base().getRecipe(id);
      }

      @Override
      public List<EmiRecipe> getRecipesByInput(EmiStack stack) {
         RecipeIndex idx = index();
         ItemStack is = itemOf(stack);
         if (idx == null || is.isEmpty()) {
            return base().getRecipesByInput(stack);
         }

         return merge(map(idx.usesOf(is), idx), base().getRecipesByInput(stack));
      }

      @Override
      public List<EmiRecipe> getRecipesByOutput(EmiStack stack) {
         RecipeIndex idx = index();
         ItemStack is = itemOf(stack);
         if (idx == null || is.isEmpty()) {
            return base().getRecipesByOutput(stack);
         }

         return merge(map(idx.recipesFor(is), idx), base().getRecipesByOutput(stack));
      }

      private static ItemStack itemOf(EmiStack stack) {
         try {
            ItemStack is = stack == null ? ItemStack.EMPTY : stack.getItemStack();
            return is == null ? ItemStack.EMPTY : is;
         } catch (Throwable t) {
            return ItemStack.EMPTY;
         }
      }
   }

   static final class CategoryAdapter extends EmiRecipeCategory {
      final TeiCategory category;

      CategoryAdapter(TeiCategory category) {
         super(category.id(), EmiStack.of(category.icon()));
         this.category = category;
      }

      @Override
      public Component getName() {
         return this.category.title();
      }
   }

   /** EMI view of a native TEI display. */
   public static final class DisplayRecipe implements EmiRecipe {
      private final TeiDisplay display;

      DisplayRecipe(TeiDisplay display) {
         this.display = display;
      }

      public TeiDisplay display() {
         return this.display;
      }

      @Override
      public EmiRecipeCategory getCategory() {
         return category(this.display.category());
      }

      @Nullable
      @Override
      public ResourceLocation getId() {
         return this.display.id();
      }

      @Override
      public List<EmiIngredient> getInputs() {
         return this.ingredients(TeiSlot.Role.INPUT);
      }

      @Override
      public List<EmiIngredient> getCatalysts() {
         return this.ingredients(TeiSlot.Role.CATALYST);
      }

      @Override
      public List<EmiStack> getOutputs() {
         List<EmiStack> out = new ArrayList<>();
         for (TeiSlot s : this.display.slots()) {
            if (s.role() == TeiSlot.Role.OUTPUT) {
               for (ItemStack st : s.stacks()) {
                  if (!st.isEmpty()) {
                     out.add(EmiStack.of(st));
                  }
               }
            }
         }

         return out;
      }

      private List<EmiIngredient> ingredients(TeiSlot.Role role) {
         List<EmiIngredient> out = new ArrayList<>();
         for (TeiSlot s : this.display.slots()) {
            if (s.role() == role) {
               out.add(ingredient(s));
            }
         }

         return out;
      }

      private static EmiIngredient ingredient(TeiSlot s) {
         List<EmiStack> stacks = new ArrayList<>(s.stacks().size());
         for (ItemStack st : s.stacks()) {
            if (!st.isEmpty()) {
               stacks.add(EmiStack.of(st));
            }
         }

         return stacks.isEmpty() ? EmiStack.EMPTY : stacks.size() == 1 ? stacks.getFirst() : EmiIngredient.of(stacks);
      }

      @Override
      public int getDisplayWidth() {
         return this.display.width();
      }

      @Override
      public int getDisplayHeight() {
         return this.display.height();
      }

      @Override
      public boolean supportsRecipeTree() {
         return false;
      }

      @Override
      public void addWidgets(WidgetHolder widgets) {
         widgets.add(new DisplayWidget(this.display));
         for (TeiSlot s : this.display.slots()) {
            if (!s.hidden()) {
               SlotWidget w = new SilentSlotWidget(ingredient(s), s.x(), s.y()).large(s.large()).recipeContext(this);
               if (s.role() == TeiSlot.Role.CATALYST) {
                  w.catalyst(true);
               }

               try {
                  for (Component line : this.display.slotTooltip(s)) {
                     w.appendTooltip(line);
                  }
               } catch (Throwable ignored) {
               }

               widgets.add(w);
            }
         }
      }
   }

   /** Draws the display (slot backs, stacks, arrows, text, decorations) like TEI's recipe screen, minus TEI's panel. */
   static final class DisplayWidget extends Widget {
      private final TeiDisplay display;

      DisplayWidget(TeiDisplay display) {
         this.display = display;
      }

      @Override
      public Bounds getBounds() {
         return new Bounds(0, 0, this.display.width(), this.display.height());
      }

      @Override
      public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
         try {
            // Only other mods draw through this widget (TEI's own screens draw displays directly), so leave out TEI's panel:
            // the caller has its own frame. Slot backs, arrows, text and decorations stay.
            DisplayRenderer.renderEmbedded(g, this.display, 0, 0, mouseX, mouseY, CycleClock.tick());
         } catch (Throwable t) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Display {} failed to draw through the EMI bridge", this.display.id(), t);
         }
      }

      @Override
      public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
         try {
            List<ClientTooltipComponent> out = new ArrayList<>();
            for (Component c : this.display.tooltip(mouseX, mouseY)) {
               out.add(ClientTooltipComponent.create(c.getVisualOrderText()));
            }

            return out;
         } catch (Throwable t) {
            return List.of();
         }
      }
   }

   /** A slot that DisplayWidget already draws: keeps the stack, tooltip and clicks, draws nothing itself. */
   static final class SilentSlotWidget extends SlotWidget {
      SilentSlotWidget(EmiIngredient stack, int x, int y) {
         super(stack, x, y);
      }

      @Override
      public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      }
   }
}
