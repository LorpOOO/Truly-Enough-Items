package dev.lorp.tei.structure;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.lorp.tei.TrulyEnoughItems;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.minecraft.world.level.levelgen.structure.StructureSet.StructureSelectionEntry;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

public final class StructureAnalyzer {
   private static final int MAX_TEMPLATES_PER_STRUCTURE = 800;
   private static final int MAX_TEMPLATES_TOTAL = 12000;
   private static final int MAX_NBT_DEPTH = 10;
   private static final FileToIdConverter TEMPLATES = new FileToIdConverter("structure", ".nbt");
   private static final Map<String, List<String>> CODE_LOOT = Map.ofEntries(
      Map.entry("desert_pyramid", List.of("chests/desert_pyramid", "archaeology/desert_pyramid")),
      Map.entry("jungle_temple", List.of("chests/jungle_temple", "chests/jungle_temple_dispenser")),
      Map.entry("igloo", List.of("chests/igloo_chest")),
      Map.entry("mineshaft", List.of("chests/abandoned_mineshaft")),
      Map.entry("fortress", List.of("chests/nether_bridge")),
      Map.entry("stronghold", List.of("chests/stronghold_corridor", "chests/stronghold_crossing", "chests/stronghold_library")),
      Map.entry("woodland_mansion", List.of("chests/woodland_mansion")),
      Map.entry("shipwreck", List.of("chests/shipwreck_map", "chests/shipwreck_supply", "chests/shipwreck_treasure")),
      Map.entry(
         "ocean_ruin", List.of("chests/underwater_ruin_big", "chests/underwater_ruin_small", "archaeology/ocean_ruin_warm", "archaeology/ocean_ruin_cold")
      ),
      Map.entry("buried_treasure", List.of("chests/buried_treasure")),
      Map.entry("end_city", List.of("chests/end_city_treasure")),
      Map.entry("ruined_portal", List.of("chests/ruined_portal"))
   );
   private static final Map<String, List<String>> CODE_MOBS = Map.ofEntries(
      Map.entry("mineshaft", List.of("cave_spider")),
      Map.entry("fortress", List.of("blaze")),
      Map.entry("stronghold", List.of("silverfish")),
      Map.entry("woodland_mansion", List.of("evoker", "vindicator", "allay")),
      Map.entry("ocean_ruin", List.of("drowned")),
      Map.entry("end_city", List.of("shulker")),
      Map.entry("swamp_hut", List.of("witch", "cat")),
      Map.entry("ocean_monument", List.of("elder_guardian", "guardian"))
   );
   private static final Map<String, String> CODE_TEMPLATES = Map.of(
      "igloo",
      "igloo/",
      "shipwreck",
      "shipwreck/",
      "ocean_ruin",
      "underwater_ruin/",
      "end_city",
      "end_city/",
      "ruined_portal",
      "ruined_portal/",
      "nether_fossil",
      "nether_fossils/",
      "woodland_mansion",
      "woodland_mansion/"
   );

   private StructureAnalyzer() {
   }

   public static StructureAnalyzer.Input capture(MinecraftServer server) {
      Set<ResourceLocation> loot = new HashSet<>(server.reloadableRegistries().getKeys(Registries.LOOT_TABLE));
      Map<ResourceLocation, Set<ResourceLocation>> live = new HashMap<>();

      for (ServerLevel level : server.getAllLevels()) {
         try {
            ResourceLocation dim = level.dimension().location();

            for (Holder<Biome> b : level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
               b.unwrapKey().ifPresent(k -> live.computeIfAbsent(k.location(), x -> new LinkedHashSet<>()).add(dim));
            }
         } catch (Throwable var8) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Could not read biomes of level {}", level.dimension().location(), var8);
         }
      }

      return new StructureAnalyzer.Input(server.registryAccess(), server.getResourceManager(), loot, live);
   }

   public static List<StructureInfo> analyze(StructureAnalyzer.Input in) {
      long start = System.nanoTime();
      RegistryAccess regs = in.registries();
      Registry<Structure> structures = regs.registryOrThrow(Registries.STRUCTURE);
      Registry<StructureTemplatePool> pools = regs.registryOrThrow(Registries.TEMPLATE_POOL);
      Registry<StructureProcessorList> processors = regs.registryOrThrow(Registries.PROCESSOR_LIST);
      RegistryOps<JsonElement> ops = regs.createSerializationContext(JsonOps.INSTANCE);
      StructureAnalyzer.Ctx ctx = new StructureAnalyzer.Ctx(in, pools, processors, ops);
      Map<ResourceLocation, Set<ResourceLocation>> dimsOfBiome = new HashMap<>();
      in.liveDimsOfBiome().forEach((b, d) -> dimsOfBiome.computeIfAbsent(b, x -> new LinkedHashSet<>()).addAll(d));
      regs.registry(Registries.LEVEL_STEM).ifPresent(stems -> {
         for (Entry<ResourceKey<LevelStem>, LevelStem> ex : stems.entrySet()) {
            try {
               for (Holder<Biome> b : ex.getValue().generator().getBiomeSource().possibleBiomes()) {
                  b.unwrapKey().ifPresent(k -> dimsOfBiome.computeIfAbsent(k.location(), x -> new LinkedHashSet<>()).add(ex.getKey().location()));
               }
            } catch (Throwable var6x) {
               TrulyEnoughItems.LOGGER.debug("[TEI] Could not read biomes of dimension {}", ex.getKey().location(), var6x);
            }
         }
      });
      Map<ResourceLocation, Set<ResourceLocation>> presetDims = new HashMap<>();
      regs.registry(Registries.WORLD_PRESET).ifPresent(presets -> {
         for (Entry<ResourceKey<net.minecraft.world.level.levelgen.presets.WorldPreset>, net.minecraft.world.level.levelgen.presets.WorldPreset> ex : presets.entrySet()) {
            try {
               for (Entry<ResourceKey<LevelStem>, LevelStem> st : ex.getValue().createWorldDimensions().dimensions().entrySet()) {
                  for (Holder<Biome> b : st.getValue().generator().getBiomeSource().possibleBiomes()) {
                     b.unwrapKey().ifPresent(k -> presetDims.computeIfAbsent(k.location(), x -> new LinkedHashSet<>()).add(st.getKey().location()));
                  }
               }
            } catch (Throwable var6x) {
               TrulyEnoughItems.LOGGER.debug("[TEI] Could not read biomes of world preset {}", ex.getKey().location(), var6x);
            }
         }
      });
      presetDims.forEach((b, d) -> dimsOfBiome.computeIfAbsent(b, x -> new LinkedHashSet<>(d)));
      Map<ResourceLocation, List<StructureInfo.SetInfo>> setsOf = new HashMap<>();
      regs.registry(Registries.STRUCTURE_SET)
         .ifPresent(
            sets -> {
               for (Entry<ResourceKey<StructureSet>, StructureSet> ex : sets.entrySet()) {
                  try {
                     StructureSet set = ex.getValue();
                     int total = 0;

                     for (StructureSelectionEntry s : set.structures()) {
                        total += s.weight();
                     }

                     StructurePlacement p = set.placement();
                     ResourceLocation type = BuiltInRegistries.STRUCTURE_PLACEMENT.getKey(p.type());
                     int a = 0;
                     int b = 0;
                     int c = 0;
                     String spread = "";
                     if (p instanceof RandomSpreadStructurePlacement r) {
                        a = r.spacing();
                        b = r.separation();
                        spread = r.spreadType().getSerializedName();
                     } else if (p instanceof ConcentricRingsStructurePlacement r) {
                        a = r.distance();
                        b = r.spread();
                        c = r.count();
                     }

                     float frequency = frequency(ops, p);

                     for (StructureSelectionEntry s : set.structures()) {
                        Optional<ResourceKey<Structure>> key = s.structure().unwrapKey();
                        if (!key.isEmpty()) {
                           setsOf.computeIfAbsent(key.get().location(), x -> new ArrayList<>())
                              .add(
                                 new StructureInfo.SetInfo(
                                    ex.getKey().location(),
                                    type == null ? ResourceLocation.withDefaultNamespace("unknown") : type,
                                    a,
                                    b,
                                    c,
                                    spread,
                                    frequency,
                                    s.weight(),
                                    total
                                 )
                              );
                        }
                     }
                  } catch (Throwable var17) {
                     TrulyEnoughItems.LOGGER.debug("[TEI] Could not read structure set {}", ex.getKey().location(), var17);
                  }
               }
            }
         );
      List<StructureInfo> out = new ArrayList<>();

      for (Entry<ResourceKey<Structure>, Structure> e : structures.entrySet()) {
         ResourceLocation id = e.getKey().location();

         try {
            out.add(analyze(ctx, id, e.getValue(), dimsOfBiome, setsOf.getOrDefault(id, List.of())));
         } catch (Throwable var16) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Could not analyze structure {}", id, var16);
         }
      }

      out.sort((x, y) -> x.id().toString().compareTo(y.id().toString()));
      TrulyEnoughItems.LOGGER
         .info("[TEI] Analyzed {} structures ({} templates) in {} ms", new Object[]{out.size(), ctx.scans.size(), (System.nanoTime() - start) / 1000000L});
      return out;
   }

   private static float frequency(RegistryOps<JsonElement> ops, StructurePlacement p) {
      try {
         JsonElement json = (JsonElement)StructurePlacement.CODEC.encodeStart(ops, p).result().orElse(null);
         if (json != null && json.isJsonObject() && json.getAsJsonObject().has("frequency")) {
            return json.getAsJsonObject().get("frequency").getAsFloat();
         }
      } catch (Throwable var3) {
      }

      return 1.0F;
   }

   private static StructureInfo analyze(
      StructureAnalyzer.Ctx ctx, ResourceLocation id, Structure s, Map<ResourceLocation, Set<ResourceLocation>> dimsOfBiome, List<StructureInfo.SetInfo> sets
   ) {
      ResourceLocation type = BuiltInRegistries.STRUCTURE_TYPE.getKey(s.type());
      if (type == null) {
         type = ResourceLocation.withDefaultNamespace("unknown");
      }

      List<ResourceLocation> biomes = new ArrayList<>();
      Set<ResourceLocation> dims = new LinkedHashSet<>();

      for (Holder<Biome> b : s.biomes()) {
         b.unwrapKey().ifPresent(k -> {
            biomes.add(k.location());
            dims.addAll(dimsOfBiome.getOrDefault(k.location(), Set.of()));
         });
      }

      Set<ResourceLocation> loot = new LinkedHashSet<>();
      Set<ResourceLocation> entities = new LinkedHashSet<>();
      StructureAnalyzer.Walk walk = new StructureAnalyzer.Walk();

      try {
         Structure.DIRECT_CODEC.encodeStart(ctx.ops, s).result().ifPresent(json -> ctx.classify(json, walk, loot));
      } catch (Throwable var17) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Could not encode structure {}", id, var17);
      }

      boolean vanillaType = type.getNamespace().equals("minecraft");
      if (vanillaType) {
         for (String path : CODE_LOOT.getOrDefault(type.getPath(), List.of())) {
            ResourceLocation table = ResourceLocation.withDefaultNamespace(path);
            if (ctx.in.lootTables().contains(table)) {
               loot.add(table);
            }
         }

         for (String pathx : CODE_MOBS.getOrDefault(type.getPath(), List.of())) {
            entities.add(ResourceLocation.withDefaultNamespace(pathx));
         }

         String folder = CODE_TEMPLATES.get(type.getPath());
         if (folder != null) {
            for (ResourceLocation t : ctx.allTemplates()) {
               if (t.getNamespace().equals("minecraft") && t.getPath().startsWith(folder)) {
                  walk.templates.add(t);
               }
            }
         }
      }

      walk.run(ctx, loot, entities);
      if (walk.truncated) {
         TrulyEnoughItems.LOGGER.info("[TEI] Structure {} uses more than {} templates; only the first {} were scanned", id, 800, 800);
      }

      for (StructureSpawnOverride o : s.spawnOverrides().values()) {
         for (SpawnerData d : o.spawns().unwrap()) {
            ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(d.type);
            if (key != null) {
               entities.add(key);
            }
         }
      }

      entities.removeIf(e -> !BuiltInRegistries.ENTITY_TYPE.containsKey(e));
      return new StructureInfo(
         id,
         type,
         s.step().getName(),
         s.terrainAdaptation().getSerializedName(),
         biomes,
         List.copyOf(dims),
         List.copyOf(sets),
         List.copyOf(loot),
         List.copyOf(entities),
         walk.seenTemplates.size()
      );
   }

   private static final class Ctx {
      final StructureAnalyzer.Input in;
      final Registry<StructureTemplatePool> pools;
      final Registry<StructureProcessorList> processors;
      final RegistryOps<JsonElement> ops;
      final Map<ResourceLocation, Optional<JsonElement>> poolJson = new HashMap<>();
      final Map<ResourceLocation, Optional<JsonElement>> processorJson = new HashMap<>();
      final Map<ResourceLocation, Optional<StructureAnalyzer.Scan>> scans = new ConcurrentHashMap<>();
      final Map<ResourceLocation, Boolean> templateExists = new HashMap<>();
      Collection<ResourceLocation> allTemplates;
      boolean capWarned;

      Ctx(StructureAnalyzer.Input in, Registry<StructureTemplatePool> pools, Registry<StructureProcessorList> processors, RegistryOps<JsonElement> ops) {
         this.in = in;
         this.pools = pools;
         this.processors = processors;
         this.ops = ops;
      }

      Collection<ResourceLocation> allTemplates() {
         if (this.allTemplates == null) {
            List<ResourceLocation> list = new ArrayList<>();

            try {
               for (ResourceLocation file : StructureAnalyzer.TEMPLATES.listMatchingResources(this.in.resources()).keySet()) {
                  list.add(StructureAnalyzer.TEMPLATES.fileToId(file));
               }
            } catch (Throwable var4) {
               TrulyEnoughItems.LOGGER.debug("[TEI] Could not list structure templates", var4);
            }

            this.allTemplates = list;
         }

         return this.allTemplates;
      }

      JsonElement poolJson(ResourceLocation id) {
         return this.poolJson.computeIfAbsent(id, k -> {
            StructureTemplatePool pool = (StructureTemplatePool)this.pools.get(k);
            if (pool == null) {
               return Optional.empty();
            } else {
               try {
                  return StructureTemplatePool.DIRECT_CODEC.encodeStart(this.ops, pool).result();
               } catch (Throwable var4) {
                  return Optional.empty();
               }
            }
         }).orElse(null);
      }

      JsonElement processorJson(ResourceLocation id) {
         return this.processorJson.computeIfAbsent(id, k -> {
            StructureProcessorList list = (StructureProcessorList)this.processors.get(k);
            if (list == null) {
               return Optional.empty();
            } else {
               try {
                  return StructureProcessorType.DIRECT_CODEC.encodeStart(this.ops, list).result();
               } catch (Throwable var4) {
                  return Optional.empty();
               }
            }
         }).orElse(null);
      }

      boolean templateExists(ResourceLocation id) {
         return this.templateExists.computeIfAbsent(id, k -> {
            // Structure JSON holds plain words too (heightmaps such as WORLD_SURFACE_WG). Some packs let such words parse as
            // ids; asking the resource manager for them only logs an "Invalid path" error, so skip anything that can't be a file.
            if (!plainPath(k.getPath())) {
               return false;
            }

            try {
               return this.in.resources().getResource(StructureAnalyzer.TEMPLATES.idToFile(k)).isPresent();
            } catch (Throwable var3) {
               return false;
            }
         });
      }

      private static boolean plainPath(String path) {
         if (path.isEmpty()) {
            return false;
         }

         for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.' || c == '/')) {
               return false;
            }
         }

         return true;
      }

      void classify(JsonElement json, StructureAnalyzer.Walk walk, Set<ResourceLocation> loot) {
         if (json != null && !json.isJsonNull()) {
            if (json.isJsonArray()) {
               for (JsonElement e : (JsonArray)json) {
                  this.classify(e, walk, loot);
               }
            } else if (json.isJsonObject()) {
               for (Entry<String, JsonElement> e : ((JsonObject)json).entrySet()) {
                  this.classify(e.getValue(), walk, loot);
               }
            } else if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
               String s = json.getAsString();
               if (s.isEmpty() || s.startsWith("#") || s.length() > 256) {
                  return;
               }

               ResourceLocation rl = ResourceLocation.tryParse(s);
               if (rl == null) {
                  return;
               }

               if (this.in.lootTables().contains(rl)) {
                  loot.add(rl);
               }

               if (this.pools.containsKey(rl)) {
                  walk.pools.add(rl);
               }

               if (this.processors.containsKey(rl)) {
                  walk.processors.add(rl);
               }

               if (this.templateExists(rl)) {
                  walk.templates.add(rl);
               }
            }
         }
      }

      StructureAnalyzer.Scan scan(ResourceLocation id) {
         Optional<StructureAnalyzer.Scan> cached = this.scans.get(id);
         if (cached != null) {
            return cached.orElse(null);
         } else if (this.scans.size() >= 12000) {
            if (!this.capWarned) {
               this.capWarned = true;
               TrulyEnoughItems.LOGGER.warn("[TEI] Structure analysis reached its limit of {} templates; the remaining templates are not scanned", 12000);
            }

            return null;
         } else {
            StructureAnalyzer.Scan result = null;

            try {
               Optional<Resource> res = this.in.resources().getResource(StructureAnalyzer.TEMPLATES.idToFile(id));
               if (res.isPresent()) {
                  CompoundTag tag;
                  try (InputStream stream = res.get().open()) {
                     tag = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
                  }

                  StructureAnalyzer.Scan s = new StructureAnalyzer.Scan(new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>());
                  ListTag blocks = tag.getList("blocks", 10);

                  for (int i = 0; i < blocks.size(); i++) {
                     CompoundTag block = blocks.getCompound(i);
                     if (block.contains("nbt", 10)) {
                        this.scanNbt(block.getCompound("nbt"), "", s, 0);
                     }
                  }

                  ListTag ents = tag.getList("entities", 10);

                  for (int ix = 0; ix < ents.size(); ix++) {
                     CompoundTag ent = ents.getCompound(ix);
                     if (ent.contains("nbt", 10)) {
                        this.scanNbt(ent.getCompound("nbt"), "entity", s, 0);
                     }
                  }

                  result = s;
               }
            } catch (Throwable var13) {
               TrulyEnoughItems.LOGGER.debug("[TEI] Could not read structure template {}", id, var13);
            }

            this.scans.put(id, Optional.ofNullable(result));
            return result;
         }
      }

      private void scanNbt(Tag tag, String key, StructureAnalyzer.Scan s, int depth) {
         if (depth <= 10) {
            if (tag instanceof StringTag str) {
               String v = str.getAsString();
               if (v.isEmpty() || v.length() > 256 || v.indexOf(32) >= 0) {
                  return;
               }

               ResourceLocation rl = ResourceLocation.tryParse(v);
               if (rl == null) {
                  return;
               }

               if (this.in.lootTables().contains(rl)) {
                  s.loot.add(rl);
               } else if ("pool".equals(key) && this.pools.containsKey(rl)) {
                  s.pools.add(rl);
               }
            } else if (tag instanceof CompoundTag c) {
               if ("entity".equals(key) && c.contains("id", 8)) {
                  ResourceLocation rlx = ResourceLocation.tryParse(c.getString("id"));
                  if (rlx != null) {
                     s.entities.add(rlx);
                  }
               }

               for (String k : c.getAllKeys()) {
                  Tag child = c.get(k);
                  this.scanNbt(child, "Passengers".equals(k) ? "entity" : k, s, depth + 1);
               }
            } else if (tag instanceof ListTag) {
               for (Tag child : (ListTag)tag) {
                  this.scanNbt(child, key, s, depth + 1);
               }
            }
         }
      }
   }

   public static record Input(
      RegistryAccess registries, ResourceManager resources, Set<ResourceLocation> lootTables, Map<ResourceLocation, Set<ResourceLocation>> liveDimsOfBiome
   ) {
   }

   private static record Scan(Set<ResourceLocation> loot, Set<ResourceLocation> entities, Set<ResourceLocation> pools) {
   }

   private static final class Walk {
      final ArrayDeque<ResourceLocation> pools = new ArrayDeque<>();
      final ArrayDeque<ResourceLocation> processors = new ArrayDeque<>();
      final ArrayDeque<ResourceLocation> templates = new ArrayDeque<>();
      final Set<ResourceLocation> seenPools = new HashSet<>();
      final Set<ResourceLocation> seenProcessors = new HashSet<>();
      final Set<ResourceLocation> seenTemplates = new HashSet<>();
      boolean truncated;

      void run(StructureAnalyzer.Ctx ctx, Set<ResourceLocation> loot, Set<ResourceLocation> entities) {
         while (!this.pools.isEmpty() || !this.processors.isEmpty() || !this.templates.isEmpty()) {
            if (!this.pools.isEmpty()) {
               ResourceLocation p = this.pools.poll();
               if (this.seenPools.add(p)) {
                  JsonElement json = ctx.poolJson(p);
                  if (json != null) {
                     ctx.classify(json, this, loot);
                  }
               }
            } else if (!this.processors.isEmpty()) {
               ResourceLocation p = this.processors.poll();
               if (this.seenProcessors.add(p)) {
                  JsonElement json = ctx.processorJson(p);
                  if (json != null) {
                     ctx.classify(json, this, loot);
                  }
               }
            } else {
               ResourceLocation t = this.templates.poll();
               if (this.seenTemplates.size() >= 800 && !this.seenTemplates.contains(t)) {
                  this.truncated = true;
               } else if (this.seenTemplates.add(t)) {
                  StructureAnalyzer.Scan scan = ctx.scan(t);
                  if (scan != null) {
                     loot.addAll(scan.loot);
                     entities.addAll(scan.entities);
                     this.pools.addAll(scan.pools);
                  }
               }
            }
         }
      }
   }
}
