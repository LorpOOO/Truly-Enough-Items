package dev.emi.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.platform.EmiAgnos;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

public class EmiUtil {
   public static final Random RANDOM = new Random();

   public static String subId(ResourceLocation id) {
      return id.getNamespace() + "/" + id.getPath();
   }

   public static String subId(Block block) {
      return subId(EmiPort.getBlockRegistry().getKey(block));
   }

   public static String subId(Item item) {
      return subId(EmiPort.getItemRegistry().getKey(item));
   }

   public static String subId(Fluid fluid) {
      return subId(EmiPort.getFluidRegistry().getKey(fluid));
   }

   public static boolean showAdvancedTooltips() {
      Minecraft client = Minecraft.getInstance();
      return client.options.advancedItemTooltips;
   }

   public static String translateId(String prefix, ResourceLocation id) {
      return prefix + id.getNamespace() + "." + id.getPath().replace('/', '.');
   }

   public static String getModName(String namespace) {
      return EmiAgnos.getModName(namespace);
   }

   public static List<String> getStackTrace(Throwable t) {
      StringWriter writer = new StringWriter();
      t.printStackTrace(new PrintWriter(writer, true));
      return Arrays.asList(writer.getBuffer().toString().split("\n"));
   }

   public static TransientCraftingContainer getCraftingInventory() {
      return new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
         public boolean stillValid(Player player) {
            return false;
         }

         public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
         }

         public void slotsChanged(Container inventory) {
         }
      }, 3, 3);
   }

   public static int getOutputCount(EmiRecipe recipe, EmiIngredient stack) {
      int count = 0;

      for (EmiStack o : recipe.getOutputs()) {
         if (stack.getEmiStacks().contains(o)) {
            count = (int)((long)count + o.getAmount());
         }
      }

      return count;
   }
}
