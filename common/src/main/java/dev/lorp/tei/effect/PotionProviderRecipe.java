package dev.lorp.tei.effect;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.crafting.Ingredient;

public record PotionProviderRecipe(List<Holder<Potion>> potions, List<Ingredient> providers) {
   public static final MapCodec<PotionProviderRecipe> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
               BuiltInRegistries.POTION.holderByNameCodec().listOf().optionalFieldOf("potions", List.of()).forGetter(PotionProviderRecipe::potions),
               EffectRecipes.PROVIDER.listOf().fieldOf("providers").forGetter(PotionProviderRecipe::providers)
            )
            .apply(i, PotionProviderRecipe::new)
   );
   public static final StreamCodec<RegistryFriendlyByteBuf, PotionProviderRecipe> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.holderRegistry(Registries.POTION).apply(ByteBufCodecs.list()),
      PotionProviderRecipe::potions,
      Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()),
      PotionProviderRecipe::providers,
      PotionProviderRecipe::new
   );

   public PotionProviderRecipe(List<Holder<Potion>> potions, List<Ingredient> providers) {
      providers = providers.stream().filter(p -> !p.isEmpty()).toList();
      this.potions = potions;
      this.providers = providers;
   }
}
