package dev.lorp.tei.worldgen;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

public record OreInfo(
   ResourceLocation feature,
   boolean geode,
   List<OreInfo.Target> targets,
   int size,
   float discard,
   OreInfo.Height height,
   int countMin,
   int countMax,
   int rarity,
   List<ResourceLocation> biomes,
   List<ResourceLocation> dimensions,
   int dimMinY,
   int dimTopY,
   List<OreInfo.Layer> layers
) {
   public static final List<OreInfo.Layer> SCATTERED = List.of(new OreInfo.Layer(List.of(), 1, 1.0F));
   public static final int NO_DIM = Integer.MIN_VALUE;

   public OreInfo {
      biomes = dev.lorp.tei.core.IdLists.share(biomes);
      dimensions = dev.lorp.tei.core.IdLists.share(dimensions);
   }

   public static final StreamCodec<FriendlyByteBuf, OreInfo> STREAM_CODEC = StreamCodec.of(OreInfo::write, OreInfo::read);

   public boolean scattered() {
      return !this.geode && !this.layers.isEmpty();
   }

   private static void write(FriendlyByteBuf buf, OreInfo o) {
      buf.writeResourceLocation(o.feature);
      buf.writeBoolean(o.geode);
      OreInfo.Target.CODEC.apply(ByteBufCodecs.list()).encode(buf, o.targets);
      buf.writeVarInt(o.size);
      buf.writeFloat(o.discard);
      OreInfo.Height.CODEC.encode(buf, o.height);
      buf.writeInt(o.countMin);
      buf.writeInt(o.countMax);
      buf.writeInt(o.rarity);
      ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, o.biomes);
      ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, o.dimensions);
      buf.writeInt(o.dimMinY);
      buf.writeInt(o.dimTopY);
      OreInfo.Layer.CODEC.apply(ByteBufCodecs.list()).encode(buf, o.layers);
   }

   private static OreInfo read(FriendlyByteBuf buf) {
      return new OreInfo(
         buf.readResourceLocation(),
         buf.readBoolean(),
         (List<OreInfo.Target>)OreInfo.Target.CODEC.apply(ByteBufCodecs.list()).decode(buf),
         buf.readVarInt(),
         buf.readFloat(),
         (OreInfo.Height)OreInfo.Height.CODEC.decode(buf),
         buf.readInt(),
         buf.readInt(),
         buf.readInt(),
         (List<ResourceLocation>)ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
         (List<ResourceLocation>)ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
         buf.readInt(),
         buf.readInt(),
         (List<OreInfo.Layer>)OreInfo.Layer.CODEC.apply(ByteBufCodecs.list()).decode(buf)
      );
   }

   public static record Anchor(int kind, int value) {
      public static final int ABSOLUTE = 0;
      public static final int ABOVE_BOTTOM = 1;
      public static final int BELOW_TOP = 2;
      static final StreamCodec<ByteBuf, OreInfo.Anchor> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT, OreInfo.Anchor::kind, ByteBufCodecs.VAR_INT, OreInfo.Anchor::value, OreInfo.Anchor::new
      );

      public boolean relative() {
         return this.kind != 0;
      }

      public int resolve(int minY, int topY) {
         return switch (this.kind) {
            case 1 -> minY + this.value;
            case 2 -> topY - this.value;
            default -> this.value;
         };
      }
   }

   public static record Height(int type, OreInfo.Anchor min, OreInfo.Anchor max, int plateau) {
      public static final int NONE = 0;
      public static final int UNIFORM = 1;
      public static final int TRIANGLE = 2;
      public static final int TRAPEZOID = 3;
      public static final int BIASED = 4;
      public static final int VERY_BIASED = 5;
      public static final int CONSTANT = 6;
      public static final OreInfo.Height EMPTY = new OreInfo.Height(0, new OreInfo.Anchor(0, 0), new OreInfo.Anchor(0, 0), 0);
      static final StreamCodec<ByteBuf, OreInfo.Height> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT,
         OreInfo.Height::type,
         OreInfo.Anchor.CODEC,
         OreInfo.Height::min,
         OreInfo.Anchor.CODEC,
         OreInfo.Height::max,
         ByteBufCodecs.VAR_INT,
         OreInfo.Height::plateau,
         OreInfo.Height::new
      );
   }

   public static record Layer(List<ResourceLocation> blocks, int amount, float chance) {
      static final StreamCodec<ByteBuf, OreInfo.Layer> CODEC = StreamCodec.composite(
         ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()),
         OreInfo.Layer::blocks,
         ByteBufCodecs.VAR_INT,
         OreInfo.Layer::amount,
         ByteBufCodecs.FLOAT,
         OreInfo.Layer::chance,
         OreInfo.Layer::new
      );
   }

   public static record Target(List<ResourceLocation> replaces, float chance, ResourceLocation ore) {
      static final StreamCodec<ByteBuf, OreInfo.Target> CODEC = StreamCodec.composite(
         ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()),
         OreInfo.Target::replaces,
         ByteBufCodecs.FLOAT,
         OreInfo.Target::chance,
         ResourceLocation.STREAM_CODEC,
         OreInfo.Target::ore,
         OreInfo.Target::new
      );
   }
}
