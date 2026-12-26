package dev.lorp.tei.plugin.multiblock;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

final class SceneLevel implements BlockAndTintGetter {
   private static final int FULL_LIGHT = 15;
   private static final int MIN_Y = -2048;
   private static final int HEIGHT = 4096;
   private final ClientLevel level;
   private final Function<BlockPos, BlockState> states;
   private final Map<BlockPos, BlockEntity> entities = new HashMap<>();

   SceneLevel(ClientLevel level, Function<BlockPos, BlockState> states) {
      this.level = level;
      this.states = states;
   }

   @Override
   public BlockState getBlockState(BlockPos pos) {
      BlockState st = this.states.apply(pos);
      return st == null ? Blocks.AIR.defaultBlockState() : st;
   }

   @Override
   public FluidState getFluidState(BlockPos pos) {
      return this.getBlockState(pos).getFluidState();
   }

   @Nullable
   @Override
   public BlockEntity getBlockEntity(BlockPos pos) {
      BlockState st = this.getBlockState(pos);
      BlockEntity known = this.entities.get(pos);
      if (known != null && known.getBlockState() == st || !(st.getBlock() instanceof EntityBlock block)) {
         return known != null && known.getBlockState() == st ? known : null;
      }

      BlockPos at = pos.immutable();
      BlockEntity made;
      try {
         made = block.newBlockEntity(at, st);
         if (made != null) {
            made.setLevel(this.level);
         }
      } catch (Throwable unsupported) {
         made = null;
      }

      if (made != null) {
         this.entities.put(at, made);
      }

      return made;
   }

   @Override
   public float getShade(Direction side, boolean shaded) {
      if (!shaded) {
         return 1.0F;
      }

      return switch (side) {
         case DOWN -> 0.5F;
         case UP -> 1.0F;
         case NORTH, SOUTH -> 0.8F;
         case WEST, EAST -> 0.6F;
      };
   }

   @Override
   public LevelLightEngine getLightEngine() {
      return this.level.getLightEngine();
   }

   @Override
   public int getBlockTint(BlockPos pos, ColorResolver color) {
      BlockPos at = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.blockPosition() : BlockPos.ZERO;
      return this.level.getBlockTint(at, color);
   }

   @Override
   public int getBrightness(LightLayer layer, BlockPos pos) {
      return FULL_LIGHT;
   }

   @Override
   public int getRawBrightness(BlockPos pos, int darkening) {
      return FULL_LIGHT - darkening;
   }

   @Override
   public int getHeight() {
      return HEIGHT;
   }

   @Override
   public int getMinBuildHeight() {
      return MIN_Y;
   }
}
