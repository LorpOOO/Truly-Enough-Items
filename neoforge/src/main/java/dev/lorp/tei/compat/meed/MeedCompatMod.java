package dev.lorp.tei.compat.meed;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.MapCodec;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries.Keys;

// Started by TEI (TeiNeoForge); not a separate mod.
public final class MeedCompatMod {
   private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS = DeferredRegister.create(Keys.CONDITION_CODECS, "tei");

   public MeedCompatMod(IEventBus modBus, Dist dist) {
      CONDITIONS.register(modBus);
      if (dist.isClient()) {
         NeoForge.EVENT_BUS
            .addListener(
               (RegisterClientCommandsEvent e) -> e.getDispatcher()
                     .register(
                        (LiteralArgumentBuilder)Commands.literal("tei_effects")
                           .then(Commands.literal("missingdescriptions").executes(ctx -> MissingDescriptions.run()))
                     )
            );
      }
   }

   static {
      CONDITIONS.register("mod_version_range", () -> ModVersionRangeCondition.CODEC);
   }
}
