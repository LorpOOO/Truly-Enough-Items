package mezz.jei.common.gui.elements;

import dev.lorp.tei.plugin.external.CatalogDrawables;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import net.minecraft.client.gui.GuiGraphics;

/** JEI's internal animated drawable, for JEI plugins that construct it directly instead of through IGuiHelper. */
public class DrawableAnimated implements IDrawableAnimated {
   private final IDrawableAnimated delegate;

   public DrawableAnimated(IDrawableStatic drawable, int ticksPerCycle, IDrawableAnimated.StartDirection startDirection, boolean inverted) {
      this.delegate = CatalogDrawables.animatedPublic(drawable, ticksPerCycle, startDirection, inverted);
   }

   @Override
   public int getWidth() {
      return this.delegate.getWidth();
   }

   @Override
   public int getHeight() {
      return this.delegate.getHeight();
   }

   @Override
   public void draw(GuiGraphics graphics, int xOffset, int yOffset) {
      this.delegate.draw(graphics, xOffset, yOffset);
   }
}
