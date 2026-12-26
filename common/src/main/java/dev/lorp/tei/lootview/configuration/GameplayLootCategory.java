package dev.lorp.tei.lootview.configuration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

public class GameplayLootCategory extends LootCategory<ResourceLocation> {
   private static final Codec<Pattern> PATTERN_CODEC = Codec.STRING.xmap(Pattern::compile, Pattern::pattern);
   public static final MapCodec<GameplayLootCategory> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
               ResourceLocation.CODEC.fieldOf("key").forGetter(LootCategory::getKey),
               BuiltInRegistries.ITEM.byNameCodec().fieldOf("icon").forGetter(LootCategory::getIcon),
               Codec.BOOL.optionalFieldOf("hide", false).forGetter(LootCategory::isHidden),
               Ingredient.CODEC.listOf().optionalFieldOf("catalysts", Collections.emptyList()).forGetter(LootCategory::getCatalysts),
               PATTERN_CODEC.listOf().fieldOf("pattern").forGetter(src -> src.patterns)
            )
            .apply(instance, GameplayLootCategory::new)
   );
   private final List<Pattern> patterns;

   public GameplayLootCategory(ResourceLocation key, Item icon, boolean hide, List<Ingredient> catalysts, List<Pattern> patterns) {
      super(key, icon, LootCategory.Type.GAMEPLAY, hide, catalysts);
      this.patterns = patterns;
   }

   public List<String> patterns() {
      return this.patterns.stream().map(Pattern::pattern).toList();
   }

   public boolean validate(ResourceLocation path) {
      return this.patterns.stream().anyMatch(p -> p.matcher(path.toString()).find());
   }
}
