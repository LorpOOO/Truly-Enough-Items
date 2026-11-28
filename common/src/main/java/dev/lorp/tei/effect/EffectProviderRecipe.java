package dev.lorp.tei.effect;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;

public record EffectProviderRecipe(
   Optional<Holder<MobEffect>> effect, List<Ingredient> providers, HolderSet<MobEffect> effectProviders, HolderSet<Fluid> fluidProviders
) {
   public static final MapCodec<EffectProviderRecipe> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
               BuiltInRegistries.MOB_EFFECT.holderByNameCodec().optionalFieldOf("effect").forGetter(EffectProviderRecipe::effect),
               EffectRecipes.PROVIDER.listOf().optionalFieldOf("providers", List.of()).forGetter(EffectProviderRecipe::providers),
               RegistryCodecs.homogeneousList(Registries.MOB_EFFECT)
                  .optionalFieldOf("effect_providers", HolderSet.empty())
                  .forGetter(EffectProviderRecipe::effectProviders),
               RegistryCodecs.homogeneousList(Registries.FLUID)
                  .optionalFieldOf("fluid_providers", HolderSet.empty())
                  .forGetter(EffectProviderRecipe::fluidProviders)
            )
            .apply(i, EffectProviderRecipe::new)
   );
   public static final StreamCodec<RegistryFriendlyByteBuf, EffectProviderRecipe> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.optional(ByteBufCodecs.holderRegistry(Registries.MOB_EFFECT)),
      EffectProviderRecipe::effect,
      Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()),
      EffectProviderRecipe::providers,
      ByteBufCodecs.holderSet(Registries.MOB_EFFECT),
      EffectProviderRecipe::effectProviders,
      ByteBufCodecs.holderSet(Registries.FLUID),
      EffectProviderRecipe::fluidProviders,
      EffectProviderRecipe::new
   );

   public EffectProviderRecipe(
      Optional<Holder<MobEffect>> effect, List<Ingredient> providers, HolderSet<MobEffect> effectProviders, HolderSet<Fluid> fluidProviders
   ) {
      providers = providers.stream().filter(p -> !p.isEmpty()).toList();
      this.effect = effect;
      this.providers = providers;
      this.effectProviders = effectProviders;
      this.fluidProviders = fluidProviders;
   }

   public boolean appliesTo(Holder<MobEffect> e) {
      return this.effect.isEmpty() || this.effect.get().value() == e.value();
   }
}
