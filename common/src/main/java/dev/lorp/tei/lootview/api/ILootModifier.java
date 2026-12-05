package dev.lorp.tei.lootview.api;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;

public interface ILootModifier<T> {
   boolean predicate(T var1);

   @NotNull
   List<IOperation> getOperations();

   @NotNull
   ILootModifier.IType<T> getType();

   public sealed interface IType<T> permits ILootModifier.IType.BlockType, ILootModifier.IType.EntityType, ILootModifier.IType.LootTableType {
      ILootModifier.IType<Block> BLOCK = new ILootModifier.IType.BlockType();
      ILootModifier.IType<Entity> ENTITY = new ILootModifier.IType.EntityType();
      ILootModifier.IType<ResourceLocation> LOOT_TABLE = new ILootModifier.IType.LootTableType();

      public static final class BlockType implements ILootModifier.IType<Block> {
      }

      public static final class EntityType implements ILootModifier.IType<Entity> {
      }

      public static final class LootTableType implements ILootModifier.IType<ResourceLocation> {
      }
   }
}
