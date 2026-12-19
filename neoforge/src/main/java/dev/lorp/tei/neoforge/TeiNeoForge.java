package dev.lorp.tei.neoforge;

import dev.lorp.tei.cheat.CheatNetwork;
import dev.lorp.tei.effect.EffectNetwork;
import dev.lorp.tei.loot.LootNetwork;
import dev.lorp.tei.structure.StructureNetwork;
import dev.lorp.tei.transfer.TransferNetwork;
import dev.lorp.tei.worldgen.OreNetwork;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod("tei")
public final class TeiNeoForge {
   public TeiNeoForge(IEventBus modBus, ModContainer container, Dist dist) {
      NeoForgeNetwork.init(modBus);
      LootNetwork.init();
      dev.lorp.tei.menu.MenuNetwork.init();
      StructureNetwork.init();
      OreNetwork.init();
      EffectNetwork.init();
      CheatNetwork.init();
      TransferNetwork.init();
      new dev.lorp.tei.lootview.neoforge.TeiLootMod(modBus);
      new dev.lorp.tei.compat.descriptions.TeiDescriptionsCompat(modBus, dist);
      if (dist.isClient()) {
         NeoForgeClient.init(modBus, container);
      }
   }
}
