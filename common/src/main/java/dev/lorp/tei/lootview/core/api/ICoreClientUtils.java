package dev.lorp.tei.lootview.core.api;

import dev.lorp.tei.lootview.core.tooltip.TooltipNodePalette;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface ICoreClientUtils<TDataNode extends ICoreDataNode<?>, TWidgetUtils extends ICoreWidgetUtils<?>, SELF extends ICoreClientUtils<?, ?, ?>> {
   @NotNull
   List<IWidget> createWidgets(TWidgetUtils var1, List<TDataNode> var2, RelativeRect var3, int var4);

   @NotNull
   BiFunction<SELF, RegistryFriendlyByteBuf, TDataNode> getDataNodeFactory(ResourceLocation var1);

   @Nullable
   String getTranslationKey(int var1);

   @NotNull
   TooltipNodePalette getTooltipCache();
}
