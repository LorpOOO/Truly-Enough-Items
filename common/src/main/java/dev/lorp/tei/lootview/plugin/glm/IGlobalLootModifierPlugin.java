package dev.lorp.tei.lootview.plugin.glm;

import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IPlugin;
import dev.lorp.tei.lootview.api.IServerUtils;
import java.util.Optional;
import java.util.function.BiFunction;

public interface IGlobalLootModifierPlugin extends IPlugin {
   void registerGlobalLootModifier(IGlobalLootModifierPlugin.IRegistry var1);

   public interface IRegistry {
      <T> void registerGlobalLootModifier(Class<T> var1, BiFunction<IServerUtils, T, Optional<ILootModifier<?>>> var2);
   }
}
