package mezz.jei.common.input;

import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.runtime.IJeiKeyMapping;
import net.minecraft.client.KeyMapping;

public class UserInput implements IJeiUserInput {
   private final InputConstants.Key key;
   private final double mouseX;
   private final double mouseY;
   private final int modifiers;
   private final InputPhase phase;

   public UserInput(InputConstants.Key key, double mouseX, double mouseY, int modifiers, InputPhase phase) {
      this.key = key;
      this.mouseX = mouseX;
      this.mouseY = mouseY;
      this.modifiers = modifiers;
      this.phase = phase;
   }

   @Override
   public InputConstants.Key getKey() {
      return this.key;
   }

   public double getMouseX() {
      return this.mouseX;
   }

   public double getMouseY() {
      return this.mouseY;
   }

   public UserInput withMousePosition(double x, double y) {
      return new UserInput(this.key, x, y, this.modifiers, this.phase);
   }

   public InputPhase getPhase() {
      return this.phase;
   }

   @Override
   public int getModifiers() {
      return this.modifiers;
   }

   @Override
   public boolean isSimulate() {
      return this.isMouseInput() && this.phase == InputPhase.PRESS;
   }

   public boolean isKeyboardInput() {
      return !this.isMouseInput();
   }

   public boolean isMouseInput() {
      return this.key.getType() == InputConstants.Type.MOUSE;
   }

   @Override
   public boolean is(IJeiKeyMapping keyMapping) {
      return keyMapping.isActiveAndMatches(this.key);
   }

   @Override
   public boolean is(KeyMapping keyMapping) {
      return switch (this.key.getType()) {
         case MOUSE -> keyMapping.matchesMouse(this.key.getValue());
         case KEYSYM -> keyMapping.matches(this.key.getValue(), 0);
         case SCANCODE -> keyMapping.matches(InputConstants.UNKNOWN.getValue(), this.key.getValue());
      };
   }
}
