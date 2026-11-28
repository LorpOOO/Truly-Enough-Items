package mezz.jei.api.gui.widgets;

import java.util.Collection;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface ITextWidget extends IRecipeWidgetBuilder<ITextWidget> {
   ITextWidget setFont(Font var1);

   ITextWidget setColor(int var1);

   ITextWidget setLineSpacing(int var1);

   ITextWidget setShadow(boolean var1);

   ITextWidget setTextAlignment(HorizontalAlignment var1);

   ITextWidget setTextAlignment(VerticalAlignment var1);

   @Deprecated(
      since = "19.19.0",
      forRemoval = true
   )
   default ITextWidget alignHorizontalLeft() {
      return this.setTextAlignment(HorizontalAlignment.LEFT);
   }

   @Deprecated(
      since = "19.19.0",
      forRemoval = true
   )
   default ITextWidget alignHorizontalCenter() {
      return this.setTextAlignment(HorizontalAlignment.CENTER);
   }

   @Deprecated(
      since = "19.19.0",
      forRemoval = true
   )
   default ITextWidget alignHorizontalRight() {
      return this.setTextAlignment(HorizontalAlignment.RIGHT);
   }

   @Deprecated(
      since = "19.19.0",
      forRemoval = true
   )
   default ITextWidget alignVerticalTop() {
      return this.setTextAlignment(VerticalAlignment.TOP);
   }

   @Deprecated(
      since = "19.19.0",
      forRemoval = true
   )
   default ITextWidget alignVerticalCenter() {
      return this.setTextAlignment(VerticalAlignment.CENTER);
   }

   @Deprecated(
      since = "19.19.0",
      forRemoval = true
   )
   default ITextWidget alignVerticalBottom() {
      return this.setTextAlignment(VerticalAlignment.BOTTOM);
   }

   ITextWidget setPosition(int var1, int var2);

   ITextWidget setPosition(int var1, int var2, int var3, int var4, HorizontalAlignment var5, VerticalAlignment var6);

   @Override
   int getWidth();

   @Override
   int getHeight();

   ITextWidget setTooltip(FormattedText var1);

   ITextWidget setTooltip(Collection<? extends FormattedText> var1);

   ITextWidget setTooltip(TooltipComponent var1);

   ITextWidget setTooltip(IRecipeWidgetTooltipCallback var1);
}
