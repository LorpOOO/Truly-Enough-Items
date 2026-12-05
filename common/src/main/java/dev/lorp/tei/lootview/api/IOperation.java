package dev.lorp.tei.lootview.api;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public sealed interface IOperation permits IOperation.AddOperation, IOperation.RemoveOperation, IOperation.ReplaceOperation {
   @NotNull
   Predicate<ItemStack> predicate();

   public static record AddOperation(Predicate<ItemStack> predicate, IDataNode node) implements IOperation {
   }

   public static record RemoveOperation(Predicate<ItemStack> predicate, Function<IDataNode, IDataNode> factory) implements IOperation {
   }

   public static record ReplaceOperation(Predicate<ItemStack> predicate, Function<IDataNode, List<IDataNode>> factory) implements IOperation {
   }
}
