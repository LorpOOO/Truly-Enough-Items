package mezz.jei.common.gui.elements;

import java.util.List;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import net.minecraft.client.gui.GuiGraphics;

public class DrawableCombined implements IDrawableAnimated {
   private final List<IDrawable> drawables;

   public DrawableCombined(IDrawable... drawables) {
      this(List.of(drawables));
   }

   public DrawableCombined(List<IDrawable> drawables) {
      this.drawables = List.copyOf(drawables);
   }

   @Override
   public int getWidth() {
      return this.drawables.getFirst().getWidth();
   }

   @Override
   public int getHeight() {
      return this.drawables.getFirst().getHeight();
   }

   @Override
   public void draw(GuiGraphics graphics, int xOffset, int yOffset) {
      this.drawables.forEach(d -> d.draw(graphics, xOffset, yOffset));
   }
}
