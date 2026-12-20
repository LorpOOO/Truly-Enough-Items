package dev.lorp.tei.lootview.plugin.server;

import dev.lorp.tei.lootview.api.IServerUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.CompositeEntryBase;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.entries.TagEntry;
import net.minecraft.world.level.storage.loot.functions.SetItemFunction;
import net.minecraft.world.level.storage.loot.functions.SmeltItemFunction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;
import oshi.util.tuples.Pair;

public class ItemCollectorUtils {
   // Loot tables currently being collected on this thread; a table that (indirectly) references itself is skipped
   // instead of recursing until StackOverflowError.
   private static final ThreadLocal<java.util.Set<LootTable>> COLLECTING = ThreadLocal.withInitial(
      () -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>())
   );

   @NotNull
   public static List<Item> collectLootTable(IServerUtils utils, LootTable lootTable) {
      List<Item> result = new LinkedList<>();

      for (LootPool pool : lootTable.pools) {
         result.addAll(collectLootPool(utils, pool));
      }

      result.addAll(lootTable.functions.stream().map(f -> utils.collectItems(utils, List.copyOf(result), f)).flatMap(Collection::stream).toList());
      return result;
   }

   @NotNull
   public static List<Item> collectLootPool(IServerUtils utils, LootPool pool) {
      List<Item> result = new LinkedList<>();

      for (LootPoolEntryContainer entry : pool.entries) {
         result.addAll(utils.collectItems(utils, entry));
      }

      result.addAll(pool.functions.stream().map(f -> utils.collectItems(utils, List.copyOf(result), f)).flatMap(Collection::stream).toList());
      return result;
   }

   @NotNull
   public static List<Item> collectItems(IServerUtils utils, LootItem entry) {
      LinkedList<Item> result = new LinkedList<>(List.of((Item)entry.item.value()));
      result.addAll(entry.functions.stream().map(f -> utils.collectItems(utils, List.copyOf(result), f)).flatMap(Collection::stream).toList());
      return result;
   }

   @NotNull
   public static List<Item> collectTags(IServerUtils utils, TagEntry entry) {
      LinkedList<Item> result = new LinkedList<>(
         BuiltInRegistries.ITEM.getTag(entry.tag).map(tag -> tag.stream().map(Holder::value).toList()).orElse(List.of())
      );
      result.addAll(entry.functions.stream().map(f -> utils.collectItems(utils, List.copyOf(result), f)).flatMap(Collection::stream).toList());
      return result;
   }

   @NotNull
   public static List<Item> collectComposite(IServerUtils utils, CompositeEntryBase entry) {
      List<Item> result = new LinkedList<>();

      for (LootPoolEntryContainer child : entry.children) {
         result.addAll(utils.collectItems(utils, child));
      }

      return result;
   }

   @NotNull
   @Unmodifiable
   public static List<Item> collectSingleton(IServerUtils utils, LootPoolSingletonContainer entry) {
      return entry.functions.stream().map(f -> utils.collectItems(utils, List.of(), f)).flatMap(Collection::stream).toList();
   }

   @NotNull
   public static List<Item> collectReference(IServerUtils utils, NestedLootTable entry) {
      List<Item> result = new LinkedList<>();
      LootTable lootTable = utils.getLootTable(entry.contents.mapLeft(ResourceKey::location));
      if (lootTable != null) {
         java.util.Set<LootTable> collecting = COLLECTING.get();
         if (!collecting.add(lootTable)) {
            return result;
         }

         try {
            result.addAll(collectLootTable(utils, lootTable));
         } finally {
            collecting.remove(lootTable);
         }

         result.addAll(entry.functions.stream().map(f -> utils.collectItems(utils, List.copyOf(result), f)).flatMap(Collection::stream).toList());
      }

      return result;
   }

   @NotNull
   @Unmodifiable
   public static List<Item> collectFurnaceSmelt(IServerUtils utils, List<Item> items, SmeltItemFunction ignoredFunction) {
      return items.stream()
         .map(
            i -> utils.getServerLevel()
                  .getRecipeManager()
                  .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(i.getDefaultInstance()), utils.getServerLevel())
                  .map(l -> List.of(((SmeltingRecipe)l.value()).getResultItem(utils.getServerLevel().registryAccess()).getItem()))
                  .orElse(List.of())
         )
         .flatMap(Collection::stream)
         .toList();
   }

   @NotNull
   @Unmodifiable
   public static List<Item> collectSetItem(IServerUtils ignoredUtils, List<Item> ignoredItems, SetItemFunction function) {
      return List.of((Item)function.item.value());
   }

   @NotNull
   public static Pair<List<Item>, List<Item>> collectTradeItems(IServerUtils utils, Int2ObjectMap<ItemListing[]> itemLists) {
      List<Item> inputs = new ArrayList<>();
      List<Item> outputs = new ArrayList<>();
      ObjectIterator var4 = itemLists.values().iterator();

      while (var4.hasNext()) {
         ItemListing[] itemListings = (ItemListing[])var4.next();

         for (ItemListing itemListing : itemListings) {
            Pair<List<Item>, List<Item>> pair = utils.collectItems(utils, itemListing);
            inputs.addAll((Collection<? extends Item>)pair.getA());
            outputs.addAll((Collection<? extends Item>)pair.getB());
         }
      }

      return new Pair(inputs, outputs);
   }
}
