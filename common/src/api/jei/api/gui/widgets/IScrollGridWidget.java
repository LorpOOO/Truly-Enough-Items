package mezz.jei.api.gui.widgets;

import java.util.List;
import java.util.Optional;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.IPlaceable;
import mezz.jei.api.gui.placement.VerticalAlignment;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.jetbrains.annotations.ApiStatus.NonExtendable;

@NonExtendable
public interface IScrollGridWidget extends ISlottedRecipeWidget, IPlaceable<IScrollGridWidget> {
   IScrollGridWidget setSlots(List<IRecipeSlotDrawable> var1);

   IScrollGridWidget setScrollbarVisibility(ScrollbarVisibility var1);

   IScrollGridWidget setPosition(int var1, int var2);

   IScrollGridWidget setPosition(int var1, int var2, int var3, int var4, HorizontalAlignment var5, VerticalAlignment var6);

   @Override
   int getWidth();

   @Override
   int getHeight();

   @Override
   Optional<RecipeSlotUnderMouse> getSlotUnderMouse(double var1, double var3);

   @Override
   ScreenRectangle getScreenRectangle();
}
