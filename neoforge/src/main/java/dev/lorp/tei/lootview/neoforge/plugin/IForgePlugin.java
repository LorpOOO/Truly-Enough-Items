package dev.lorp.tei.lootview.neoforge.plugin;

import dev.lorp.tei.lootview.api.IPlugin;
import dev.lorp.tei.lootview.plugin.glm.IGlobalLootModifierPlugin;
import dev.lorp.tei.lootview.plugin.glm.ILootTableIdConditionPredicate;

public interface IForgePlugin extends IPlugin {
   void registerGlobalLootModifier(IGlobalLootModifierPlugin.IRegistry var1, ILootTableIdConditionPredicate var2);
}
