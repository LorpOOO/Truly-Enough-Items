package dev.lorp.tei.fabric;

import com.mojang.blaze3d.platform.InputConstants.Key;
import dev.lorp.tei.client.TeiBind;
import dev.lorp.tei.client.VanillaKeys;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

public final class FabricKeys implements VanillaKeys.Loader {
   static void register() {
      VanillaKeys.register(new FabricKeys(), FabricKeys.Mapping::new, mapping -> {
         KeyBindingHelper.registerKeyBinding(mapping);
         KeyMapping.ALL.remove(mapping.getName());
         KeyMapping.MAP.values().remove(mapping);
      });
      KeyMapping.resetMapping();
   }

   @Override
   public int modifiers(KeyMapping mapping, TeiBind bind) {
      FabricKeys.Mapping m = (FabricKeys.Mapping)mapping;
      if (m.shown.equals(m.saveString())) {
         return m.modifiers;
      } else {
         TeiBind.ModifiedKey def = VanillaKeys.defaultKey(bind);
         return m.saveString().equals(def.key().getName()) ? def.modifiers() : 0;
      }
   }

   @Override
   public void set(KeyMapping mapping, Key key, int modifiers) {
      FabricKeys.Mapping m = (FabricKeys.Mapping)mapping;
      m.setKey(key);
      m.shown = m.saveString();
      m.modifiers = modifiers;
   }

   public static final class Mapping extends KeyMapping implements VanillaKeys.MenuKey {
      private String shown;
      private int modifiers;

      Mapping(TeiBind bind) {
         super(bind.translationKey, VanillaKeys.defaultKey(bind).key().getType(), VanillaKeys.defaultKey(bind).key().getValue(), VanillaKeys.CATEGORY);
         this.shown = this.saveString();
         this.modifiers = VanillaKeys.defaultKey(bind).modifiers();
      }

      @Override
      public boolean same(KeyMapping other) {
         return this.clashesWith(other) && super.same(other);
      }

      @Override
      public boolean clashesWith(KeyMapping other) {
         return other instanceof FabricKeys.Mapping m && this.modifiers == m.modifiers;
      }

      @Override
      public Component getTranslatedKeyMessage() {
         Component text = VanillaKeys.text(this);
         return text != null ? text : super.getTranslatedKeyMessage();
      }
   }
}
