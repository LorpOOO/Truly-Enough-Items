package dev.lorp.tei.plugin.external;

import dev.lorp.tei.client.FluidAmounts;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.TilingDirection;
import mezz.jei.api.gui.ingredient.IRecipeSlotRichTooltipCallback;
import mezz.jei.api.gui.ingredient.IRecipeSlotTooltipCallback;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.ISlottedWidgetFactory;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

final class CatalogLayout {
   final List<CatalogLayout.Slot> slots = new ArrayList<>();
   boolean shapeless;
   int shapelessX = -1;
   int shapelessY = -1;

   IRecipeLayoutBuilder builder() {
      return new CatalogLayout.LayoutBuilder();
   }

   private CatalogLayout.Slot add(CatalogLayout.Slot s) {
      this.slots.add(s);
      return s;
   }

   static int[] place(Object[] a, int w, int h) {
      if (a.length >= 6 && a[4] instanceof HorizontalAlignment ha && a[5] instanceof VerticalAlignment va) {
         int ax = (Integer)a[0];
         int ay = (Integer)a[1];
         int aw = (Integer)a[2];
         int ah = (Integer)a[3];

         int x = switch (ha) {
            case LEFT -> ax;
            case CENTER -> ax + (aw - w) / 2;
            case RIGHT -> ax + aw - w;
         };

         int y = switch (va) {
            case TOP -> ay;
            case CENTER -> ay + (ah - h) / 2;
            case BOTTOM -> ay + ah - h;
         };
         return new int[]{x, y};
      } else {
         return a.length >= 2 && a[0] instanceof Integer x && a[1] instanceof Integer y ? new int[]{x, y} : new int[]{0, 0};
      }
   }

   static IIngredientAcceptor<?> acceptor(List<ItemStack> sink) {
      CatalogLayout.Slot s = new CatalogLayout.Slot(RecipeIngredientRole.CATALYST, true);
      CatalogLayout.SlotBuilder b = new CatalogLayout.SlotBuilder(s);
      return CatalogProxy.of(IIngredientAcceptor.class, Map.of("addIngredients", (p, a) -> {
         invoke(() -> b.addIngredients((IIngredientType)a[0], (List)a[1]));
         sink.addAll(s.stacks);
         s.stacks.clear();
         return p;
      }, "addIngredient", (p, a) -> {
         invoke(() -> b.addIngredient((IIngredientType<Object>)a[0], a[1]));
         sink.addAll(s.stacks);
         s.stacks.clear();
         return p;
      }, "addItemStack", (p, a) -> {
         addAny(s, a[0]);
         sink.addAll(s.stacks);
         s.stacks.clear();
         return p;
      }));
   }

   private static void invoke(Runnable call) {
      try {
         call.run();
      } catch (RuntimeException var2) {
      }
   }

   static void markFluidType(CatalogLayout.Slot s, @Nullable Object type) {
      try {
         if (type instanceof IIngredientType<?> t && t == Services.PLATFORM.jeiFluidType()) {
            s.fluidSlot = true;
         }
      } catch (Throwable var3) {
      }
   }

   static void addTyped(CatalogLayout.Slot s, @Nullable Object type, @Nullable Object o) {
      if (o != null) {
         if (o instanceof ItemStack || CatalogFluids.asFluid(o) != null || o instanceof ItemLike) {
            addAny(s, o);
         } else if (type != null) {
            s.others.add(new Object[]{type, o});
         }
      }
   }

   static void addAny(CatalogLayout.Slot s, @Nullable Object o) {
      if (o instanceof ItemStack st) {
         if (!st.isEmpty()) {
            s.stacks.add(dev.lorp.tei.core.StackPool.internCopy(st));
         }
      } else {
         TeiFluidStack var5 = CatalogFluids.asFluid(o);
         if (var5 instanceof TeiFluidStack) {
            s.fluidSlot = true;
            if (!var5.isEmpty()) {
               addFluid(s, var5.getFluid(), (long)var5.getAmount());
               s.fluids.set(s.fluids.size() - 1, var5.copy());
            }
         } else if (o instanceof ItemLike il) {
            s.stacks.add(dev.lorp.tei.core.StackPool.intern(new ItemStack(il)));
         }
      }
   }

   static void addFluid(CatalogLayout.Slot s, Fluid fluid, long amount) {
      if (fluid != null && fluid != Fluids.EMPTY) {
         s.stacks.add(FluidIngredients.stack(fluid));
         s.fluids.add(new TeiFluidStack(fluid, (long)((int)Math.min(2147483647L, amount))));
         s.fluidNote = Component.translatable("tei.jei.fluid", new Object[]{new TeiFluidStack(fluid, 1000L).getHoverName(), FluidAmounts.text(amount)});
      }
   }

   private final class LayoutBuilder implements IRecipeLayoutBuilder {
      @Override
      public IRecipeSlotBuilder addSlot(RecipeIngredientRole role) {
         return new CatalogLayout.SlotBuilder(CatalogLayout.this.add(new CatalogLayout.Slot(role, false)));
      }

      @Override
      public IRecipeSlotBuilder addSlotToWidget(RecipeIngredientRole role, ISlottedWidgetFactory<?> widgetFactory) {
         return new CatalogLayout.SlotBuilder(CatalogLayout.this.add(new CatalogLayout.Slot(role, true)));
      }

      @Override
      public IIngredientAcceptor<?> addInvisibleIngredients(RecipeIngredientRole role) {
         return new CatalogLayout.SlotBuilder(CatalogLayout.this.add(new CatalogLayout.Slot(role, true)));
      }

      @Override
      public void moveRecipeTransferButton(int posX, int posY) {
      }

      @Override
      public void setShapeless() {
         CatalogLayout.this.shapeless = true;
      }

      @Override
      public void setShapeless(int posX, int posY) {
         CatalogLayout.this.shapeless = true;
         CatalogLayout.this.shapelessX = posX;
         CatalogLayout.this.shapelessY = posY;
      }

      @Override
      public void createFocusLink(IIngredientAcceptor<?>... slots) {
      }

      @Override
      public void createFocusLink(Collection<? extends IIngredientAcceptor<?>> slots) {
      }

      @Override
      public String toString() {
         return "TEI-JEI[IRecipeLayoutBuilder]";
      }
   }

   static final class Slot {
      final RecipeIngredientRole role;
      final boolean invisible;
      int x;
      int y;
      final List<ItemStack> stacks = new ArrayList<>();
      @Nullable
      Component fluidNote;
      boolean standardBackground;
      boolean outputBackground;
      @Nullable
      IDrawable background;
      @Nullable
      IDrawable overlay;
      int bgX;
      int bgY;
      int overlayX;
      int overlayY;
      @Nullable
      String name;
      boolean widgetOwned;
      final List<TeiFluidStack> fluids = new ArrayList<>();
      final List<Object> tooltipCallbacks = new ArrayList<>();
      final List<Object[]> others = new ArrayList<>();
      @Nullable
      List<ItemStack> carriers;
      @Nullable
      Object customRenderer;
      boolean fluidRenderer;
      boolean showCapacity;
      long capacity = 1000L;
      int fluidW = 16;
      int fluidH = 16;
      boolean fluidSlot;

      boolean emptyFluid() {
         return this.fluidSlot && !this.invisible && this.stacks.isEmpty() && this.fluids.isEmpty() && this.others.isEmpty() && this.customRenderer == null;
      }

      Slot(RecipeIngredientRole role, boolean invisible) {
         this.role = role;
         this.invisible = invisible;
      }
   }

   static final class SlotBuilder implements IRecipeSlotBuilder {
      private final CatalogLayout.Slot s;

      SlotBuilder(CatalogLayout.Slot s) {
         this.s = s;
      }

      public <I> IRecipeSlotBuilder addIngredients(IIngredientType<I> type, List<I> ingredients) {
         CatalogLayout.markFluidType(this.s, type);

         for (Object o : ingredients) {
            CatalogLayout.addTyped(this.s, type, o);
         }

         return this;
      }

      @Override
      public IRecipeSlotBuilder addIngredients(net.minecraft.world.item.crafting.Ingredient ingredient) {
         boolean fresh = this.s.stacks.isEmpty();
         for (ItemStack st : ingredient.getItems()) {
            CatalogLayout.addTyped(this.s, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, st);
         }

         net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag = null;
         if (fresh) {
            net.minecraft.world.item.crafting.Ingredient.Value[] values = ingredient.values;
            if (values != null && values.length == 1 && values[0] instanceof net.minecraft.world.item.crafting.Ingredient.TagValue tv) {
               tag = tv.tag();
            }
         }

         dev.lorp.tei.client.TagTooltip.remember(this.s.stacks, tag);
         return this;
      }

      public <I> IRecipeSlotBuilder addIngredient(IIngredientType<I> type, I ingredient) {
         CatalogLayout.markFluidType(this.s, type);
         CatalogLayout.addTyped(this.s, type, ingredient);
         return this;
      }

      public IRecipeSlotBuilder addIngredientsUnsafe(List<?> ingredients) {
         for (Object o : ingredients) {
            CatalogLayout.addAny(this.s, o);
         }

         return this;
      }

      public IRecipeSlotBuilder addTypedIngredients(List<ITypedIngredient<?>> ingredients) {
         for (Object o : ingredients) {
            if (o instanceof ITypedIngredient<?> t) {
               CatalogLayout.addTyped(this.s, t.getType(), t.getIngredient());
            }
         }

         return this;
      }

      public IRecipeSlotBuilder addOptionalTypedIngredients(List<Optional<ITypedIngredient<?>>> ingredients) {
         for (Object o : ingredients) {
            if (o instanceof Optional) {
               Optional<?> opt = (Optional<?>)o;
               if (opt.isPresent() && opt.get() instanceof ITypedIngredient<?> t) {
                  CatalogLayout.addTyped(this.s, t.getType(), t.getIngredient());
               }
            }
         }

         return this;
      }

      public IRecipeSlotBuilder addFluidStack(Fluid fluid) {
         this.s.fluidSlot = true;
         CatalogLayout.addFluid(this.s, fluid, 1000L);
         return this;
      }

      @Override
      public IRecipeSlotBuilder addFluidStack(Fluid fluid, long amount) {
         this.s.fluidSlot = true;
         CatalogLayout.addFluid(this.s, fluid, amount);
         return this;
      }

      @Override
      public IRecipeSlotBuilder addFluidStack(Fluid fluid, long amount, DataComponentPatch component) {
         this.s.fluidSlot = true;
         CatalogLayout.addFluid(this.s, fluid, amount);
         return this;
      }

      @Override
      public IRecipeSlotBuilder setPosition(int xPos, int yPos) {
         this.s.x = xPos;
         this.s.y = yPos;
         return this;
      }

      @Override
      public IRecipeSlotBuilder setPosition(
         int areaX, int areaY, int areaWidth, int areaHeight, HorizontalAlignment horizontalAlignment, VerticalAlignment verticalAlignment
      ) {
         int[] pos = CatalogLayout.place(new Object[]{areaX, areaY, areaWidth, areaHeight, horizontalAlignment, verticalAlignment}, 16, 16);
         this.s.x = pos[0];
         this.s.y = pos[1];
         return this;
      }

      @Override
      public int getWidth() {
         return 16;
      }

      @Override
      public int getHeight() {
         return 16;
      }

      @Override
      public IRecipeSlotBuilder addTooltipCallback(IRecipeSlotTooltipCallback tooltipCallback) {
         this.s.tooltipCallbacks.add(tooltipCallback);
         return this;
      }

      @Override
      public IRecipeSlotBuilder addRichTooltipCallback(IRecipeSlotRichTooltipCallback tooltipCallback) {
         this.s.tooltipCallbacks.add(tooltipCallback);
         return this;
      }

      @Override
      public IRecipeSlotBuilder setSlotName(String slotName) {
         this.s.name = slotName;
         return this;
      }

      @Override
      public IRecipeSlotBuilder setStandardSlotBackground() {
         this.s.standardBackground = true;
         this.s.outputBackground = false;
         this.s.background = null;
         return this;
      }

      @Override
      public IRecipeSlotBuilder setOutputSlotBackground() {
         this.s.outputBackground = true;
         this.s.standardBackground = false;
         this.s.background = null;
         return this;
      }

      @Override
      public IRecipeSlotBuilder setBackground(IDrawable background, int xOffset, int yOffset) {
         this.s.standardBackground = false;
         this.s.outputBackground = false;
         this.s.background = background;
         this.s.bgX = xOffset;
         this.s.bgY = yOffset;
         return this;
      }

      @Override
      public IRecipeSlotBuilder setHoverPadding(int paddingTop, int paddingBottom, int paddingLeft, int paddingRight) {
         return this;
      }

      @Override
      public IRecipeSlotBuilder setOverlay(IDrawable overlay, int xOffset, int yOffset) {
         this.s.overlay = overlay;
         this.s.overlayX = xOffset;
         this.s.overlayY = yOffset;
         return this;
      }

      @Override
      public IRecipeSlotBuilder setFluidRenderer(long capacity, boolean showCapacity, int width, int height) {
         this.s.fluidRenderer = true;
         this.s.fluidSlot = true;
         this.s.capacity = Math.max(1L, capacity);
         this.s.showCapacity = showCapacity;
         this.s.fluidW = width;
         this.s.fluidH = height;
         return this;
      }

      @Override
      public IRecipeSlotBuilder setFluidRenderer(long capacity, boolean showCapacity, int width, int height, TilingDirection tilingDirection) {
         return this.setFluidRenderer(capacity, showCapacity, width, height);
      }

      @Override
      public <T> IRecipeSlotBuilder setCustomRenderer(IIngredientType<T> ingredientType, IIngredientRenderer<T> ingredientRenderer) {
         this.s.customRenderer = ingredientRenderer;
         return this;
      }

      @Override
      public String toString() {
         return "TEI-JEI[IRecipeSlotBuilder]";
      }
   }
}
