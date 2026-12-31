package mezz.jei.common.input;

import java.util.Optional;
import mezz.jei.common.input.interaction.IInputInteraction;
import net.minecraft.client.gui.screens.Screen;

public interface IInputTarget {
   Optional<IInputInteraction> beginInput(Screen screen, UserInput input, IInternalKeyMappings keys);

   default boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
      return false;
   }

   default void resetInput() {
   }
}
