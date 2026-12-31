package mezz.jei.common.platform;

import java.util.List;
import java.util.Optional;
import mezz.jei.api.helpers.IPlatformFluidHelper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;

public interface IPlatformFluidHelperInternal<T> extends IPlatformFluidHelper<T> {
   Optional<TextureAtlasSprite> getStillFluidSprite(T ingredient);

   Component getDisplayName(T ingredient);

   int getColorTint(T ingredient);

   long getAmount(T ingredient);

   boolean isEmpty(T ingredient);

   DataComponentPatch getComponentsPatch(T ingredient);

   void getTooltip(List<Component> tooltip, T ingredient, TooltipFlag tooltipFlag);

   T copy(T ingredient);

   T copyWithAmount(T ingredient, long amount);

   T normalize(T ingredient);
}
