package dev.lorp.tei.lootview.configuration;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.lorp.tei.lootview.Utils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;

public class LootViewConfig {
   public static final int CURRENT_VERSION = 3;
   public static final Codec<LootViewConfig> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               Codec.INT.optionalFieldOf("configVersion", 0).forGetter(c -> c.configVersion),
               BlockLootCategory.CODEC.codec().listOf().optionalFieldOf("blockCategories", Collections.emptyList()).forGetter(c -> c.blockCategories),
               EntityLootCategory.CODEC.codec().listOf().optionalFieldOf("entityCategories", Collections.emptyList()).forGetter(c -> c.entityCategories),
               GameplayLootCategory.CODEC.codec().listOf().optionalFieldOf("gameplayCategories", Collections.emptyList()).forGetter(c -> c.gameplayCategories),
               TradeLootCategory.CODEC.codec().listOf().optionalFieldOf("tradeCategories", Collections.emptyList()).forGetter(c -> c.tradeCategories),
               ResourceLocation.CODEC.listOf().optionalFieldOf("disabledEntities", Collections.emptyList()).forGetter(c -> c.disabledEntities),
               Codec.BOOL.optionalFieldOf("logMoreStatistics", false).forGetter(c -> c.logMoreStatistics),
               Codec.BOOL.optionalFieldOf("showInGameNames", true).forGetter(c -> c.showInGameNames)
            )
            .apply(instance, (version, blocks, entities, gameplay, trades, disabled, log, show) -> {
               LootViewConfig config = new LootViewConfig();
               config.configVersion = version;
               config.disabledEntities = new ArrayList<>(disabled);
               config.logMoreStatistics = log;
               config.showInGameNames = show;
               config.blockCategories = blocks;
               config.entityCategories = entities;
               config.gameplayCategories = gameplay;
               config.tradeCategories = trades;
               return config;
            })
   );
   public int configVersion = 0;
   public List<BlockLootCategory> blockCategories;
   public List<EntityLootCategory> entityCategories;
   public List<GameplayLootCategory> gameplayCategories;
   public List<TradeLootCategory> tradeCategories;
   public List<ResourceLocation> disabledEntities;
   public boolean logMoreStatistics = false;
   public boolean showInGameNames = true;

   public LootViewConfig() {
      this.blockCategories = new ArrayList<>();
      this.blockCategories.add(new BlockLootCategory(Utils.modLoc("plant_loot"), Items.DIAMOND_HOE, false, of(), List.of(Either.left(BlockTags.CROPS))));
      this.blockCategories.add(new BlockLootCategory(Utils.modLoc("block_loot"), Items.DIAMOND_PICKAXE, false, of(), Collections.emptyList()));
      this.entityCategories = new ArrayList<>();
      this.entityCategories.add(new EntityLootCategory(Utils.modLoc("entity_loot"), Items.SKELETON_SKULL, false, of(), Collections.emptyList()));
      this.gameplayCategories = new ArrayList<>();
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("chest_loot"),
               Items.CHEST,
               false,
               of(),
               List.of(Pattern.compile("^.*:chests/[a-z_]*$"), Pattern.compile("^.*:chests/village/[a-z_]*$"))
            )
         );
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("trial_chambers"),
               Items.TRIAL_SPAWNER,
               false,
               of(Items.TRIAL_SPAWNER, Items.TRIAL_KEY, Items.OMINOUS_TRIAL_KEY),
               List.of(
                  Pattern.compile("^.*:chests/trial_chambers/.*$"),
                  Pattern.compile("^.*:pots/trial_chambers/.*$"),
                  Pattern.compile("^.*:dispensers/trial_chambers/.*$"),
                  Pattern.compile("^.*:spawners/ominous/trial_chamber/.*$"),
                  Pattern.compile("^.*:spawners/trial_chamber/.*$"),
                  Pattern.compile("^.*:equipment/.*$")
               )
            )
         );
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("fishing_loot"), Items.FISHING_ROD, false, of(Items.FISHING_ROD), List.of(Pattern.compile("^.*:gameplay/fishing.*$"))
            )
         );
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("archaeology_loot"),
               Items.DECORATED_POT,
               false,
               of(Items.BRUSH, Items.SUSPICIOUS_SAND, Items.SUSPICIOUS_GRAVEL),
               List.of(Pattern.compile("^.*:archaeology/.*$"))
            )
         );
      this.gameplayCategories
         .add(new GameplayLootCategory(Utils.modLoc("hero_loot"), Items.EMERALD, false, of(), List.of(Pattern.compile("^.*:gameplay/hero_of_the_village/.*$"))));
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("cat_morning_gift"),
               Items.PHANTOM_MEMBRANE,
               false,
               of(Items.CAT_SPAWN_EGG),
               List.of(Pattern.compile("^.*:gameplay/cat_morning_gift.*$"))
            )
         );
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("piglin_bartering"),
               Items.PIGLIN_HEAD,
               false,
               of(Items.PIGLIN_SPAWN_EGG, Items.GOLD_INGOT),
               List.of(Pattern.compile("^.*:gameplay/piglin_bartering.*$"))
            )
         );
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("sniffer_digging"),
               Items.SNIFFER_EGG,
               false,
               of(Items.SNIFFER_SPAWN_EGG),
               List.of(Pattern.compile("^.*:gameplay/sniffer_digging.*$"))
            )
         );
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("panda_sneeze"),
               Items.BAMBOO,
               false,
               of(Items.PANDA_SPAWN_EGG),
               Collections.singletonList(Pattern.compile("^.*:gameplay/panda_sneeze.*$"))
            )
         );
      this.gameplayCategories
         .add(
            new GameplayLootCategory(
               Utils.modLoc("shearing"), Items.SHEARS, false, of(Items.SHEARS), Collections.singletonList(Pattern.compile("^.*:shearing/.*$"))
            )
         );
      this.gameplayCategories
         .add(new GameplayLootCategory(Utils.modLoc("gameplay_loot"), Items.COMPASS, false, of(), Collections.singletonList(Pattern.compile(".*"))));
      this.tradeCategories = new ArrayList<>();
      this.tradeCategories
         .add(new TradeLootCategory(Utils.modLoc("trade_loot"), Items.EMERALD_BLOCK, false, of(), Collections.singletonList(Pattern.compile(".*"))));
      this.disabledEntities = new ArrayList<>();
   }

   @NotNull
   @Unmodifiable
   private static List<Ingredient> of(Item... items) {
      return Arrays.stream(items).map(xva$0 -> Ingredient.of(new ItemLike[]{xva$0})).toList();
   }
}
