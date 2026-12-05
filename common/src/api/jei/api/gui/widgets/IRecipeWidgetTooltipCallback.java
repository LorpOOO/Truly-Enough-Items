package mezz.jei.api.gui.widgets;

import mezz.jei.api.gui.builder.ITooltipBuilder;

@FunctionalInterface
public interface IRecipeWidgetTooltipCallback {
   void onTooltip(ITooltipBuilder var1);
}
