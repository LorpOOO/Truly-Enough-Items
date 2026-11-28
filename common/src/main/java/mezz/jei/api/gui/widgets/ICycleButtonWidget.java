package mezz.jei.api.gui.widgets;

import java.util.function.Function;
import mezz.jei.api.gui.drawable.IDrawable;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface ICycleButtonWidget<T> extends IButtonWidget<ICycleButtonWidget<T>> {
   ICycleButtonWidget<T> setMessage(Function<T, Component> var1);

   ICycleButtonWidget<T> setIcon(Function<T, IDrawable> var1);

   T getValue();

   ICycleButtonWidget<T> setValue(T var1);
}
