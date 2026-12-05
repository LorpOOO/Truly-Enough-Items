package dev.lorp.tei.lootview.core.api;

import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public interface ICoreDataNode<TServerUtils extends ICoreServerUtils<?>> extends Comparable<ICoreDataNode<?>> {
   @NotNull
   TooltipNode getTooltip();

   @NotNull
   ResourceLocation getId();

   void encode(TServerUtils var1, RegistryFriendlyByteBuf var2);

   default float getChance() {
      return 1.0F;
   }

   default int compareTo(ICoreDataNode<?> o) {
      return Float.compare(o.getChance(), this.getChance());
   }
}
