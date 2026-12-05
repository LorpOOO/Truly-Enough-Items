package mezz.jei.api.gui.widgets;

import java.util.Collection;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IDrawableWidget extends IRecipeWidgetBuilder<IDrawableWidget> {
   IDrawableWidget setPosition(int var1, int var2);

   IDrawableWidget setPosition(int var1, int var2, int var3, int var4, HorizontalAlignment var5, VerticalAlignment var6);

   @Override
   int getWidth();

   @Override
   int getHeight();

   IDrawableWidget setTooltip(FormattedText var1);

   IDrawableWidget setTooltip(Collection<? extends FormattedText> var1);

   IDrawableWidget setTooltip(TooltipComponent var1);

   IDrawableWidget setTooltip(IRecipeWidgetTooltipCallback var1);
}
