package dev.lorp.tei.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.lorp.tei.client.gui.PackConfigScreen;

public final class TeiModMenu implements ModMenuApi {
   @Override
   public ConfigScreenFactory<?> getModConfigScreenFactory() {
      return PackConfigScreen::new;
   }
}
