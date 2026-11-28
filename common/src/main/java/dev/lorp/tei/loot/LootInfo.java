package dev.lorp.tei.loot;

import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record LootInfo(ResourceLocation table, LootInfo.Kind kind, Optional<ResourceLocation> source, List<LootInfo.Drop> drops) {
   public static final int KILLED_BY_PLAYER = 1;
   public static final int LOOTING = 2;
   public static final int FORTUNE = 4;
   public static final int TOOL = 8;
   public static final int CONDITIONAL = 16;
   public static final int ENCHANTED = 32;
   private static final StreamCodec<ByteBuf, LootInfo.Kind> KIND_CODEC = ByteBufCodecs.VAR_INT.map(i -> LootInfo.Kind.values()[i], Enum::ordinal);
   public static final StreamCodec<RegistryFriendlyByteBuf, LootInfo> STREAM_CODEC = StreamCodec.composite(
      ResourceLocation.STREAM_CODEC,
      LootInfo::table,
      KIND_CODEC.cast(),
      LootInfo::kind,
      ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC).cast(),
      LootInfo::source,
      LootInfo.Drop.STREAM_CODEC.apply(ByteBufCodecs.list()),
      LootInfo::drops,
      LootInfo::new
   );

   public static record Drop(List<ItemStack> stacks, float chance, int min, int max, int flags) {
      public static final StreamCodec<RegistryFriendlyByteBuf, LootInfo.Drop> STREAM_CODEC = StreamCodec.composite(
         ItemStack.OPTIONAL_LIST_STREAM_CODEC,
         LootInfo.Drop::stacks,
         ByteBufCodecs.FLOAT,
         LootInfo.Drop::chance,
         ByteBufCodecs.VAR_INT,
         LootInfo.Drop::min,
         ByteBufCodecs.VAR_INT,
         LootInfo.Drop::max,
         ByteBufCodecs.VAR_INT,
         LootInfo.Drop::flags,
         LootInfo.Drop::new
      );
   }

   public static enum Kind {
      ENTITY,
      BLOCK,
      CHEST,
      GAMEPLAY;
   }
}
