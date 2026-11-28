package mezz.jei.api.gui.widgets;

import java.util.Collection;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.IPlaceable;
import mezz.jei.api.gui.placement.VerticalAlignment;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IRecipeWidgetBuilder<THIS extends IRecipeWidgetBuilder<THIS>> extends IPlaceable<THIS> {
   THIS setTooltip(FormattedText var1);

   THIS setTooltip(Collection<? extends FormattedText> var1);

   THIS setTooltip(TooltipComponent var1);

   THIS setTooltip(IRecipeWidgetTooltipCallback var1);

   THIS setPosition(int var1, int var2);

   THIS setPosition(int var1, int var2, int var3, int var4, HorizontalAlignment var5, VerticalAlignment var6);

   @Override
   int getWidth();

   @Override
   int getHeight();
}
