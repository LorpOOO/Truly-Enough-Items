package dev.lorp.tei.api;

import java.util.Collection;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.RecipeManager;

public interface TeiRegistry {
   RecipeManager recipeManager();

   RegistryAccess registryAccess();

   void addCategory(TeiCategory var1);

   void addDisplay(TeiDisplay var1);

   default void addDisplays(Collection<? extends TeiDisplay> displays) {
      for (TeiDisplay d : displays) {
         this.addDisplay(d);
      }
   }
}
