package dev.lorp.tei.lootview.plugin.server;

import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.plugin.common.NodeUtils;
import dev.lorp.tei.lootview.plugin.common.nodes.GroupNode;
import dev.lorp.tei.lootview.plugin.common.nodes.MissingNode;
import dev.lorp.tei.lootview.plugin.glm.GlobalLootModifierUtils;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class UnknownEntries {
   private static volatile WeakReference<UnknownEntries.Ops> lastOps = new WeakReference<>(null);

   private UnknownEntries() {
   }

   private static RegistryOps<JsonElement> ops(HolderLookup.Provider provider) {
      UnknownEntries.Ops known = lastOps.get();
      if (known == null || known.provider != provider) {
         known = new UnknownEntries.Ops(provider, RegistryOps.create(JsonOps.INSTANCE, provider));
         lastOps = new WeakReference<>(known);
      }

      return known.ops;
   }

   private record Ops(HolderLookup.Provider provider, RegistryOps<JsonElement> ops) {
   }

   public static IDataNode node(
      IServerUtils utils, LootPoolEntryContainer entry, float rawChance, int sumWeight, List<LootItemFunction> functions, List<LootItemCondition> conditions
   ) {
      if (entry instanceof LootPoolSingletonContainer single) {
         try {
            RegistryOps<JsonElement> ops = ops(utils.lookupProvider());
            MapCodec<LootPoolEntryContainer> codec = (MapCodec<LootPoolEntryContainer>)entry.getType().codec();
            JsonElement json = codec.codec().encodeStart(ops, entry).getPartialOrThrow();
            List<ResourceLocation> tables = GlobalLootModifierUtils.tablesIn(utils, json, Set.of());
            List<IDataNode> found = new ArrayList<>();
            if (!tables.isEmpty()) {
               float chance = NodeUtils.getChance(single, rawChance, sumWeight) / tables.size();
               for (ResourceLocation table : tables) {
                  found.add(
                     NodeUtils.getReferenceNode(
                        utils,
                        table,
                        chance,
                        NodeUtils.getAllFunctions(single, functions),
                        NodeUtils.getAllConditions(single, conditions),
                        EntryTooltipUtils.getGroupTooltip().build()
                     )
                  );
               }
            } else {
               List<Item> items = GlobalLootModifierUtils.itemsIn(json);
               for (Item item : items) {
                  found.add(
                     NodeUtils.getItemNode(
                        utils,
                        single,
                        f -> Either.left(TooltipUtils.getItemStack(utils, item.getDefaultInstance(), f)),
                        rawChance / items.size(),
                        sumWeight,
                        functions,
                        conditions
                     )
                  );
               }
            }

            if (found.size() == 1) {
               return found.getFirst();
            } else if (!found.isEmpty()) {
               return new GroupNode(found, EntryTooltipUtils.getGroupTooltip().build());
            }
         } catch (Throwable ignored) {
         }
      }

      return new MissingNode(MissingTooltipUtils.getMissingEntryTooltip(utils, entry).build());
   }
}
