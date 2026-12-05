package dev.lorp.tei.lootview.neoforge.plugin.mods.farmers_delight;

import dev.lorp.tei.lootview.api.TeiLootEntrypoint;
import dev.lorp.tei.lootview.api.IClientRegistry;
import dev.lorp.tei.lootview.api.IServerRegistry;
import dev.lorp.tei.lootview.neoforge.plugin.IForgePlugin;
import dev.lorp.tei.lootview.plugin.client.widget.ModifiedWidget;
import dev.lorp.tei.lootview.plugin.common.nodes.ModifiedNode;
import dev.lorp.tei.lootview.plugin.glm.GlobalLootModifierUtils;
import dev.lorp.tei.lootview.plugin.glm.IGlobalLootModifierPlugin;
import dev.lorp.tei.lootview.plugin.glm.ILootTableIdConditionPredicate;
import dev.lorp.tei.lootview.plugin.mods.PluginUtils;

@TeiLootEntrypoint
public class Plugin implements IForgePlugin {
   @Override
   public String getModId() {
      return "farmersdelight";
   }

   public void registerClient(IClientRegistry registry) {
      registry.registerWidget(ModifiedNode.ID, ModifiedWidget::new);
      registry.registerDataNode(ModifiedNode.ID, ModifiedNode::new);
   }

   public void registerServer(IServerRegistry registry) {
      PluginUtils.registerFunctionTooltip(registry, CopySkilletFunction.class);
      PluginUtils.registerFunctionTooltip(registry, SmokerCookFunction.class);
   }

   @Override
   public void registerGlobalLootModifier(IGlobalLootModifierPlugin.IRegistry registry, ILootTableIdConditionPredicate predicate) {
      GlobalLootModifierUtils.registerGlobalLootModifier(registry, AddItemModifier.class, predicate);
      GlobalLootModifierUtils.registerGlobalLootModifier(registry, FDAddTableLootModifier.class, predicate);
      GlobalLootModifierUtils.registerGlobalLootModifier(registry, PastrySlicingModifier.class, predicate);
      GlobalLootModifierUtils.registerGlobalLootModifier(registry, ReplaceItemModifier.class, predicate);
   }
}
