package dev.lorp.tei.effect;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.lorp.tei.platform.Services;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

public final class EffectRecipes {
   public static final String NAMESPACE = "tei";
   public static final ResourceLocation EFFECT_PROVIDER = ResourceLocation.fromNamespaceAndPath("tei", "effect_provider");
   public static final ResourceLocation POTION_PROVIDER = ResourceLocation.fromNamespaceAndPath("tei", "potion_provider");
   static final Codec<Ingredient> PROVIDER = Codec.withAlternative(
      RecordCodecBuilder.create(
         i -> i.group(
                  ItemStack.ITEM_NON_AIR_CODEC.fieldOf("item").forGetter(x -> x.getItems()[0].getItemHolder()),
                  DataComponentPatch.CODEC.fieldOf("components").forGetter(x -> x.getItems()[0].getComponentsPatch())
               )
               .apply(i, (item, patch) -> Services.PLATFORM.exactIngredient(new ItemStack(item, 1, patch)))
      ),
      Ingredient.CODEC_NONEMPTY
   );

   private EffectRecipes() {
   }

   public static boolean isEffectType(String type) {
      return type.equals(EFFECT_PROVIDER.toString()) || type.equals(POTION_PROVIDER.toString());
   }
}
