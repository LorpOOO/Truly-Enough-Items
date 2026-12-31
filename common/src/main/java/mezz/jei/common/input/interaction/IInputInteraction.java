package mezz.jei.common.input.interaction;

import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.common.input.UserInput;

public interface IInputInteraction {
   default boolean consumesCharacters() {
      return true;
   }

   void complete(UserInput input);

   default void drag(double mouseX, double mouseY, InputConstants.Key button, double dragX, double dragY) {
   }

   default boolean capturesMouseMovement() {
      return false;
   }

   default void cancel() {
   }

   default boolean keepsCaptureOnRepeatedPress() {
      return false;
   }
}
