package mezz.jei.api.gui.placement;

import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IPlaceable<THIS extends IPlaceable<THIS>> {
   THIS setPosition(int var1, int var2);

   THIS setPosition(int var1, int var2, int var3, int var4, HorizontalAlignment var5, VerticalAlignment var6);

   int getWidth();

   int getHeight();
}
