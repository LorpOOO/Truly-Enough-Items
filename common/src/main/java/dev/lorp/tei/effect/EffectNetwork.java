package dev.lorp.tei.effect;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class EffectNetwork {
   private static final int CHUNK = 64;

   private EffectNetwork() {
   }

   public static void init() {
      register();
      ServerHooks.DATAPACK_SYNC.add(EffectNetwork::onDatapackSync);
      EffectDataLoader.init();
   }

   private static void register() {
      Net.toClient(
         EffectNetwork.EffectSyncPayload.TYPE, EffectNetwork.EffectSyncPayload.CODEC, "2", (payload, ctx) -> ctx.enqueueWork(() -> EffectData.receive(payload))
      );
   }

   public static List<EffectNetwork.EffectSyncPayload> chunks(EffectDataLoader.Data data) {
      List<EffectProviderRecipe> e = data.effects();
      List<PotionProviderRecipe> p = data.potions();
      List<EffectNetwork.EffectSyncPayload> out = new ArrayList<>();
      int n = Math.max(1, (Math.max(e.size(), p.size()) + 64 - 1) / 64);

      for (int i = 0; i < n; i++) {
         int from = i * 64;
         out.add(
            new EffectNetwork.EffectSyncPayload(
               i == 0,
               i == n - 1,
               List.copyOf(e.subList(Math.min(from, e.size()), Math.min(from + 64, e.size()))),
               List.copyOf(p.subList(Math.min(from, p.size()), Math.min(from + 64, p.size())))
            )
         );
      }

      return out;
   }

   private static void onDatapackSync(MinecraftServer server, List<ServerPlayer> relevant) {
      List<ServerPlayer> players = relevant.stream().filter(p -> Net.hasChannel(p, EffectNetwork.EffectSyncPayload.TYPE)).toList();
      if (!players.isEmpty()) {
         List<EffectNetwork.EffectSyncPayload> payloads = chunks(EffectDataLoader.current());

         for (ServerPlayer player : players) {
            for (EffectNetwork.EffectSyncPayload payload : payloads) {
               Net.sendToPlayer(player, payload);
            }
         }
      }
   }

   public static record EffectSyncPayload(boolean first, boolean last, List<EffectProviderRecipe> effects, List<PotionProviderRecipe> potions)
      implements CustomPacketPayload {
      public static final Type<EffectNetwork.EffectSyncPayload> TYPE = new Type(TrulyEnoughItems.id("effect_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, EffectNetwork.EffectSyncPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.BOOL,
         EffectNetwork.EffectSyncPayload::first,
         ByteBufCodecs.BOOL,
         EffectNetwork.EffectSyncPayload::last,
         EffectProviderRecipe.STREAM_CODEC.apply(ByteBufCodecs.list()),
         EffectNetwork.EffectSyncPayload::effects,
         PotionProviderRecipe.STREAM_CODEC.apply(ByteBufCodecs.list()),
         EffectNetwork.EffectSyncPayload::potions,
         EffectNetwork.EffectSyncPayload::new
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}
