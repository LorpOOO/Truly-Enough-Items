package mezz.jei.api.gui.widgets;

import mezz.jei.api.gui.drawable.IDrawable;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IButtonWidget<THIS extends IButtonWidget<THIS>> extends IRecipeWidgetBuilder<THIS> {
   THIS setMessage(Component var1);

   THIS setIcon(IDrawable var1);

   THIS setActive(boolean var1);

   THIS setVisible(boolean var1);
}
