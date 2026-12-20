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
   }

   private static void modernIndustrialization(RegistryAccess access, List<MultiblockDisplay.Structure> out) throws Exception {
      Class<?> recipes = Class.forName("aztech.modern_industrialization.compat.rei.machines.ReiMachineRecipes");
      List<?> shapes = (List<?>)recipes.getField("multiblockShapes").get(null);

      int broken = 0;

      for (Object shape : List.copyOf(shapes)) {
         try {
            shape(access, shape, out);
         } catch (Throwable t) {
            if (broken++ == 0) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Skipping a Modern Industrialization multiblock shape (further ones counted silently): {}", t.toString());
            }
         }
      }

      if (broken > 1) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Skipped {} Modern Industrialization multiblock shapes", broken);
      }
   }

   private static void shape(RegistryAccess access, Object shape, List<MultiblockDisplay.Structure> out) throws Exception {
      {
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
