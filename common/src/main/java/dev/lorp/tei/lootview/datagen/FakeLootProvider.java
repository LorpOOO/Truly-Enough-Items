package dev.lorp.tei.lootview.datagen;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.advancements.critereon.EntityTypePredicate;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.data.PackOutput.PathProvider;
import net.minecraft.data.PackOutput.Target;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootContext.EntityTarget;
import net.minecraft.world.level.storage.loot.LootTable.Builder;
import net.minecraft.world.level.storage.loot.entries.AlternativesEntry;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemDamageFunction;
import net.minecraft.world.level.storage.loot.functions.SetPotionFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithEnchantedBonusCondition;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import org.jetbrains.annotations.NotNull;

public class FakeLootProvider implements DataProvider {
   private final PathProvider pathProvider;
   private final CompletableFuture<Provider> registryLookup;

   public FakeLootProvider(PackOutput output, CompletableFuture<Provider> registryLookup) {
      this.pathProvider = output.createPathProvider(Target.DATA_PACK, "fake_loot");
      this.registryLookup = registryLookup;
   }

   @NotNull
   public CompletableFuture<?> run(CachedOutput cachedOutput) {
      return this.registryLookup
         .thenCompose(
            provider -> {
               Map<ResourceLocation, Builder> tables = this.collectLootTables(provider);
               List<CompletableFuture<?>> futures = new ArrayList<>();
               RegistryOps<JsonElement> registryOps = provider.createSerializationContext(JsonOps.INSTANCE);
               tables.forEach(
                  (location, builder) -> {
                     Path path = this.pathProvider.json(location);
                     futures.add(
                        DataProvider.saveStable(
                           cachedOutput, (JsonElement)LootDataType.TABLE.codec().encodeStart(registryOps, builder.build()).getOrThrow(), path
                        )
                     );
                  }
               );
               return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
            }
         );
   }

   @NotNull
   public String getName() {
      return "Fake Loot Tables";
   }

   @NotNull
   private Map<ResourceLocation, Builder> collectLootTables(Provider provider) {
      Map<ResourceLocation, Builder> map = new HashMap<>();
      registerLoot(
         map,
         "entities/fox",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedAlwaysDropItem(Items.EMERALD),
                           addEquippedAlwaysDropItem(Items.RABBIT_FOOT),
                           addEquippedAlwaysDropItem(Items.RABBIT_HIDE),
                           addEquippedAlwaysDropItem(Items.EGG),
                           addEquippedAlwaysDropItem(Items.WHEAT),
                           addEquippedAlwaysDropItem(Items.LEATHER),
                           addEquippedAlwaysDropItem(Items.FEATHER)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/wandering_trader",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedItem(provider, Items.MILK_BUCKET, EquipmentSlot.MAINHAND),
                           addEquippedItem(provider, Items.POTION, EquipmentSlot.MAINHAND).apply(SetPotionFunction.setPotion(Potions.INVISIBILITY))
                        }
                     )
                  )
            )
      );
      registerLoot(map, "entities/creeper", LootTable.lootTable().withPool(LootPool.lootPool().add(addChargedCreeperDropItem(Items.CREEPER_HEAD))));
      registerLoot(
         map,
         "entities/piglin",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addChargedCreeperDropItem(Items.PIGLIN_HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_SWORD, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CROSSBOW, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_BOOTS, EquipmentSlot.FEET)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/zombified_piglin",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_SWORD, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_AXE, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CROSSBOW, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.WARPED_FUNGUS_ON_A_STICK, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_BOOTS, EquipmentSlot.FEET)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/drowned",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedEnchantedAndDamagedItem(provider, Items.TRIDENT, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.FISHING_ROD, EquipmentSlot.MAINHAND),
                           addEquippedAlwaysDropItem(Items.NAUTILUS_SHELL)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/pillager",
         LootTable.lootTable().withPool(LootPool.lootPool().add(addEquippedEnchantedAndDamagedItem(provider, Items.CROSSBOW, EquipmentSlot.MAINHAND)))
      );
      registerLoot(
         map,
         "entities/skeleton",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addChargedCreeperDropItem(Items.SKELETON_SKULL),
                           addEquippedEnchantedAndDamagedItem(provider, Items.BOW, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_BOOTS, EquipmentSlot.FEET)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/bogged",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedEnchantedAndDamagedItem(provider, Items.BOW, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_BOOTS, EquipmentSlot.FEET)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/stray",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedEnchantedAndDamagedItem(provider, Items.BOW, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_BOOTS, EquipmentSlot.FEET)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/vindicator",
         LootTable.lootTable().withPool(LootPool.lootPool().add(addEquippedEnchantedAndDamagedItem(provider, Items.IRON_AXE, EquipmentSlot.MAINHAND)))
      );
      registerLoot(
         map,
         "entities/witch",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedItem(provider, Items.POTION, EquipmentSlot.MAINHAND).apply(SetPotionFunction.setPotion(Potions.HEALING)),
                           addEquippedItem(provider, Items.POTION, EquipmentSlot.MAINHAND).apply(SetPotionFunction.setPotion(Potions.FIRE_RESISTANCE)),
                           addEquippedItem(provider, Items.POTION, EquipmentSlot.MAINHAND).apply(SetPotionFunction.setPotion(Potions.SWIFTNESS)),
                           addEquippedItem(provider, Items.POTION, EquipmentSlot.MAINHAND).apply(SetPotionFunction.setPotion(Potions.WATER_BREATHING))
                        }
                     )
                  )
            )
      );
      registerLoot(map, "entities/wither", LootTable.lootTable().withPool(LootPool.lootPool().add(LootItem.lootTableItem(Items.NETHER_STAR))));
      registerLoot(
         map,
         "entities/wither_skeleton",
         LootTable.lootTable().withPool(LootPool.lootPool().add(addEquippedEnchantedAndDamagedItem(provider, Items.STONE_SWORD, EquipmentSlot.MAINHAND)))
      );
      registerLoot(
         map,
         "entities/zombie",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addChargedCreeperDropItem(Items.ZOMBIE_HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_SHOVEL, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_SWORD, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_BOOTS, EquipmentSlot.FEET)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/zombie_villager",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_SHOVEL, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_SWORD, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_BOOTS, EquipmentSlot.FEET)
                        }
                     )
                  )
            )
      );
      registerLoot(
         map,
         "entities/husk",
         LootTable.lootTable()
            .withPool(
               LootPool.lootPool()
                  .add(
                     AlternativesEntry.alternatives(
                        new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer.Builder[]{
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_SHOVEL, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_SWORD, EquipmentSlot.MAINHAND),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.LEATHER_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.GOLDEN_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.CHAINMAIL_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.IRON_BOOTS, EquipmentSlot.FEET),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_HELMET, EquipmentSlot.HEAD),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_CHESTPLATE, EquipmentSlot.CHEST),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_LEGGINGS, EquipmentSlot.LEGS),
                           addEquippedEnchantedAndDamagedItem(provider, Items.DIAMOND_BOOTS, EquipmentSlot.FEET)
                        }
                     )
                  )
            )
      );
      return map;
   }

   private static void registerLoot(Map<ResourceLocation, Builder> map, String name, Builder builder) {
      map.put(ResourceLocation.withDefaultNamespace(name), builder);
   }

   @NotNull
   private static net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?> addItem(Provider provider, ItemLike item) {
      return (net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?>)LootItem.lootTableItem(item)
         .when(LootItemRandomChanceWithEnchantedBonusCondition.randomChanceAndLootingBoost(provider, 0.085F, 0.01F));
   }

   @NotNull
   private static net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?> addEquippedAlwaysDropItem(ItemLike item) {
      return (net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?>)LootItem.lootTableItem(item)
         .when(
            LootItemEntityPropertyCondition.hasProperties(
               EntityTarget.THIS,
               net.minecraft.advancements.critereon.EntityPredicate.Builder.entity()
                  .equipment(
                     net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment()
                        .mainhand(net.minecraft.advancements.critereon.ItemPredicate.Builder.item().of(new ItemLike[]{item}))
                        .build()
                  )
            )
         );
   }

   @NotNull
   private static net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?> addEquippedItem(
      Provider provider, ItemLike item, EquipmentSlot slot
   ) {
      net.minecraft.advancements.critereon.ItemPredicate.Builder predicate = net.minecraft.advancements.critereon.ItemPredicate.Builder.item()
         .of(new ItemLike[]{item});

      return (net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?>)addItem(provider, item)
         .when(
            LootItemEntityPropertyCondition.hasProperties(
               EntityTarget.THIS, net.minecraft.advancements.critereon.EntityPredicate.Builder.entity().equipment(switch (slot) {
                  case MAINHAND -> net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment().mainhand(predicate).build();
                  case OFFHAND -> net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment().offhand(predicate).build();
                  case FEET -> net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment().feet(predicate).build();
                  case LEGS -> net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment().legs(predicate).build();
                  case CHEST -> net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment().chest(predicate).build();
                  case HEAD -> net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment().head(predicate).build();
                  case BODY -> net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment().body(predicate).build();
                  default -> throw new MatchException(null, null);
               })
            )
         );
   }

   @NotNull
   private static net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?> addEquippedEnchantedAndDamagedItem(
      Provider provider, ItemLike item, EquipmentSlot slot
   ) {
      float enchantChance = slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND ? 0.5F : 0.25F;
      return addEquippedItem(provider, item, slot)
         .apply(EnchantRandomlyFunction.randomEnchantment().when(LootItemRandomChanceCondition.randomChance(enchantChance)))
         .apply(SetItemDamageFunction.setDamage(UniformGenerator.between(0.0F, 1.0F)));
   }

   @NotNull
   private static net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?> addChargedCreeperDropItem(ItemLike item) {
      CompoundTag powered = new CompoundTag();
      powered.putBoolean("powered", true);
      return (net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?>)LootItem.lootTableItem(item)
         .when(
            LootItemEntityPropertyCondition.hasProperties(
               EntityTarget.ATTACKER,
               net.minecraft.advancements.critereon.EntityPredicate.Builder.entity()
                  .entityType(EntityTypePredicate.of(EntityType.CREEPER))
                  .nbt(new NbtPredicate(powered))
            )
         );
   }
}
