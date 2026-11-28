package dev.lorp.tei.compat.ae2.integration.modules.jei.converters;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.google.common.primitives.Ints;
import dev.lorp.tei.compat.ae2.api.integrations.jei.IngredientConverter;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientType;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class ItemIngredientConverter implements IngredientConverter<ItemStack> {
   @Override
   public IIngredientType<ItemStack> getIngredientType() {
      return VanillaTypes.ITEM_STACK;
   }

   @Nullable
   public ItemStack getIngredientFromStack(GenericStack stack) {
      return stack.what() instanceof AEItemKey itemKey ? itemKey.toStack(Math.max(1, Ints.saturatedCast(stack.amount()))) : null;
   }

   @Nullable
   public GenericStack getStackFromIngredient(ItemStack ingredient) {
      return GenericStack.fromItemStack(ingredient);
   }
}
