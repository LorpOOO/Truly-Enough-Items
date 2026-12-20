package dev.lorp.tei.plugin.data;

import com.google.gson.JsonArray;
import dev.lorp.tei.loot.LootData;
import dev.lorp.tei.loot.LootInfo;
import dev.lorp.tei.plugin.structure.StructurePlugin;
import dev.lorp.tei.structure.StructureData;
import dev.lorp.tei.structure.StructureInfo;
import dev.lorp.tei.worldgen.OreData;
import dev.lorp.tei.worldgen.OreInfo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;

final class WorldEntries {
   private WorldEntries() {
   }

   static List<Map<String, String>> structures() {
      Map<ResourceLocation, LootInfo> tables = new HashMap<>();
      for (LootInfo info : LootData.tables()) {
         tables.put(info.table(), info);
      }

      List<Map<String, String>> out = new ArrayList<>();
      for (StructureInfo s : StructureData.structures()) {
         try {
            out.add(structure(s, tables));
         } catch (Throwable ignored) {
         }
      }

      return out;
   }

   private static Map<String, String> structure(StructureInfo s, Map<ResourceLocation, LootInfo> tables) {
      Map<String, String> e = new LinkedHashMap<>();
      String id = s.id().toString();
      e.put("key", id);
      e.put("structure", id);
      e.put("name", StructurePlugin.name(s.id()).getString());
      e.put("icon", BuiltInRegistries.ITEM.getKey(StructurePlugin.icon(s.id())).toString());
      e.put("namespace", s.id().getNamespace());
      e.put("type", s.type().toString());
      e.put("step", s.step());
      e.put("terrain", s.terrain());
      e.put("templates", String.valueOf(s.templates()));
      e.put("biomes", ids(s.biomes()));
      e.put("biome_count", String.valueOf(s.biomes().size()));
      e.put("dimensions", ids(s.dimensions()));
      e.put("dimension_count", String.valueOf(s.dimensions().size()));
      e.put("dimension_names", StructurePlugin.dimensions(s).getString());
      e.put("placement", StructurePlugin.placementLine(s).getString());
      StructureInfo.SetInfo set = s.sets().isEmpty() ? null : s.sets().getFirst();
      e.put("structure_set", set == null ? "" : set.set().toString());
      e.put("placement_type", set == null ? "" : set.placement().toString());
      e.put("spacing", set == null ? "0" : String.valueOf(set.a()));
      e.put("separation", set == null ? "0" : String.valueOf(set.b()));
      e.put("rings", set == null ? "0" : String.valueOf(set.c()));
      e.put("spread", set == null ? "" : set.spread());
      e.put("frequency", set == null ? "0" : String.valueOf(set.frequency()));
      e.put("set_weight", set == null ? "0" : String.valueOf(set.weight()));
      e.put("set_total", set == null ? "0" : String.valueOf(set.total()));
      e.put("loot_tables", ids(s.loot()));
      e.put("loot_table_count", String.valueOf(s.loot().size()));
      Set<Item> loot = new LinkedHashSet<>();
      for (ResourceLocation t : s.loot()) {
         LootInfo info = tables.get(t);
         if (info != null) {
            for (LootInfo.Drop d : info.drops()) {
               for (ItemStack st : d.stacks()) {
                  if (!st.isEmpty()) {
                     loot.add(st.getItem());
                  }
               }
            }
         }
      }

      e.put("loot", items(loot));
      e.put("loot_count", String.valueOf(loot.size()));
      Set<Item> eggs = new LinkedHashSet<>();
      List<String> mobNames = new ArrayList<>();
      for (ResourceLocation ent : s.entities()) {
         EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ent);
         SpawnEggItem egg = SpawnEggItem.byId(type);
         if (egg != null) {
            eggs.add(egg);
         }

         mobNames.add(type.getDescription().getString());
      }

      e.put("entities", ids(s.entities()));
      e.put("entity_count", String.valueOf(s.entities().size()));
      e.put("mobs", items(eggs));
      e.put("mob_count", String.valueOf(eggs.size()));
      e.put("mob_names", String.join(", ", mobNames));
      return e;
   }

   static List<Map<String, String>> biomes(RegistryAccess access) {
      Set<ResourceLocation> all = new TreeSet<>();
      try {
         all.addAll(access.registryOrThrow(Registries.BIOME).keySet());
      } catch (Throwable ignored) {
      }

      Map<ResourceLocation, List<StructureInfo>> structures = new HashMap<>();
      for (StructureInfo s : StructureData.structures()) {
         for (ResourceLocation b : s.biomes()) {
            all.add(b);
            structures.computeIfAbsent(b, k -> new ArrayList<>()).add(s);
         }
      }

      Map<ResourceLocation, Set<Item>> ores = new HashMap<>();
      Map<ResourceLocation, Set<ResourceLocation>> features = new HashMap<>();
      Map<ResourceLocation, Set<ResourceLocation>> dims = new HashMap<>();
      for (OreInfo o : OreData.features()) {
         Set<Item> made = new LinkedHashSet<>();
         for (OreInfo.Target t : o.targets()) {
            Block block = BuiltInRegistries.BLOCK.get(t.ore());
            if (block.asItem() != Items.AIR) {
               made.add(block.asItem());
            }
         }

         for (ResourceLocation b : o.biomes()) {
            all.add(b);
            ores.computeIfAbsent(b, k -> new LinkedHashSet<>()).addAll(made);
            features.computeIfAbsent(b, k -> new LinkedHashSet<>()).add(o.feature());
            dims.computeIfAbsent(b, k -> new LinkedHashSet<>()).addAll(o.dimensions());
         }
      }

      for (StructureInfo s : StructureData.structures()) {
         for (ResourceLocation b : s.biomes()) {
            dims.computeIfAbsent(b, k -> new LinkedHashSet<>()).addAll(s.dimensions());
         }
      }

      List<Map<String, String>> out = new ArrayList<>();
      for (ResourceLocation b : all) {
         Map<String, String> e = new LinkedHashMap<>();
         e.put("key", b.toString());
         e.put("biome", b.toString());
         e.put("namespace", b.getNamespace());
         e.put("name", Component.translatableWithFallback("biome." + b.getNamespace() + "." + b.getPath(), StructurePlugin.prettyLast(b)).getString());
         List<StructureInfo> here = structures.getOrDefault(b, List.of());
         List<ResourceLocation> ids = new ArrayList<>();
         Set<Item> icons = new LinkedHashSet<>();
         List<String> names = new ArrayList<>();
         for (StructureInfo s : here) {
            ids.add(s.id());
            icons.add(StructurePlugin.icon(s.id()));
            names.add(StructurePlugin.name(s.id()).getString());
         }

         e.put("structures", ids(ids));
         e.put("structure_icons", items(icons));
         e.put("structure_names", String.join(", ", names));
         e.put("structure_count", String.valueOf(ids.size()));
         Set<Item> o = ores.getOrDefault(b, Set.of());
         e.put("ores", items(o));
         e.put("ore_count", String.valueOf(o.size()));
         e.put("ore_features", ids(new ArrayList<>(features.getOrDefault(b, Set.of()))));
         List<ResourceLocation> d = new ArrayList<>(dims.getOrDefault(b, Set.of()));
         e.put("dimensions", ids(d));
         e.put("dimension_count", String.valueOf(d.size()));
         out.add(e);
      }

      return out;
   }

   private static String ids(List<ResourceLocation> ids) {
      JsonArray arr = new JsonArray();
      for (ResourceLocation id : ids) {
         arr.add(id.toString());
      }

      return arr.toString();
   }

   private static String items(Set<Item> items) {
      JsonArray arr = new JsonArray();
      for (Item i : items) {
         if (i != Items.AIR) {
            arr.add(BuiltInRegistries.ITEM.getKey(i).toString());
         }
      }

      return arr.toString();
   }
}
