package dev.emi.emi.api.widget;

import dev.emi.emi.EmiRenderHelper;
import dev.emi.emi.runtime.EmiDrawContext;
import dev.lorp.tei.client.gui.TeiDraw;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

public class ButtonWidget extends Widget {
   protected final int x;
   protected final int y;
   protected final int width;
   protected final int height;
   protected final int u;
   protected final int v;
   protected final BooleanSupplier isActive;
   protected final ButtonWidget.ClickAction action;
   protected final ResourceLocation texture;

   public ButtonWidget(int x, int y, int width, int height, int u, int v, BooleanSupplier isActive, ButtonWidget.ClickAction action) {
      this(x, y, width, height, u, v, EmiRenderHelper.BUTTONS, isActive, action);
   }

   public ButtonWidget(int x, int y, int width, int height, int u, int v, ResourceLocation texture, BooleanSupplier isActive, ButtonWidget.ClickAction action) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
      this.u = u;
      this.v = v;
      this.texture = texture;
      this.isActive = isActive;
      this.action = action;
   }

   @Override
   public Bounds getBounds() {
      return new Bounds(this.x, this.y, this.width, this.height);
   }

   @Override
   public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      EmiDrawContext context = EmiDrawContext.wrap(draw);
      int v = this.v;
      boolean active = this.isActive.getAsBoolean();
      if (!active) {
         v += this.height * 2;
      } else if (this.getBounds().contains(mouseX, mouseY)) {
         v += this.height;
      }

      context.enableDepthTest();
      boolean ownSheet = this.texture.equals(EmiRenderHelper.BUTTONS);
      boolean arrow = ownSheet && this.u < 24 && v < 36;
      boolean moved = ownSheet && this.u >= 24 && this.u < 108;
      int drawnU = arrow ? this.u + TeiDraw.ARROW_U : moved ? this.u - 24 : this.u;
      int drawnV = arrow ? v + TeiDraw.ARROW_V : v;
      context.drawTexture(this.texture, this.x, this.y, drawnU, drawnV, this.width, this.height);
   }

   @Override
   public boolean mouseClicked(int mouseX, int mouseY, int button) {
      this.action.click((double)mouseX, (double)mouseY, button);
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
      return true;
   }

   public interface ClickAction {
      void click(double var1, double var3, int var5);
   }
}
