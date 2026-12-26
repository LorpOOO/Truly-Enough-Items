package dev.lorp.tei.plugin.multiblock;

import dev.lorp.tei.TrulyEnoughItems;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class ModernIndustrialization {
   private static final int ITEM = 0xFF8040;
   private static final int FLUID = 0x3946DB;
   private static final int ENERGY = 0xEBE014;
   private static final int NUCLEAR = 0x239E21;
   private static final int UNKNOWN = 0xBC32CD;
   private static List<String> cableTiers;

   private ModernIndustrialization() {
   }

   static void collect(RegistryAccess access, Map<ResourceLocation, List<MultiblockShape>> out) {
      List<?> shapes;
      try {
         shapes = (List<?>)Class.forName("aztech.modern_industrialization.compat.rei.machines.ReiMachineRecipes").getField("multiblockShapes").get(null);
      } catch (ClassNotFoundException notInstalled) {
         return;
      } catch (Throwable t) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read Modern Industrialization multiblocks: {}", t.toString());
         return;
      }

      int broken = 0;
      for (Object shape : List.copyOf(shapes)) {
         try {
            MultiblockShape s = shape(access, shape);
            out.computeIfAbsent(s.id(), k -> new ArrayList<>()).add(s);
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

   private static MultiblockShape shape(RegistryAccess access, Object shape) throws Exception {
      ResourceLocation machine = (ResourceLocation)call(shape, "machine");
      Object template = call(shape, "shapeTemplate");
      Map<?, ?> members = (Map<?, ?>)field(template, "simpleMembers");
      Map<?, ?> hatches = (Map<?, ?>)field(template, "hatchFlags");
      Block block = BuiltInRegistries.BLOCK.get(machine);
      BlockState controller = block.defaultBlockState();
      if (controller.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
         controller = controller.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
      }

      Map<BlockPos, MultiblockShape.Cell> cells = new LinkedHashMap<>();
      cells.put(BlockPos.ZERO, MultiblockShape.Cell.of(List.of(controller)));

      for (Entry<?, ?> e : members.entrySet()) {
         BlockState state = (BlockState)call(e.getValue(), "getPreviewState");
         if (state != null && !state.isAir()) {
            List<BlockState> states = List.of(state);
            List<Component> accepts = new ArrayList<>();
            int color = hatches.get(e.getKey()) == null ? MultiblockShape.Cell.NO_COLOR : hatches(hatches.get(e.getKey()), accepts);
            cells.put(
               (BlockPos)e.getKey(),
               new MultiblockShape.Cell(states, MultiblockShape.itemsOf(states), notes(access, e.getValue()), List.copyOf(accepts), color)
            );
         }
      }

      return new MultiblockShape(
         machine, block.getName(), new ItemStack(block), cells, null, List.of(), MultiblockShape.View.DEFAULT, (String)call(shape, "alternative")
      );
   }

   private static List<Component> notes(RegistryAccess access, Object member) {
      List<Component> out = new ArrayList<>();
      try {
         if (member.getClass().getMethod("getTooltipPreview", RegistryAccess.class).invoke(member, access) instanceof Collection<?> tips) {
            tips.forEach(t -> out.add((Component)t));
         }
      } catch (Throwable older) {
         return List.of();
      }

      return List.copyOf(out);
   }

   private static int hatches(Object flags, List<Component> names) {
      Set<Integer> colors = new HashSet<>();
      try {
         for (Object type : (Collection<?>)call(flags, "values")) {
            ResourceLocation id = (ResourceLocation)call(type, "id");
            int color = color(id.getPath());
            colors.add(color);
            Component name;
            try {
               name = (Component)call(type, "description");
            } catch (Throwable older) {
               name = Component.literal(id.toString());
            }

            names.add(name.copy().withColor(color));
         }
      } catch (Throwable changed) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Modern Industrialization hatch types could not be read", changed);
      }

      names.sort(Comparator.comparing(Component::getString));
      return names.isEmpty() ? MultiblockShape.Cell.NO_COLOR : colors.size() == 1 ? colors.iterator().next() : MultiblockScene.MIXED_COLOR;
   }

   private static int color(String id) {
      if (id.contains("nuclear")) {
         return NUCLEAR;
      } else if (id.contains("item")) {
         return ITEM;
      } else if (id.contains("fluid") || id.equals("large_tank")) {
         return FLUID;
      } else if (id.contains("energy") || id.contains("storage_unit") || cableTiers().stream().anyMatch(t -> !t.isEmpty() && id.contains(t))) {
         return ENERGY;
      } else {
         return UNKNOWN;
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
         } catch (Throwable changed) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Modern Industrialization cable tiers could not be read", changed);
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
      return o.getClass().getField(name).get(o);
   }
}
