package dev.lorp.tei.fabric;

import dev.lorp.tei.lootview.fabric.TeiLootFabric;
import dev.lorp.tei.cheat.CheatNetwork;
import dev.lorp.tei.effect.EffectNetwork;
import dev.lorp.tei.loot.LootNetwork;
import dev.lorp.tei.structure.StructureNetwork;
import dev.lorp.tei.transfer.TransferNetwork;
import dev.lorp.tei.worldgen.OreNetwork;
import net.fabricmc.api.ModInitializer;

/** Fabric entry point, the counterpart of TeiNeoForge. */
public final class TeiFabric implements ModInitializer {
   @Override
   public void onInitialize() {
      LootNetwork.init();
      StructureNetwork.init();
      OreNetwork.init();
      EffectNetwork.init();
      CheatNetwork.init();
      TransferNetwork.init();
      // After every module has added its payloads and reload listeners.
      FabricNetwork.initCommon();
      TeiLootFabric.init();
   }
}
