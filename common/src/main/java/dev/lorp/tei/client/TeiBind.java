package dev.lorp.tei.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.lorp.tei.config.TeiConfigSpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

public final class TeiBind {
   public static final int CONTROL_MASK = 1;
   public static final int ALT_MASK = 2;
   public static final int SHIFT_MASK = 4;
   public static final int MAX_BINDS = 4;
   public static final TeiBind.ModifiedKey UNBOUND = new TeiBind.ModifiedKey(InputConstants.UNKNOWN, 0);
   public final String id;
   public final String translationKey;
   public final List<TeiBind.ModifiedKey> defaultKeys;
   private List<TeiBind.ModifiedKey> boundKeys;
   @Nullable
   private TeiConfigSpec.ConfigValue<List<? extends String>> value;
   @Nullable
   private List<String> synced;

   public TeiBind(String id, String translationKey, TeiBind.ModifiedKey... defaultKeys) {
      this.id = id;
      this.translationKey = translationKey;
      this.defaultKeys = List.of(defaultKeys);
      this.boundKeys = new ArrayList<>(this.defaultKeys);
      this.updateBinds();
   }

   public static TeiBind.ModifiedKey key(int code, int modifiers) {
      return new TeiBind.ModifiedKey(Type.KEYSYM.getOrCreate(code), modifiers);
   }

   public static TeiBind.ModifiedKey mouse(int button, int modifiers) {
      return new TeiBind.ModifiedKey(Type.MOUSE.getOrCreate(button), modifiers);
   }

   void attach(TeiConfigSpec.ConfigValue<List<? extends String>> value) {
      this.value = value;
   }

   List<String> defaultNames() {
      return serialize(this.defaultKeys);
   }

   private static List<String> serialize(List<TeiBind.ModifiedKey> keys) {
      List<String> out = new ArrayList<>();

      for (TeiBind.ModifiedKey k : keys) {
         if (!k.isUnbound() || keys.size() == 1) {
            out.add(k.toName());
         }
      }

      if (out.isEmpty()) {
         out.add(UNBOUND.toName());
      }

      return out;
   }

   private void sync() {
      if (this.value != null) {
         try {
            List<? extends String> list = this.value.get();
            if (this.synced == null || !this.synced.equals(list)) {
               this.synced = List.copyOf(list);
               List<TeiBind.ModifiedKey> keys = new ArrayList<>();

               for (String s : list) {
                  keys.add(parse(s));
               }

               this.boundKeys = keys;
               this.updateBinds();
            }
         } catch (Exception var5) {
         }
      }
   }

   private void write() {
      if (this.value != null) {
         try {
            List<String> out = serialize(this.boundKeys);
            this.value.set(out);
            this.synced = List.copyOf(out);
         } catch (Exception var2) {
         }
      }
   }

   public static TeiBind.ModifiedKey parse(String string) {
      String[] parts = string.trim().split(" ");
      Key key = InputConstants.UNKNOWN;
      int modifiers = 0;
      if (parts.length > 0) {
         try {
            key = InputConstants.getKey(parts[parts.length - 1]);
         } catch (Exception var7) {
            key = InputConstants.UNKNOWN;
         }

         for (int i = 0; i < parts.length - 1; i++) {
            String var5 = parts[i];
            switch (var5) {
               case "ctrl":
               case "control":
                  modifiers |= 1;
                  break;
               case "alt":
                  modifiers |= 2;
                  break;
               case "shift":
                  modifiers |= 4;
            }
         }
      }

      return new TeiBind.ModifiedKey(key, modifiers);
   }

   public List<TeiBind.ModifiedKey> boundKeys() {
      this.sync();
      return this.boundKeys;
   }

   private void updateBinds() {
      if (this.boundKeys.isEmpty()) {
         this.boundKeys.add(UNBOUND);
      }

      for (int i = 0; i < this.boundKeys.size() - 1; i++) {
         if (this.boundKeys.get(i).isUnbound()) {
            this.boundKeys.remove(i);
            i--;
         }
      }

      if (!this.boundKeys.get(this.boundKeys.size() - 1).isUnbound() && this.boundKeys.size() < 4) {
         this.boundKeys.add(UNBOUND);
      }
   }

   public boolean isBound() {
      List<TeiBind.ModifiedKey> keys = this.boundKeys();
      return !keys.isEmpty() && !keys.get(0).isUnbound();
   }

   public Component getBindText() {
      if (!this.isBound()) {
         return Component.literal("[]").withStyle(ChatFormatting.GOLD);
      } else {
         TeiBind.ModifiedKey bind = this.boundKeys.get(0);

         for (TeiBind.ModifiedKey k : this.boundKeys) {
            if (k.key().getType() == Type.MOUSE) {
               bind = k;
               break;
            }
         }

         return Component.literal("[")
            .withStyle(ChatFormatting.GOLD)
            .append(bind.getKeyText(ChatFormatting.GOLD))
            .append(Component.literal("]").withStyle(ChatFormatting.GOLD));
      }
   }

   public void setToDefault() {
      this.boundKeys = new ArrayList<>(this.defaultKeys);
      this.updateBinds();
      this.write();
   }

   public void setBinds(TeiBind.ModifiedKey... keys) {
      this.boundKeys = new ArrayList<>(Arrays.asList(keys));
      this.updateBinds();
      this.write();
   }

   public void setBind(int offset, TeiBind.ModifiedKey key) {
      List<TeiBind.ModifiedKey> keys = this.boundKeys();
      if (offset >= 0 && offset < keys.size()) {
         keys.set(offset, key);
      }

      this.updateBinds();
      this.write();
   }

   public boolean isHeld() {
      long window = Minecraft.getInstance().getWindow().getWindow();
      int mods = currentModifiers();

      for (TeiBind.ModifiedKey k : this.boundKeys()) {
         if (mods == k.modifiersToMatch()
            && k.key().getType() == Type.KEYSYM
            && k.key().getValue() != -1
            && InputConstants.isKeyDown(window, k.key().getValue())) {
            return true;
         }
      }

      return false;
   }

   public boolean matchesKey(int keyCode, int scanCode) {
      int mods = currentModifiers();

      for (TeiBind.ModifiedKey k : this.boundKeys()) {
         if (!k.isUnbound() && mods == k.modifiersToMatch()) {
            if (keyCode == InputConstants.UNKNOWN.getValue()) {
               if (k.key().getType() == Type.SCANCODE && k.key().getValue() == scanCode) {
                  return true;
               }
            } else if (k.key().getType() == Type.KEYSYM && k.key().getValue() == keyCode) {
               return true;
            }
         }
      }

      return false;
   }

   public boolean matchesMouse(int button) {
      int mods = currentModifiers();

      for (TeiBind.ModifiedKey k : this.boundKeys()) {
         if (mods == k.modifiersToMatch() && k.key().getType() == Type.MOUSE && k.key().getValue() == button) {
            return true;
         }
      }

      return false;
   }

   public static int currentModifiers() {
      int ret = 0;
      if (Screen.hasControlDown()) {
         ret |= 1;
      }

      if (Screen.hasAltDown()) {
         ret |= 2;
      }

      if (Screen.hasShiftDown()) {
         ret |= 4;
      }

      return ret;
   }

   public static int maskFromCode(int keyCode) {
      if (!Minecraft.ON_OSX || keyCode != 343 && keyCode != 347) {
         if (keyCode == 341 || keyCode == 345) {
            return 1;
         } else if (keyCode == 342 || keyCode == 346) {
            return 2;
         } else {
            return keyCode != 340 && keyCode != 344 ? 0 : 4;
         }
      } else {
         return 1;
      }
   }

   public static record ModifiedKey(Key key, int modifiers) {
      public String toName() {
         String name = "";
         if ((this.modifiers & 1) != 0) {
            name = name + "ctrl ";
         }

         if ((this.modifiers & 2) != 0) {
            name = name + "alt ";
         }

         if ((this.modifiers & 4) != 0) {
            name = name + "shift ";
         }

         return name + this.key.getName();
      }

      public int modifiersToMatch() {
         int m = this.modifiers;
         if (this.key.getType() == Type.KEYSYM) {
            m ^= TeiBind.maskFromCode(this.key.getValue());
         }

         return m;
      }

      public boolean isUnbound() {
         return this.key.equals(InputConstants.UNKNOWN) || this.key.getType() != Type.MOUSE && this.key.getValue() == -1;
      }

      public MutableComponent getKeyText(ChatFormatting formatting) {
         MutableComponent text = Component.literal("").withStyle(formatting);
         if ((this.modifiers & 1) != 0) {
            text.append(Component.translatable("tei.key.control")).append(" + ");
         }

         if ((this.modifiers & 2) != 0) {
            text.append(Component.translatable("tei.key.alt")).append(" + ");
         }

         if ((this.modifiers & 4) != 0) {
            text.append(Component.translatable("tei.key.shift")).append(" + ");
         }

         text.append(this.key.getDisplayName());
         return text;
      }
   }
}
