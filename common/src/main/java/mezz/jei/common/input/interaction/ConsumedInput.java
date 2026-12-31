package mezz.jei.common.input.interaction;

import mezz.jei.common.input.UserInput;

public enum ConsumedInput implements IInputInteraction {
   INSTANCE,
   TEXT_INPUT {
      @Override
      public boolean consumesCharacters() {
         return false;
      }
   };

   @Override
   public void complete(UserInput input) {
   }
}
