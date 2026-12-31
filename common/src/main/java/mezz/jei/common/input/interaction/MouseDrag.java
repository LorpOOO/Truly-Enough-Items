package mezz.jei.common.input.interaction;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Consumer;
import mezz.jei.common.input.UserInput;
import org.jetbrains.annotations.Nullable;

public final class MouseDrag implements IInputInteraction {
   @Nullable
   private final MouseDrag.IMovement onDrag;
   private final Consumer<UserInput> onRelease;
   private final Runnable onCancel;
   private final boolean keepOnRepeatedPress;

   private MouseDrag(@Nullable MouseDrag.IMovement onDrag, Consumer<UserInput> onRelease, Runnable onCancel, boolean keepOnRepeatedPress) {
      this.onDrag = onDrag;
      this.onRelease = onRelease;
      this.onCancel = onCancel;
      this.keepOnRepeatedPress = keepOnRepeatedPress;
   }

   public static MouseDrag forWidget(MouseDrag.IMovement onDrag, Runnable onStop) {
      return new MouseDrag(onDrag, input -> onStop.run(), onStop, false);
   }

   public static MouseDrag forIngredient(Consumer<UserInput> onRelease, Runnable onCancel) {
      return new MouseDrag(null, onRelease, onCancel, true);
   }

   @Override
   public void complete(UserInput input) {
      this.onRelease.accept(input);
   }

   @Override
   public void drag(double mouseX, double mouseY, InputConstants.Key button, double dragX, double dragY) {
      if (this.onDrag != null) {
         this.onDrag.move(mouseX, mouseY, button, dragX, dragY);
      }
   }

   @Override
   public boolean capturesMouseMovement() {
      return this.onDrag != null;
   }

   @Override
   public void cancel() {
      this.onCancel.run();
   }

   @Override
   public boolean keepsCaptureOnRepeatedPress() {
      return this.keepOnRepeatedPress;
   }

   @FunctionalInterface
   public interface IMovement {
      void move(double mouseX, double mouseY, InputConstants.Key button, double dragX, double dragY);
   }
}
