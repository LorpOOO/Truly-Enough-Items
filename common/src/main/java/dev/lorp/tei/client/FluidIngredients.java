package dev.lorp.tei.client;

import dev.lorp.tei.fluid.TeiFluidStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

public final class FluidIngredients {
   public static final String TYPE_ID = "tei:fluid";
   private static final ModIngredientStacks.Handler HANDLER = new ModIngredientStacks.Handler() {
      @Override
      public void render(GuiGraphics g, Object ingredient) {
         TagTooltip.Client.drawFluid(g, new TeiFluidStack((Fluid)ingredient, 1000L), 0, 0);
      }

      @Override
      public List<Component> tooltip(Object ingredient) {
         List<Component> lines = new ArrayList<>();
         lines.add(new TeiFluidStack((Fluid)ingredient, 1000L).getHoverName());
         return lines;
      }

      @Override
      public String name(Object ingredient) {
         return new TeiFluidStack((Fluid)ingredient, 1000L).getHoverName().getString();
      }

      @Override
      public String namespace(Object ingredient) {
         return BuiltInRegistries.FLUID.getKey((Fluid)ingredient).getNamespace();
      }

      @Override
      public String uid(Object ingredient) {
         return BuiltInRegistries.FLUID.getKey((Fluid)ingredient).toString();
      }
   };

   private FluidIngredients() {
   }

   public static ItemStack stack(Fluid fluid) {
      return ModIngredientStacks.carrier("tei:fluid", "tei:fluid", fluid, HANDLER, true);
   }

   public static List<ItemStack> listStacks() {
      List<ItemStack> out = new ArrayList<>();

      for (Fluid f : BuiltInRegistries.FLUID) {
         if (f != Fluids.EMPTY && !TeiTags.isFlowingVariant(f)) {
            try {
               out.add(stack(f));
            } catch (Throwable var4) {
            }
         }
      }

      return out;
   }

   /** The fluid a filled container item holds (a bucket's contents), or null; for looking up the fluid's recipes too. */
   @Nullable
   public static Fluid containedFluid(ItemStack stack) {
      if (!stack.isEmpty() && stack.getItem() instanceof net.minecraft.world.item.BucketItem bucket) {
         Fluid f = bucket.content;
         return f == null || f == Fluids.EMPTY ? null : f;
      } else {
         return null;
      }
   }

   @Nullable
   public static Fluid fluidOf(ItemStack stack) {
      ModIngredientStacks.Entry e = ModIngredientStacks.entry(stack);
      return e != null && "tei:fluid".equals(e.typeId()) && e.ingredient() instanceof Fluid f ? f : null;
   }
}
