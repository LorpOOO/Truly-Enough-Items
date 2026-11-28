package dev.lorp.tei.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.lorp.tei.client.gui.PackConfigScreen;

/** Mod Menu's config button, the counterpart of NeoForge's IConfigScreenFactory. */
public final class TeiModMenu implements ModMenuApi {
   @Override
   public ConfigScreenFactory<?> getModConfigScreenFactory() {
      return PackConfigScreen::new;
   }
}
