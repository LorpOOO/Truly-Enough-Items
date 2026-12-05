package dev.lorp.tei.compat.descriptions;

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
public final class TeiDescriptionsCompat {
   private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS = DeferredRegister.create(Keys.CONDITION_CODECS, "tei");

   public TeiDescriptionsCompat(IEventBus modBus, Dist dist) {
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
         // /tei why <item | @modid>: why items are missing from TEI's item list.
         NeoForge.EVENT_BUS
            .addListener(
               (RegisterClientCommandsEvent e) -> e.getDispatcher()
                     .register(
                        (LiteralArgumentBuilder)Commands.literal("tei")
                           .then(Commands.literal("why")
                              .then(Commands.argument("item", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                 .executes(ctx -> dev.lorp.tei.client.TeiWhy.run(com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "item")))))
                     )
            );
      }
   }

   static {
      CONDITIONS.register("mod_version_range", () -> ModVersionRangeCondition.CODEC);
   }
}
