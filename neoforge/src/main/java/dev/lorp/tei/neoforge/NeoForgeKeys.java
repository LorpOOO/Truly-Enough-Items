package dev.lorp.tei.neoforge;

import com.mojang.blaze3d.platform.InputConstants.Key;
import dev.lorp.tei.client.TeiBind;
import dev.lorp.tei.client.VanillaKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

final class NeoForgeKeys implements VanillaKeys.Loader {
   static void register(RegisterKeyMappingsEvent event) {
      VanillaKeys.register(new NeoForgeKeys(), NeoForgeKeys.Mapping::new, event::register);
   }

   @Override
   public int modifiers(KeyMapping mapping, TeiBind bind) {
      return switch (mapping.getKeyModifier()) {
         case CONTROL -> TeiBind.CONTROL_MASK;
         case ALT -> TeiBind.ALT_MASK;
         case SHIFT -> TeiBind.SHIFT_MASK;
         case NONE -> 0;
      };
   }

   @Override
   public void set(KeyMapping mapping, Key key, int modifiers) {
      mapping.setKeyModifierAndCode(modifier(modifiers), key);
   }

   private static KeyModifier modifier(int modifiers) {
      if ((modifiers & TeiBind.CONTROL_MASK) != 0) {
         return KeyModifier.CONTROL;
      } else if ((modifiers & TeiBind.SHIFT_MASK) != 0) {
         return KeyModifier.SHIFT;
      } else {
         return (modifiers & TeiBind.ALT_MASK) != 0 ? KeyModifier.ALT : KeyModifier.NONE;
      }
   }

   private static final class Mapping extends KeyMapping implements VanillaKeys.MenuKey {
      Mapping(TeiBind bind) {
         super(
            bind.translationKey,
            KeyConflictContext.GUI,
            modifier(VanillaKeys.defaultKey(bind).modifiers()),
            VanillaKeys.defaultKey(bind).key(),
            VanillaKeys.CATEGORY
         );
      }

      @Override
      public boolean same(KeyMapping other) {
         return this.clashesWith(other) && super.same(other);
      }

      @Override
      public boolean clashesWith(KeyMapping other) {
         return KeyConflictContext.GUI.conflicts(other.getKeyConflictContext()) || other.getKeyConflictContext().conflicts(KeyConflictContext.GUI);
      }

      @Override
      public Component getTranslatedKeyMessage() {
         Component text = VanillaKeys.text(this);
         return text != null ? text : super.getTranslatedKeyMessage();
      }
   }
}
