package dev.lorp.tei.plugin.multiblock;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

@TeiPlugin
public final class MultiblockPlugin implements ITeiPlugin {
   public static final TeiCategory CATEGORY = new TeiCategory(
      TrulyEnoughItems.id("multiblocks"), Component.translatable("tei.category.tei.multiblocks"), new ItemStack(Items.IRON_BLOCK), 196, 176, List.of(), 150
   );

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("multiblocks");
   }

   @Override
   public void register(TeiRegistry r) {
      List<MultiblockDisplay.Structure> structures = new ArrayList<>();

      try {
         modernIndustrialization(r.registryAccess(), structures);
      } catch (ClassNotFoundException var9) {
      } catch (Throwable var10) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read Modern Industrialization multiblocks: {}", var10.toString());
      }

      List<MultiblockDisplay.Structure> mbd2 = new ArrayList<>();

      try {
         multiblocked2(mbd2);
      } catch (ClassNotFoundException e) {
      } catch (Throwable e) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read Multiblocked2 multiblocks: {}", e.toString());
      }

      if (!structures.isEmpty()) {
         ItemStack wrench = new ItemStack((ItemLike)BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("modern_industrialization", "wrench")));
         ItemStack icon = !wrench.isEmpty() && wrench.getItem() != Items.AIR ? wrench : structures.getFirst().controller();
         TeiCategory cat = new TeiCategory(CATEGORY.id(), CATEGORY.title(), icon, CATEGORY.width(), CATEGORY.height(), List.of(), CATEGORY.order());
         r.addCategory(cat);
         Map<ResourceLocation, List<MultiblockDisplay.Structure>> byMachine = new LinkedHashMap<>();

         for (MultiblockDisplay.Structure s : structures) {
            byMachine.computeIfAbsent(s.id(), k -> new ArrayList<>()).add(s);
         }

         for (List<MultiblockDisplay.Structure> variants : byMachine.values()) {
            r.addDisplay(new MultiblockDisplay(variants, cat));
         }

         TrulyEnoughItems.LOGGER.info("[TEI] {} multiblocks ({} shapes)", byMachine.size(), structures.size());
      }

      if (!mbd2.isEmpty()) {
         // MBD2's own "Multiblock Info" tab (same id, name and workstations as its EMI category, which TEI hides),
         // drawn by TEI's multiblock view instead of the embedded LDLib2 scene.
         Map<ResourceLocation, List<MultiblockDisplay.Structure>> byMachine = new LinkedHashMap<>();

         for (MultiblockDisplay.Structure s : mbd2) {
            byMachine.computeIfAbsent(s.id(), k -> new ArrayList<>()).add(s);
         }

         List<ItemStack> workstations = byMachine.values().stream().map(v -> v.getFirst().controller()).toList();
         TeiCategory cat = new TeiCategory(
            ResourceLocation.fromNamespaceAndPath("mbd2", "multiblock_info"),
            Component.translatableWithFallback("emi.category.mbd2.multiblock_info", "Multiblock Info"),
            new ItemStack(Items.STRUCTURE_BLOCK),
            CATEGORY.width(),
            CATEGORY.height(),
            workstations,
            CATEGORY.order() + 1
         );
         r.addCategory(cat);

         for (List<MultiblockDisplay.Structure> variants : byMachine.values()) {
            r.addDisplay(new MultiblockDisplay(variants, cat));
         }
      }
   }

   /**
    * Multiblocked2 (MBD2) machines, drawn by TEI's own multiblock view like Modern Industrialization's. MBD2's EMI
    * "Multiblock Info" page embeds an LDLib2 UI with its own 3D scene; that page is hidden in favour of this one.
    * Shapes come from the definition's shape-info factory (its saved previews or the pattern's preview), with
    * placeholders resolved the way MBD2's PatternPreview does.
    */
   private static void multiblocked2(List<MultiblockDisplay.Structure> out) throws Exception {
      Class<?> registries = Class.forName("com.lowdragmc.mbd2.api.registry.MBDRegistries");
      Class<?> multiblockDef = Class.forName("com.lowdragmc.mbd2.common.machine.definition.MultiblockMachineDefinition");
      java.lang.reflect.Method resolve = Class.forName("com.lowdragmc.mbd2.api.pattern.PatternPreview")
         .getDeclaredMethod("resolve", multiblockDef, Class.forName("com.lowdragmc.lowdraglib2.utils.data.BlockInfo"));
      resolve.setAccessible(true);
      Iterable<?> defs = (Iterable<?>)registries.getField("MACHINE_DEFINITIONS").get(null);
      int machines = 0;
      int empty = 0;

      for (Object def : defs) {
         if (!multiblockDef.isInstance(def)) {
            continue;
         }

         machines++;
         ResourceLocation machine = (ResourceLocation)call(def, "id");
         Object[] shapes;

         try {
            shapes = (Object[])((java.util.function.Function<Object, Object>)call(def, "shapeInfoFactory")).apply(def);
         } catch (Throwable e) {
            TrulyEnoughItems.LOGGER.debug("[TEI] MBD2 machine {} has no shape preview: {}", machine, e.toString());
            continue;
         }

         net.minecraft.world.item.Item item = (net.minecraft.world.item.Item)call(def, "item");
         Component title = new ItemStack(item).getHoverName().copy();
         TrulyEnoughItems.LOGGER.info(
            "[TEI] Multiblocked2 multiblock {} (item {}): {} shape(s)", machine, BuiltInRegistries.ITEM.getKey(item), shapes == null ? 0 : shapes.length
         );
         ResourceLocation id = TrulyEnoughItems.id("multiblock/" + machine.getNamespace() + "/" + machine.getPath());
         int n = 0;

         for (Object shape : shapes == null ? new Object[0] : shapes) {
            Object[][][] grid = (Object[][][])call(shape, "getBlocks");
            Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();

            for (int x = 0; grid != null && x < grid.length; x++) {
               for (int y = 0; grid[x] != null && y < grid[x].length; y++) {
                  for (int z = 0; grid[x][y] != null && z < grid[x][y].length; z++) {
                     Object info = grid[x][y][z];
                     if (info == null) {
                        continue;
                     }

                     try {
                        info = resolve.invoke(null, def, info);
                     } catch (Throwable ignored) {
                     }

                     BlockState state = info == null ? null : (BlockState)call(info, "getBlockState");
                     if (state != null && !state.isAir()) {
                        blocks.put(new BlockPos(x, y, z), state);
                     }
                  }
               }
            }

            if (blocks.isEmpty()) {
               empty++;
               continue;
            }

            n++;
            String alternative = shapes.length > 1 ? String.valueOf(n) : null;
            out.add(new MultiblockDisplay.Structure(id, title, new ItemStack(item), blocks, Map.of(), Map.of(), Map.of(), alternative));
         }
      }

      if (machines > 0) {
         TrulyEnoughItems.LOGGER.info("[TEI] Multiblocked2: {} multiblock machines, {} empty shapes skipped", machines, empty);
      }
   }

   private static void modernIndustrialization(RegistryAccess access, List<MultiblockDisplay.Structure> out) throws Exception {
      Class<?> recipes = Class.forName("aztech.modern_industrialization.compat.rei.machines.ReiMachineRecipes");
      List<?> shapes = (List<?>)recipes.getField("multiblockShapes").get(null);

      for (Object shape : List.copyOf(shapes)) {
         ResourceLocation machine = (ResourceLocation)call(shape, "machine");
         Object template = call(shape, "shapeTemplate");
         String alternative = (String)call(shape, "alternative");
         Map<?, ?> members = (Map<?, ?>)field(template, "simpleMembers");
         Map<?, ?> hatches = (Map<?, ?>)field(template, "hatchFlags");
         Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
         Map<BlockPos, List<Component>> notes = new HashMap<>();
         Block controllerBlock = (Block)BuiltInRegistries.BLOCK.get(machine);
         BlockState controller = controllerBlock.defaultBlockState();
         if (controller.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            controller = (BlockState)controller.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
         }

         blocks.put(BlockPos.ZERO, controller);

         for (Entry<?, ?> e : members.entrySet()) {
            BlockPos pos = (BlockPos)e.getKey();
            Object member = e.getValue();
            BlockState state = (BlockState)call(member, "getPreviewState");
            if (state != null) {
               blocks.put(pos, state);
            }

            try {
               List<Component> tips = (List<Component>)member.getClass().getMethod("getTooltipPreview", RegistryAccess.class).invoke(member, access);
               if (tips != null && !tips.isEmpty()) {
                  notes.computeIfAbsent(pos, k -> new ArrayList<>()).addAll(tips);
               }
            } catch (Throwable var23) {
            }
         }

         Map<BlockPos, List<Component>> hatchTypes = new HashMap<>();
         Map<BlockPos, Integer> hatchColors = new HashMap<>();

         for (Entry<?, ?> e : hatches.entrySet()) {
            BlockPos pos = (BlockPos)e.getKey();
            List<Component> names = new ArrayList<>();
            java.util.Set<Integer> colors = new java.util.HashSet<>();

            try {
               for (Object type : (Collection)call(e.getValue(), "values")) {
                  String path = "";

                  try {
                     path = ((ResourceLocation)call(type, "id")).getPath();
                  } catch (Throwable var26) {
                  }

                  int color = hatchColor(path);
                  colors.add(color);

                  try {
                     names.add(((Component)call(type, "description")).copy().withColor(color));
                  } catch (Throwable var24) {
                     names.add(Component.literal(String.valueOf(call(type, "id"))).withColor(color));
                  }
               }
            } catch (Throwable var25) {
            }

            if (!names.isEmpty()) {
               names.sort(Comparator.comparing(Component::getString));
               hatchTypes.put(pos, List.copyOf(names));
               hatchColors.put(pos, colors.size() == 1 ? colors.iterator().next() : MIXED_HATCH_COLOR);
            }
         }

         Component title = controllerBlock.getName().copy();
         ResourceLocation id = TrulyEnoughItems.id("multiblock/" + machine.getNamespace() + "/" + machine.getPath());
         out.add(new MultiblockDisplay.Structure(id, title, new ItemStack(controllerBlock), blocks, notes, hatchTypes, hatchColors, alternative));
      }
   }

   // Hatch placement colours, as in AMIMI (Advanced Multiblock Information for MI): one colour per hatch kind,
   // light green where several kinds fit.
   static final int MIXED_HATCH_COLOR = 0x6FE16F;
   private static final int ITEM_HATCH_COLOR = 0xFF8040;
   private static final int FLUID_HATCH_COLOR = 0x3946DB;
   private static final int ENERGY_HATCH_COLOR = 0xEBE014;
   private static final int NUCLEAR_HATCH_COLOR = 0x239E21;
   private static final int UNKNOWN_HATCH_COLOR = 0xBC32CD;
   private static List<String> cableTiers;

   private static int hatchColor(String id) {
      switch (id) {
         case "item_input":
         case "item_output":
            return ITEM_HATCH_COLOR;
         case "fluid_input":
         case "fluid_output":
         case "large_tank":
            return FLUID_HATCH_COLOR;
         case "energy_input":
         case "energy_output":
            return ENERGY_HATCH_COLOR;
         case "nuclear_item":
         case "nuclear_fluid":
            return NUCLEAR_HATCH_COLOR;
         default:
            if (id.contains("nuclear")) {
               return NUCLEAR_HATCH_COLOR;
            } else if (id.contains("item")) {
               return ITEM_HATCH_COLOR;
            } else if (id.contains("fluid")) {
               return FLUID_HATCH_COLOR;
            } else if (id.contains("energy") || id.contains("storage_unit")) {
               return ENERGY_HATCH_COLOR;
            } else {
               for (String tier : cableTiers()) {
                  if (!tier.isEmpty() && id.contains(tier)) {
                     return ENERGY_HATCH_COLOR;
                  }
               }

               return UNKNOWN_HATCH_COLOR;
            }
      }
   }

   private static List<String> cableTiers() {
      if (cableTiers == null) {
         List<String> names = new ArrayList<>();

         try {
            Class<?> c = Class.forName("aztech.modern_industrialization.api.energy.CableTier");

            for (Object t : (Collection<?>)c.getMethod("allTiers").invoke(null)) {
               names.add(String.valueOf(c.getField("name").get(t)));
            }
         } catch (Throwable var4) {
         }

         cableTiers = names;
      }

      return cableTiers;
   }

   private static Object call(Object o, String name) throws Exception {
      Method m = o.getClass().getMethod(name);
      m.setAccessible(true);
      return m.invoke(o);
   }

   private static Object field(Object o, String name) throws Exception {
      Field f = o.getClass().getField(name);
      return f.get(o);
   }
}
