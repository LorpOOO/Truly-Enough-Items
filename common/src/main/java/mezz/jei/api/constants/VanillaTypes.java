package mezz.jei.api.constants;

import java.util.Optional;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class VanillaTypes {
   public static final IIngredientTypeWithSubtypes<Item, ItemStack> ITEM_STACK = new IIngredientTypeWithSubtypes<Item, ItemStack>() {
      @Override
      public String getUid() {
         return "item_stack";
      }

      @Override
      public Class<? extends ItemStack> getIngredientClass() {
         return ItemStack.class;
      }

      @Override
      public Optional<ItemStack> getRepresentativeIngredient() {
         return Optional.of(new ItemStack(Items.DIAMOND_PICKAXE));
      }

      @Override
      public Class<? extends Item> getIngredientBaseClass() {
         return Item.class;
      }

      public Item getBase(ItemStack ingredient) {
         return ingredient.getItem();
      }

      public ItemStack getDefaultIngredient(Item base) {
         return base.getDefaultInstance();
      }
   };

   private VanillaTypes() {
   }
}
