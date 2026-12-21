package dev.lorp.tei.api;

import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public interface ITeiPlugin {
   ResourceLocation id();

   void register(TeiRegistry var1);

   default void prepare(RegistryAccess access) {
   }

   default boolean prepareStep(long deadlineNs) {
      return true;
   }

   default void clear() {
   }

   default void releaseDisplays() {
   }

   default int priority() {
      return 0;
   }

   default List<ItemStack> extraListStacks() {
      return List.of();
   }
}
