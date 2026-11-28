package mezz.jei.api.gui.widgets;

import java.util.List;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import net.minecraft.network.chat.FormattedText;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IScrollBoxWidget extends IRecipeWidget, IJeiInputHandler {
   IScrollBoxWidget setScrollbarVisibility(ScrollbarVisibility var1);

   int getContentAreaWidth();

   int getContentAreaHeight();

   IScrollBoxWidget setContents(IDrawable var1);

   IScrollBoxWidget setContents(List<FormattedText> var1);
}
