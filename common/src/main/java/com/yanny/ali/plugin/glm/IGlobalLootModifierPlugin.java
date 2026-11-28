package com.yanny.ali.plugin.glm;

import com.yanny.ali.api.ILootModifier;
import com.yanny.ali.api.IPlugin;
import com.yanny.ali.api.IServerUtils;
import java.util.Optional;
import java.util.function.BiFunction;

public interface IGlobalLootModifierPlugin extends IPlugin {
   void registerGlobalLootModifier(IGlobalLootModifierPlugin.IRegistry var1);

   public interface IRegistry {
      <T> void registerGlobalLootModifier(Class<T> var1, BiFunction<IServerUtils, T, Optional<ILootModifier<?>>> var2);
   }
}
