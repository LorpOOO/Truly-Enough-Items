package dev.lorp.tei.worldgen;

import dev.lorp.tei.TrulyEnoughItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Map.Entry;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedEntry.Wrapper;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GeodeBlockSettings;
import net.minecraft.world.level.levelgen.GeodeLayerSettings;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.VerticalAnchor.AboveBottom;
import net.minecraft.world.level.levelgen.VerticalAnchor.Absolute;
import net.minecraft.world.level.levelgen.VerticalAnchor.BelowTop;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.ScatteredOreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.GeodeConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration.TargetBlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.NoiseProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider;
import net.minecraft.world.level.levelgen.heightproviders.BiasedToBottomHeight;
import net.minecraft.world.level.levelgen.heightproviders.ConstantHeight;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.heightproviders.TrapezoidHeight;
import net.minecraft.world.level.levelgen.heightproviders.UniformHeight;
import net.minecraft.world.level.levelgen.heightproviders.VeryBiasedToBottomHeight;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockStateMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RandomBlockMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RandomBlockStateMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;

public final class OreAnalyzer {
   private OreAnalyzer() {
   }

   public static List<OreInfo> analyze(MinecraftServer server) {
      return analyze(server.registryAccess(), dimensions(server));
   }

   public static List<OreInfo> analyze(RegistryAccess registries) {
      return analyze(registries, dimensions(registries));
   }

   private static List<OreAnalyzer.Dim> dimensions(RegistryAccess registries) {
      Map<ResourceLocation, LevelStem> stems = new LinkedHashMap<>();
      registries.registry(Registries.WORLD_PRESET)
         .map(presets -> presets.get(WorldPresets.NORMAL))
         .ifPresent(preset -> preset.createWorldDimensions().dimensions().forEach((key, stem) -> stems.put(key.location(), stem)));
      registries.registry(Registries.LEVEL_STEM).ifPresent(loaded -> loaded.entrySet().forEach(e -> stems.put(e.getKey().location(), e.getValue())));
      List<OreAnalyzer.Dim> dims = new ArrayList<>();
      stems.forEach((id, stem) -> {
         try {
            ChunkGenerator gen = stem.generator();
            int minY = Math.max(stem.type().value().minY(), gen.getMinY());
            int height = Math.min(stem.type().value().height(), gen.getGenDepth());
            dims.add(new OreAnalyzer.Dim(id, minY, minY + height - 1, biomesOf(gen)));
         } catch (Throwable unreadable) {
            TrulyEnoughItems.LOGGER.debug("[TEI] dimension {} unreadable", id, unreadable);
         }
      });
      return dims;
   }

   private static Set<ResourceKey<Biome>> biomesOf(ChunkGenerator gen) {
      Set<ResourceKey<Biome>> set = new HashSet<>();

      for (Holder<Biome> b : gen.getBiomeSource().possibleBiomes()) {
         b.unwrapKey().ifPresent(set::add);
      }

      return set;
   }

   private static List<OreAnalyzer.Dim> dimensions(MinecraftServer server) {
      List<OreAnalyzer.Dim> dims = new ArrayList<>();

      for (ServerLevel level : server.getAllLevels()) {
         try {
            ChunkGenerator gen = level.getChunkSource().getGenerator();
            boolean flat = gen instanceof net.minecraft.world.level.levelgen.FlatLevelSource;
            int minY = flat ? level.getMinBuildHeight() : Math.max(level.getMinBuildHeight(), gen.getMinY());
            int height = flat ? level.getHeight() : Math.min(level.getHeight(), gen.getGenDepth());
            dims.add(new OreAnalyzer.Dim(level.dimension().location(), minY, minY + height - 1, biomesOf(gen)));
         } catch (Throwable var23) {
            TrulyEnoughItems.LOGGER.debug("[TEI] dimension {} unreadable", level.dimension().location(), var23);
         }
      }

      return dims;
   }

   private static List<OreInfo> analyze(RegistryAccess registries, List<OreAnalyzer.Dim> dims) {
      long start = System.nanoTime();
      Registry<PlacedFeature> placed = registries.registryOrThrow(Registries.PLACED_FEATURE);
      Registry<Biome> biomeReg = registries.registryOrThrow(Registries.BIOME);
      Map<ResourceKey<PlacedFeature>, Set<ResourceKey<Biome>>> featureBiomes = new LinkedHashMap<>();

      for (Entry<ResourceKey<Biome>, Biome> e : biomeReg.entrySet()) {
         try {
            for (HolderSet<PlacedFeature> step : e.getValue().getGenerationSettings().features()) {
               for (Holder<PlacedFeature> h : step) {
                  h.unwrapKey()
                     .ifPresent(
                        k -> featureBiomes.computeIfAbsent((ResourceKey<PlacedFeature>)k, x -> new TreeSet<>(Comparator.comparing(ResourceKey::location)))
                              .add(e.getKey())
                     );
               }
            }
         } catch (Throwable var24) {
            TrulyEnoughItems.LOGGER.debug("[TEI] biome {} features unreadable", e.getKey().location(), var24);
         }
      }

      Map<ResourceLocation, OreInfo> out = new TreeMap<>();

      for (Entry<ResourceKey<PlacedFeature>, Set<ResourceKey<Biome>>> e : featureBiomes.entrySet()) {
         ResourceLocation id = e.getKey().location();

         try {
            PlacedFeature pf = (PlacedFeature)placed.get(e.getKey());
            if (pf != null && pf.feature().isBound()) {
               List<ConfiguredFeature<?, ?>> found = new ArrayList<>();
               ConfiguredFeature<?, ?> top = (ConfiguredFeature<?, ?>)pf.feature().value();
               if (isOre(top.config())) {
                  found.add(top);
               } else {
                  top.config().getFeatures().filter(cf -> isOre(cf.config())).distinct().forEach(found::add);
               }

               if (!found.isEmpty()) {
                  List<ResourceLocation> biomes = e.getValue().stream().<ResourceLocation>map(ResourceKey::location).toList();
                  List<ResourceLocation> dimIds = new ArrayList<>();
                  int dMin = Integer.MIN_VALUE;
                  int dTop = Integer.MIN_VALUE;
                  boolean same = true;

                  for (OreAnalyzer.Dim d : dims) {
                     if (!e.getValue().stream().noneMatch(d.biomes::contains)) {
                        dimIds.add(d.id);
                        if (dMin == Integer.MIN_VALUE) {
                           dMin = d.minY;
                           dTop = d.topY;
                        } else if (dMin != d.minY || dTop != d.topY) {
                           same = false;
                        }
                     }
                  }

                  if (!same) {
                     dTop = Integer.MIN_VALUE;
                     dMin = Integer.MIN_VALUE;
                  }

                  for (int i = 0; i < found.size(); i++) {
                     ResourceLocation key = found.size() == 1 ? id : id.withSuffix("/" + i);
                     OreInfo info = build(id, found.get(i), pf.placement(), biomes, dimIds, dMin, dTop);
                     if (info != null) {
                        out.put(key, info);
                     }
                  }
               }
            }
         } catch (Throwable var22) {
            TrulyEnoughItems.LOGGER.debug("[TEI] ore feature {} skipped", id, var22);
         }
      }

      TrulyEnoughItems.LOGGER.info("[TEI] Analyzed {} ore/geode features in {} ms", out.size(), (System.nanoTime() - start) / 1000000L);
      return List.copyOf(out.values());
   }

   private static boolean isOre(FeatureConfiguration fc) {
      return fc instanceof OreConfiguration || fc instanceof GeodeConfiguration;
   }

   private static OreInfo build(
      ResourceLocation id,
      ConfiguredFeature<?, ?> cf,
      List<PlacementModifier> placement,
      List<ResourceLocation> biomes,
      List<ResourceLocation> dims,
      int dMin,
      int dTop
   ) {
      OreInfo.Height height = OreInfo.Height.EMPTY;
      int countMin = -1;
      int countMax = -1;
      int rarity = -1;

      for (PlacementModifier m : placement) {
         if (m instanceof HeightRangePlacement hr) {
            height = height(hr.height);
         } else if (m instanceof CountPlacement cp) {
            IntProvider c = cp.count;
            countMin = c.getMinValue();
            countMax = c.getMaxValue();
         } else if (m instanceof RarityFilter rf) {
            rarity = rf.chance;
         }
      }

      if (!(cf.config() instanceof OreConfiguration ore)) {
         if (cf.config() instanceof GeodeConfiguration geode) {
            GeodeBlockSettings b = geode.geodeBlockSettings;
            GeodeLayerSettings l = geode.geodeLayerSettings;
            List<ResourceLocation> placements = new ArrayList<>();

            for (BlockState s : b.innerPlacements) {
               ResourceLocation r = blockId(s.getBlock());
               if (!placements.contains(r)) {
                  placements.add(r);
               }
            }

            List<OreInfo.Layer> layers = List.of(
               new OreInfo.Layer(provider(b.fillingProvider), (int)Math.ceil(l.filling), 1.0F),
               new OreInfo.Layer(provider(b.innerLayerProvider), (int)Math.ceil(l.innerLayer - l.filling), 1.0F),
               new OreInfo.Layer(provider(b.alternateInnerLayerProvider), 0, (float)geode.useAlternateLayer0Chance),
               new OreInfo.Layer(provider(b.middleLayerProvider), (int)Math.ceil(l.middleLayer - l.innerLayer), 1.0F),
               new OreInfo.Layer(provider(b.outerLayerProvider), (int)Math.ceil(l.outerLayer - l.middleLayer), 1.0F),
               new OreInfo.Layer(placements, 0, (float)geode.usePotentialPlacementsChance)
            );
            return new OreInfo(id, true, List.of(), 0, 0.0F, height, -1, -1, rarity, biomes, dims, dMin, dTop, layers);
         } else {
            return null;
         }
      } else {
         if (cf.feature() instanceof ScatteredOreFeature) {
            countMax = 1;
            countMin = 1;
         }

         List<OreInfo.Target> targets = new ArrayList<>();

         for (TargetBlockState t : ore.targetStates) {
            List<ResourceLocation> replaces = new ArrayList<>();
            float chance = ruleTest(t.target, replaces);
            targets.add(new OreInfo.Target(replaces, chance, blockId(t.state.getBlock())));
         }

         return targets.isEmpty()
            ? null
            : new OreInfo(id, false, targets, ore.size, ore.discardChanceOnAirExposure, height, countMin, countMax, rarity, biomes, dims, dMin, dTop,
               cf.feature() instanceof ScatteredOreFeature ? OreInfo.SCATTERED : List.of()
            );
      }
   }

   private static float ruleTest(RuleTest test, List<ResourceLocation> out) {
      if (test instanceof TagMatchTest t) {
         for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(t.tag)) {
            out.add(blockId((Block)h.value()));
         }
      } else if (test instanceof BlockMatchTest t) {
         out.add(blockId(t.block));
      } else if (test instanceof BlockStateMatchTest t) {
         out.add(blockId(t.blockState.getBlock()));
      } else {
         if (test instanceof RandomBlockMatchTest t) {
            out.add(blockId(t.block));
            return t.probability;
         }

         if (test instanceof RandomBlockStateMatchTest t) {
            out.add(blockId(t.blockState.getBlock()));
            return t.probability;
         }
      }

      return 1.0F;
   }

   private static List<ResourceLocation> provider(BlockStateProvider p) {
      Set<ResourceLocation> out = new LinkedHashSet<>();
      if (p instanceof SimpleStateProvider s) {
         out.add(blockId(s.state.getBlock()));
      } else if (p instanceof WeightedStateProvider w) {
         for (Wrapper<BlockState> e : w.weightedList.unwrap()) {
            out.add(blockId(((BlockState)e.data()).getBlock()));
         }
      } else if (p instanceof NoiseProvider n) {
         for (BlockState s : n.states) {
            out.add(blockId(s.getBlock()));
         }
      }

      return List.copyOf(out);
   }

   private static OreInfo.Height height(HeightProvider p) {
      if (p instanceof UniformHeight u) {
         return new OreInfo.Height(1, anchor(u.minInclusive), anchor(u.maxInclusive), 0);
      } else if (p instanceof TrapezoidHeight t) {
         return new OreInfo.Height(t.plateau == 0 ? 2 : 3, anchor(t.minInclusive), anchor(t.maxInclusive), t.plateau);
      } else if (p instanceof BiasedToBottomHeight b) {
         return new OreInfo.Height(4, anchor(b.minInclusive), anchor(b.maxInclusive), b.inner);
      } else if (p instanceof VeryBiasedToBottomHeight b) {
         return new OreInfo.Height(5, anchor(b.minInclusive), anchor(b.maxInclusive), b.inner);
      } else if (p instanceof ConstantHeight c) {
         OreInfo.Anchor a = anchor(c.getValue());
         return new OreInfo.Height(6, a, a, 0);
      } else {
         return OreInfo.Height.EMPTY;
      }
   }

   private static OreInfo.Anchor anchor(VerticalAnchor a) {
      if (a instanceof AboveBottom b) {
         return new OreInfo.Anchor(1, b.offset());
      } else if (a instanceof BelowTop t) {
         return new OreInfo.Anchor(2, t.offset());
      } else if (a instanceof Absolute abs) {
         return new OreInfo.Anchor(0, abs.y());
      } else {
         throw new IllegalArgumentException("Unknown vertical anchor " + a);
      }
   }

   private static ResourceLocation blockId(Block b) {
      return BuiltInRegistries.BLOCK.getKey(b);
   }

   private static record Dim(ResourceLocation id, int minY, int topY, Set<ResourceKey<Biome>> biomes) {
   }
}
