package dev.lorp.tei.compat.ae2.integration.modules.jei.subtypes;

import appeng.api.ids.AEComponents;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class FacadeSubtypeInterpreter implements ISubtypeInterpreter<ItemStack> {
   public static final FacadeSubtypeInterpreter INSTANCE = new FacadeSubtypeInterpreter();

   private FacadeSubtypeInterpreter() {
   }

   @Nullable
   public Object getSubtypeData(ItemStack ingredient, UidContext context) {
      return ingredient.get(AEComponents.FACADE_ITEM);
   }

   public String getLegacyStringSubtypeInfo(ItemStack ingredient, UidContext context) {
      Holder<Item> facadeItem = (Holder<Item>)ingredient.get(AEComponents.FACADE_ITEM);
      return facadeItem == null ? "" : ((Item)facadeItem.value()).builtInRegistryHolder().key().location().toString();
   }
}
