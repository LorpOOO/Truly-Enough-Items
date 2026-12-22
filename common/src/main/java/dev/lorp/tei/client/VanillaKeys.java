package dev.lorp.tei.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public final class VanillaKeys {
   public static final String CATEGORY = "key.categories.tei";
   private static final List<TeiBind> SHOWN = List.of(
      TeiKeys.VIEW_RECIPES,
      TeiKeys.VIEW_USES,
      TeiKeys.FAVORITE,
      TeiKeys.FOCUS_SEARCH,
      TeiKeys.TOGGLE_VISIBILITY,
      TeiKeys.BACK,
      TeiKeys.VIEW_TREE,
      TeiKeys.NEXT_PAGE,
      TeiKeys.PREVIOUS_PAGE,
      TeiKeys.TOGGLE_CHEAT_MODE
   );
   private static final List<VanillaKeys.Entry> ENTRIES = new ArrayList<>();
   private static VanillaKeys.Loader loader;
   private static boolean started;

   private VanillaKeys() {
   }

   public static void register(VanillaKeys.Loader platform, Function<TeiBind, KeyMapping> factory, Consumer<KeyMapping> registrar) {
      loader = platform;

      for (TeiBind bind : SHOWN) {
         KeyMapping mapping = factory.apply(bind);
         ENTRIES.add(new VanillaKeys.Entry(bind, mapping));
         registrar.accept(mapping);
      }
   }

   public static void tick() {
      boolean changed = false;

      for (VanillaKeys.Entry e : ENTRIES) {
         changed |= e.sync();
      }

      started = true;
      if (changed) {
         KeyMapping.resetMapping();
      }
   }

   @Nullable
   public static Component text(KeyMapping mapping) {
      if (started) {
         for (VanillaKeys.Entry e : ENTRIES) {
            if (e.mapping == mapping) {
               e.sync();
               TeiBind.ModifiedKey key = e.primary();
               return key.isUnbound() ? null : key.getKeyText(ChatFormatting.RESET);
            }
         }
      }

      return null;
   }

   public static TeiBind.ModifiedKey defaultKey(TeiBind bind) {
      for (TeiBind.ModifiedKey k : bind.defaultKeys) {
         if (k.key().getType() != Type.MOUSE) {
            return k;
         }
      }

      return TeiBind.UNBOUND;
   }

   public interface MenuKey {
      boolean clashesWith(KeyMapping other);
   }

   public interface Loader {
      int modifiers(KeyMapping mapping, TeiBind bind);

      void set(KeyMapping mapping, Key key, int modifiers);
   }

   private static final class Entry {
      final TeiBind bind;
      final KeyMapping mapping;
      private TeiBind.ModifiedKey lastBind = TeiBind.UNBOUND;
      private String lastName = "";
      private int lastModifiers;

      Entry(TeiBind bind, KeyMapping mapping) {
         this.bind = bind;
         this.mapping = mapping;
      }

      TeiBind.ModifiedKey primary() {
         for (TeiBind.ModifiedKey k : this.bind.boundKeys()) {
            if (!k.isUnbound() && !this.isDefaultClick(k)) {
               return k;
            }
         }

         return TeiBind.UNBOUND;
      }

      private boolean isDefaultClick(TeiBind.ModifiedKey k) {
         return k.key().getType() == Type.MOUSE && this.bind.defaultKeys.contains(k);
      }

      boolean sync() {
         int modifiers = loader.modifiers(this.mapping, this.bind);
         if (started && (!this.lastName.equals(this.mapping.saveString()) || this.lastModifiers != modifiers)) {
            this.write(InputConstants.getKey(this.mapping.saveString()), modifiers);
         } else if (started && this.lastBind.equals(this.primary())) {
            return false;
         }

         this.lastBind = this.primary();
         loader.set(this.mapping, this.lastBind.isUnbound() ? InputConstants.UNKNOWN : this.lastBind.key(), this.lastBind.modifiers());
         this.lastName = this.mapping.saveString();
         this.lastModifiers = loader.modifiers(this.mapping, this.bind);
         return true;
      }

      private void write(Key key, int modifiers) {
         TeiBind.ModifiedKey old = this.primary();
         TeiBind.ModifiedKey now = key.equals(InputConstants.UNKNOWN) ? TeiBind.UNBOUND : new TeiBind.ModifiedKey(key, modifiers);
         if (key.getType() != Type.MOUSE || TeiKeys.allowsMouse(this.bind, key.getValue()) && !this.isDefaultClick(now)) {
            List<TeiBind.ModifiedKey> keys = new ArrayList<>();
            if (!now.isUnbound()) {
               keys.add(now);
            }

            for (TeiBind.ModifiedKey k : this.bind.boundKeys()) {
               if (!k.isUnbound() && !k.equals(old) && !k.equals(now)) {
                  keys.add(k);
               }
            }

            if (keys.isEmpty()) {
               keys.add(TeiBind.UNBOUND);
            }

            this.bind.setBinds(keys.toArray(new TeiBind.ModifiedKey[0]));
            TeiConfig.saveAll();
         }
      }
   }
}
