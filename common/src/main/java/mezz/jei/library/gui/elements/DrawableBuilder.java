package mezz.jei.library.gui.elements;

import dev.lorp.tei.plugin.external.CatalogDrawables;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.drawable.IDrawableBuilder;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import net.minecraft.resources.ResourceLocation;

/** JEI's internal drawable builder, for JEI plugins that construct it directly instead of through IGuiHelper. */
public class DrawableBuilder implements IDrawableBuilder {
   private final IDrawableBuilder delegate;

   public DrawableBuilder(ResourceLocation texture, int u, int v, int width, int height) {
      this.delegate = CatalogDrawables.builder(texture, u, v, width, height);
   }

   @Override
   public IDrawableBuilder setTextureSize(int width, int height) {
      this.delegate.setTextureSize(width, height);
      return this;
   }

   @Override
   public IDrawableBuilder addPadding(int top, int bottom, int left, int right) {
      this.delegate.addPadding(top, bottom, left, right);
      return this;
   }

   @Override
   public IDrawableBuilder trim(int top, int bottom, int left, int right) {
      this.delegate.trim(top, bottom, left, right);
      return this;
   }

   @Override
   public IDrawableStatic build() {
      return this.delegate.build();
   }

   @Override
   public IDrawableAnimated buildAnimated(int ticksPerCycle, IDrawableAnimated.StartDirection startDirection, boolean inverted) {
      return this.delegate.buildAnimated(ticksPerCycle, startDirection, inverted);
   }

   @Override
   public IDrawableAnimated buildAnimated(ITickTimer timer, IDrawableAnimated.StartDirection startDirection) {
      return this.delegate.buildAnimated(timer, startDirection);
   }
}
