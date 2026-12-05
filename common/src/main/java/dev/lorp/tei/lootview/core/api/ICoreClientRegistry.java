package dev.lorp.tei.lootview.core.api;

import java.util.function.BiFunction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public interface ICoreClientRegistry<TDataNode extends ICoreDataNode<?>, TWidgetUtils extends ICoreWidgetUtils<?>, TClientUtils extends ICoreClientUtils<?, ?, ?>> {
   void registerWidget(ResourceLocation var1, ICoreClientRegistry.IWidgetFactory<TDataNode, TWidgetUtils> var2);

   void registerDataNode(ResourceLocation var1, BiFunction<TClientUtils, RegistryFriendlyByteBuf, TDataNode> var2);

   @FunctionalInterface
   public interface IWidgetFactory<TDataNode extends ICoreDataNode<?>, TWidgetUtils extends ICoreWidgetUtils<?>> {
      @NotNull
      IWidget create(TWidgetUtils var1, TDataNode var2, RelativeRect var3, int var4);
   }
}
