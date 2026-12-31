package dev.lorp.tei.effect;

import net.minecraft.world.entity.EntityType;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import com.mojang.serialization.Codec;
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
   Optional<Holder<MobEffect>> effect,
   List<String> effects,
   List<Ingredient> providers,
   List<String> mobs,
   HolderSet<MobEffect> effectProviders,
   HolderSet<Fluid> fluidProviders
) {
   public static final MapCodec<EffectProviderRecipe> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
               BuiltInRegistries.MOB_EFFECT.holderByNameCodec().optionalFieldOf("effect").forGetter(EffectProviderRecipe::effect),
               Codec.STRING.listOf().optionalFieldOf("effects", List.of()).forGetter(EffectProviderRecipe::effects),
               EffectRecipes.PROVIDER.listOf().optionalFieldOf("providers", List.of()).forGetter(EffectProviderRecipe::providers),
               Codec.STRING.listOf().optionalFieldOf("mobs", List.of()).forGetter(EffectProviderRecipe::mobs),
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
      ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()),
      EffectProviderRecipe::effects,
      Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()),
      EffectProviderRecipe::providers,
      ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()),
      EffectProviderRecipe::mobs,
      ByteBufCodecs.holderSet(Registries.MOB_EFFECT),
      EffectProviderRecipe::effectProviders,
      ByteBufCodecs.holderSet(Registries.FLUID),
      EffectProviderRecipe::fluidProviders,
      EffectProviderRecipe::new
   );

   public EffectProviderRecipe {
      providers = providers.stream().filter(p -> !p.isEmpty()).toList();
   }

   public boolean appliesTo(Holder<MobEffect> e) {
      if (this.effect.isPresent()) {
         return this.effect.get().value() == e.value();
      }

      return this.effects.isEmpty() || this.effects.stream().anyMatch(name -> matches(name, e));
   }

   private static boolean matches(String name, Holder<MobEffect> e) {
      ResourceLocation id = ResourceLocation.tryParse(name.startsWith("#") ? name.substring(1) : name);
      return id != null && (name.startsWith("#") ? e.is(TagKey.create(Registries.MOB_EFFECT, id)) : e.is(id));
   }

   public List<EntityType<?>> mobTypes() {
      List<EntityType<?>> out = new ArrayList<>();

      for (String mob : this.mobs) {
         ResourceLocation id = ResourceLocation.tryParse(mob.startsWith("#") ? mob.substring(1) : mob);
         if (id != null) {
            if (mob.startsWith("#")) {
               BuiltInRegistries.ENTITY_TYPE.getTagOrEmpty(TagKey.create(Registries.ENTITY_TYPE, id)).forEach(h -> out.add(h.value()));
            } else {
               BuiltInRegistries.ENTITY_TYPE.getOptional(id).ifPresent(out::add);
            }
         }
      }

      return out;
   }
}
