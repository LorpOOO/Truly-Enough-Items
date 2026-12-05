package dev.lorp.tei.plugin.vanilla;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.client.FluidIngredients;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@TeiPlugin
public final class FluidListPlugin implements ITeiPlugin {
   private volatile List<ItemStack> stacks = List.of();

   @Override
   public void clear() {
      this.stacks = List.of();
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("fluids");
   }

   @Override
   public void prepare(RegistryAccess access) {
      this.stacks = List.copyOf(FluidIngredients.listStacks());
   }

   @Override
   public List<ItemStack> extraListStacks() {
      return this.stacks;
   }

   @Override
   public void register(TeiRegistry registry) {
   }
}
