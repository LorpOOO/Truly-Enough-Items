package dev.lorp.tei.plugin.external;

import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientServices;
import dev.lorp.tei.platform.Services;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.common.platform.IPlatformFluidHelperInternal;
import mezz.jei.common.platform.IPlatformHelper;
import mezz.jei.common.platform.IPlatformRecipeHelper;
import mezz.jei.common.platform.IPlatformRenderHelper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.level.material.Fluid;

public final class CatalogPlatform implements IPlatformHelper {
   private static final long BUCKET = 1000L;
   private final CatalogPlatform.Fluids fluids = new CatalogPlatform.Fluids();
   private final CatalogPlatform.Recipes recipes = new CatalogPlatform.Recipes();

   @Override
   public IPlatformFluidHelperInternal<?> getFluidHelper() {
      return this.fluids;
   }

   @Override
   public IPlatformRenderHelper getRenderHelper() {
      return (minecraft, stack) -> minecraft.font;
   }

   @Override
   public IPlatformRecipeHelper getRecipeHelper() {
      return this.recipes;
   }

   private static final class Fluids implements IPlatformFluidHelperInternal<Object> {
      private static TeiFluidStack tei(Object fluid) {
         return Services.PLATFORM.toTeiFluid(fluid).orElse(TeiFluidStack.EMPTY);
      }

      @Override
      public IIngredientTypeWithSubtypes<Fluid, Object> getFluidIngredientType() {
         return (IIngredientTypeWithSubtypes<Fluid, Object>)Services.PLATFORM.jeiFluidType();
      }

      @Override
      public Object create(Holder<Fluid> fluid, long amount, DataComponentPatch patch) {
         return Services.PLATFORM.toJeiFluid(new TeiFluidStack(fluid, Services.PLATFORM.fromJeiAmount(amount), patch));
      }

      @Override
      public Object create(Holder<Fluid> fluid, long amount) {
         return this.create(fluid, amount, DataComponentPatch.EMPTY);
      }

      @Override
      public long bucketVolume() {
         return BUCKET * Services.PLATFORM.jeiFluidUnit();
      }

      @Override
      public Optional<TextureAtlasSprite> getStillFluidSprite(Object ingredient) {
         return Optional.ofNullable(ClientServices.CLIENT.fluidSprite(tei(ingredient)));
      }

      @Override
      public Component getDisplayName(Object ingredient) {
         return Services.PLATFORM.fluidName(tei(ingredient));
      }

      @Override
      public int getColorTint(Object ingredient) {
         int color = ClientServices.CLIENT.fluidTint(tei(ingredient));
         return (color & 0xFF000000) == 0 ? color | 0xFF000000 : color;
      }

      @Override
      public long getAmount(Object ingredient) {
         return tei(ingredient).getAmountLong() * Services.PLATFORM.jeiFluidUnit();
      }

      @Override
      public boolean isEmpty(Object ingredient) {
         return tei(ingredient).isEmpty();
      }

      @Override
      public DataComponentPatch getComponentsPatch(Object ingredient) {
         return tei(ingredient).getComponentsPatch();
      }

      @Override
      public void getTooltip(List<Component> tooltip, Object ingredient, TooltipFlag flag) {
         TeiFluidStack fluid = tei(ingredient);
         if (!fluid.isEmpty()) {
            tooltip.add(Services.PLATFORM.fluidName(fluid));
            if (flag.isAdvanced()) {
               tooltip.add(
                  Component.literal(BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString()).withStyle(net.minecraft.ChatFormatting.DARK_GRAY)
               );
            }
         }
      }

      @Override
      public Object copy(Object ingredient) {
         return Services.PLATFORM.toJeiFluid(tei(ingredient).copy());
      }

      @Override
      public Object copyWithAmount(Object ingredient, long amount) {
         return Services.PLATFORM.toJeiFluid(tei(ingredient).copyWithAmount(Services.PLATFORM.fromJeiAmount(amount)));
      }

      @Override
      public Object normalize(Object ingredient) {
         return this.copyWithAmount(ingredient, this.bucketVolume());
      }
   }

   private static final class Recipes implements IPlatformRecipeHelper {
      @Override
      public Ingredient getBase(SmithingRecipe recipe) {
         return recipe instanceof SmithingTransformRecipe t ? t.base : recipe instanceof SmithingTrimRecipe t ? t.base : Ingredient.EMPTY;
      }

      @Override
      public Ingredient getAddition(SmithingRecipe recipe) {
         return recipe instanceof SmithingTransformRecipe t ? t.addition : recipe instanceof SmithingTrimRecipe t ? t.addition : Ingredient.EMPTY;
      }

      @Override
      public Ingredient getTemplate(SmithingRecipe recipe) {
         return recipe instanceof SmithingTransformRecipe t ? t.template : recipe instanceof SmithingTrimRecipe t ? t.template : Ingredient.EMPTY;
      }
   }
}
