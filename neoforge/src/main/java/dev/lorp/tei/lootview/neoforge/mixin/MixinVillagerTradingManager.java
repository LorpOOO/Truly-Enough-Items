package dev.lorp.tei.lootview.neoforge.mixin;

import net.neoforged.neoforge.common.VillagerTradingManager;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({VillagerTradingManager.class})
public interface MixinVillagerTradingManager {
   @Invoker("loadTrades")
   static void loadTrades(TagsUpdatedEvent event) {
      throw new IllegalStateException();
   }
}
