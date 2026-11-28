package dev.lorp.tei.compat.ae2.integration.modules.jei;

import appeng.integration.abstraction.ItemListModAdapter;
import dev.lorp.tei.client.gui.ItemListOverlay;

public class JeiRuntimeAdapter implements ItemListModAdapter {
   public boolean isEnabled() {
      return true;
   }

   public String getShortName() {
      return "TEI";
   }

   public String getSearchText() {
      return ItemListOverlay.INSTANCE.searchText();
   }

   public void setSearchText(String text) {
      ItemListOverlay.INSTANCE.setSearchText(text);
   }

   public boolean hasSearchFocus() {
      return ItemListOverlay.INSTANCE.searchFocused();
   }
}
