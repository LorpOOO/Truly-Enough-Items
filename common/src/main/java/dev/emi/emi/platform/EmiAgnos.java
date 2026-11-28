package dev.emi.emi.platform;

import com.google.common.collect.Lists;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.emi.emi.EmiPort;
import dev.emi.emi.EmiRenderHelper;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.FluidEmiStack;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientServices;
import dev.lorp.tei.platform.Services;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

public final class EmiAgnos {
   private EmiAgnos() {
   }

   public static boolean isForge() {
      return Services.PLATFORM.loaderName().equals("neoforge");
   }

   public static String getModName(String namespace) {
      if (namespace.equals("c")) {
         return "Common";
      } else {
         Optional<String> name = Services.PLATFORM.modName(namespace);
         if (name.isEmpty()) {
            name = Services.PLATFORM.modName(namespace.replace('_', '-'));
         }

         if (name.isPresent()) {
            return name.get();
         } else {
            StringBuilder sb = new StringBuilder();

            for (String w : namespace.replace('_', ' ').split(" ")) {
               if (!w.isEmpty()) {
                  if (!sb.isEmpty()) {
                     sb.append(' ');
                  }

                  sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
               }
            }

            return sb.toString();
         }
      }
   }

   public static boolean isModLoaded(String id) {
      return Services.PLATFORM.isModLoaded(id);
   }

   public static List<ClientTooltipComponent> getItemTooltip(ItemStack stack) {
      return ClientServices.CLIENT.itemTooltipComponents(stack);
   }

   public static Component getFluidName(Fluid fluid, DataComponentPatch componentChanges) {
      return new TeiFluidStack(fluid, 1000L, componentChanges).getHoverName();
   }

   public static List<Component> getFluidTooltip(Fluid fluid, DataComponentPatch componentChanges) {
      List<Component> tooltip = Lists.newArrayList();
      tooltip.add(getFluidName(fluid, componentChanges));
      Minecraft client = Minecraft.getInstance();
      if (client.options.advancedItemTooltips) {
         tooltip.add(EmiPort.literal(EmiPort.getFluidRegistry().getKey(fluid).toString()).withStyle(ChatFormatting.DARK_GRAY));
      }

      return tooltip;
   }

   public static boolean isFloatyFluid(FluidEmiStack stack) {
      Fluid fluid = stack.getKeyOfType(Fluid.class);
      return fluid != null && Services.PLATFORM.isLighterThanAir(fluid);
   }

   public static void renderFluid(FluidEmiStack stack, PoseStack matrices, int x, int y, float delta) {
      renderFluid(stack, matrices, x, y, delta, 0, 0, 16, 16);
   }

   public static void renderFluid(FluidEmiStack stack, PoseStack matrices, int x, int y, float delta, int xOff, int yOff, int width, int height) {
      Fluid fluid = stack.getKeyOfType(Fluid.class);
      if (fluid != null) {
         TeiFluidStack fs = new TeiFluidStack(fluid, 1000L, stack.getComponentChanges());
         TextureAtlasSprite sprite = ClientServices.CLIENT.fluidSprite(fs);
         if (sprite != null) {
            int color = ClientServices.CLIENT.fluidTint(fs);
            EmiRenderHelper.drawTintedSprite(matrices, sprite, color, x, y, xOff, yOff, width, height);
         }
      }
   }

   public static EmiStack createFluidStack(Object object) {
      TeiFluidStack f = Services.PLATFORM.toTeiFluid(object).orElse(null);
      return f != null ? EmiStack.of(f.getFluid(), f.getComponentsPatch(), f.getAmountLong()) : EmiStack.EMPTY;
   }

   public static boolean canBatch(ItemStack stack) {
      Minecraft client = Minecraft.getInstance();
      BakedModel model = client.getItemRenderer().getModel(stack, client.level, null, 0);
      return model != null && model.getClass() == SimpleBakedModel.class;
   }

   public static Map<Item, Integer> getFuelMap() {
      Object2IntMap<Item> fuelMap = new Object2IntOpenHashMap();

      for (Item item : EmiPort.getItemRegistry()) {
         int time = Services.PLATFORM.burnTime(item.getDefaultInstance());
         if (time > 0) {
            fuelMap.put(item, time);
         }
      }

      return fuelMap;
   }

   public static BakedModel getBakedTagModel(ResourceLocation id) {
      return ClientServices.CLIENT.standaloneModel(id);
   }
}
