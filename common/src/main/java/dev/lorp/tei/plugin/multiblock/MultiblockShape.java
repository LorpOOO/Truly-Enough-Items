package dev.lorp.tei.plugin.multiblock;

import dev.lorp.tei.client.FluidIngredients;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jetbrains.annotations.Nullable;

public record MultiblockShape(
   ResourceLocation id,
   Component title,
   ItemStack controller,
   Map<BlockPos, MultiblockShape.Cell> cells,
   @Nullable Component label,
   List<Component> description,
   MultiblockShape.View view,
   @Nullable String alternative
) {
   private static final java.util.regex.Pattern PLACED_WHOLE = java.util.regex.Pattern.compile("part|section|segment|piece");

   public record Cell(List<BlockState> states, List<ItemStack> items, List<Component> notes, List<Component> accepts, int color) {
      public static final int NO_COLOR = -1;

      static MultiblockShape.Cell of(List<BlockState> states) {
         return new MultiblockShape.Cell(states, itemsOf(states), List.of(), List.of(), NO_COLOR);
      }

      BlockState shown(long second) {
         return this.states.get((int)Math.floorMod(second, (long)this.states.size()));
      }
   }

   public record View(float yaw, float pitch, float zoom) {
      static final MultiblockShape.View DEFAULT = new MultiblockShape.View(135.0F, 30.0F, 1.0F);
   }

   public record Part(List<ItemStack> stacks, int count) {
   }

   static List<ItemStack> itemsOf(List<BlockState> states) {
      Set<Item> seen = new LinkedHashSet<>();
      List<ItemStack> out = new ArrayList<>();

      for (BlockState st : states) {
         if (st.getBlock() instanceof LiquidBlock) {
            ItemStack fluid = FluidIngredients.stack(st.getFluidState().getType());
            if (st.getFluidState().isSource() && out.stream().noneMatch(o -> ItemStack.isSameItemSameComponents(o, fluid))) {
               out.add(fluid);
            }
         } else {
            ItemStack item = new ItemStack(st.getBlock());
            if (!item.isEmpty() && seen.add(item.getItem())) {
               out.add(item);
            }
         }
      }

      return List.copyOf(out);
   }

   private static boolean secondHalf(BlockState st) {
      return st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && st.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
         || st.hasProperty(BlockStateProperties.BED_PART) && st.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
   }

   public List<MultiblockShape.Part> parts() {
      Map<List<Object>, int[]> counts = new LinkedHashMap<>();
      Map<List<Object>, List<ItemStack>> stacks = new LinkedHashMap<>();

      for (MultiblockShape.Cell c : this.cells.values()) {
         if (c.items().isEmpty() || secondHalf(c.states().getFirst())) {
            continue;
         }

         List<Object> key = new ArrayList<>();
         for (ItemStack st : c.items()) {
            key.add(st.getItem());
            key.add(st.getComponentsPatch());
         }

         counts.computeIfAbsent(key, k -> new int[1])[0]++;
         stacks.putIfAbsent(key, c.items());
      }

      List<MultiblockShape.Part> out = new ArrayList<>();
      stacks.forEach((k, v) -> out.add(new MultiblockShape.Part(v, counts.get(k)[0])));
      return out;
   }

   int[] size() {
      int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
      int[] max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
      this.bounds(min, max);
      return new int[]{max[0] - min[0] + 1, max[1] - min[1] + 1, max[2] - min[2] + 1};
   }

   void bounds(int[] min, int[] max) {
      for (BlockPos p : this.cells.keySet()) {
         min[0] = Math.min(min[0], p.getX());
         min[1] = Math.min(min[1], p.getY());
         min[2] = Math.min(min[2], p.getZ());
         max[0] = Math.max(max[0], p.getX());
         max[1] = Math.max(max[1], p.getY());
         max[2] = Math.max(max[2], p.getZ());
      }
   }

   boolean isMultiblock() {
      if (this.parts().stream().mapToInt(MultiblockShape.Part::count).sum() < 2) {
         return false;
      }

      BlockState first = this.cells.values().iterator().next().states().getFirst();
      Set<BlockState> states = new LinkedHashSet<>();
      for (MultiblockShape.Cell c : this.cells.values()) {
         if (c.states().size() > 1 || c.states().getFirst().getBlock() != first.getBlock()) {
            return true;
         }

         states.add(c.states().getFirst());
      }

      return states.size() < this.cells.size() || first.getProperties()
            .stream()
            .noneMatch(p -> PLACED_WHOLE.matcher(p.getName()).find() && states.stream().map(st -> st.getValue(p)).distinct().count() > 1);
   }

   static ItemStack guessController(Map<BlockPos, MultiblockShape.Cell> cells, @Nullable BlockPos center) {
      MultiblockShape.Cell middle = center == null ? null : cells.get(center);
      if (middle != null && !middle.items().isEmpty() && middle.states().getFirst().getBlock() instanceof EntityBlock) {
         return middle.items().getFirst();
      }

      Map<Object, Integer> counts = new LinkedHashMap<>();
      cells.values().forEach(c -> counts.merge(c.states().getFirst().getBlock(), 1, Integer::sum));

      for (int pass = 0; pass < 2; pass++) {
         for (MultiblockShape.Cell c : cells.values()) {
            if (!c.items().isEmpty()
               && c.states().getFirst().getBlock() instanceof EntityBlock
               && (pass == 1 || counts.get(c.states().getFirst().getBlock()) == 1)) {
               return c.items().getFirst();
            }
         }
      }

      if (middle != null && !middle.items().isEmpty()) {
         return middle.items().getFirst();
      }

      return cells.values().stream().filter(c -> !c.items().isEmpty()).findFirst().map(c -> c.items().getFirst()).orElse(ItemStack.EMPTY);
   }
}
