package dev.lorp.tei.structure;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

public record StructureInfo(
   ResourceLocation id,
   ResourceLocation type,
   String step,
   String terrain,
   List<ResourceLocation> biomes,
   List<ResourceLocation> dimensions,
   List<StructureInfo.SetInfo> sets,
   List<ResourceLocation> loot,
   List<ResourceLocation> entities,
   int templates
) {
   public static final StreamCodec<FriendlyByteBuf, StructureInfo> STREAM_CODEC = StreamCodec.of(StructureInfo::write, StructureInfo::read);

   public StructureInfo {
      biomes = dev.lorp.tei.core.IdLists.share(biomes);
      dimensions = dev.lorp.tei.core.IdLists.share(dimensions);
      loot = dev.lorp.tei.core.IdLists.share(loot);
      entities = dev.lorp.tei.core.IdLists.share(entities);
   }

   private static void write(FriendlyByteBuf buf, StructureInfo s) {
      buf.writeResourceLocation(s.id);
      buf.writeResourceLocation(s.type);
      buf.writeUtf(s.step);
      buf.writeUtf(s.terrain);
      writeIds(buf, s.biomes);
      writeIds(buf, s.dimensions);
      buf.writeVarInt(s.sets.size());

      for (StructureInfo.SetInfo set : s.sets) {
         StructureInfo.SetInfo.write(buf, set);
      }

      writeIds(buf, s.loot);
      writeIds(buf, s.entities);
      buf.writeVarInt(s.templates);
   }

   private static StructureInfo read(FriendlyByteBuf buf) {
      ResourceLocation id = buf.readResourceLocation();
      ResourceLocation type = buf.readResourceLocation();
      String step = buf.readUtf();
      String terrain = buf.readUtf();
      List<ResourceLocation> biomes = readIds(buf);
      List<ResourceLocation> dims = readIds(buf);
      int n = buf.readVarInt();
      List<StructureInfo.SetInfo> sets = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         sets.add(StructureInfo.SetInfo.read(buf));
      }

      return new StructureInfo(id, type, step, terrain, biomes, dims, sets, readIds(buf), readIds(buf), buf.readVarInt());
   }

   private static void writeIds(FriendlyByteBuf buf, List<ResourceLocation> ids) {
      buf.writeVarInt(ids.size());

      for (ResourceLocation id : ids) {
         buf.writeResourceLocation(id);
      }
   }

   private static List<ResourceLocation> readIds(FriendlyByteBuf buf) {
      int n = buf.readVarInt();
      List<ResourceLocation> out = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         out.add(buf.readResourceLocation());
      }

      return out;
   }

   public static record SetInfo(ResourceLocation set, ResourceLocation placement, int a, int b, int c, String spread, float frequency, int weight, int total) {
      static void write(FriendlyByteBuf buf, StructureInfo.SetInfo s) {
         buf.writeResourceLocation(s.set);
         buf.writeResourceLocation(s.placement);
         buf.writeVarInt(s.a);
         buf.writeVarInt(s.b);
         buf.writeVarInt(s.c);
         buf.writeUtf(s.spread);
         buf.writeFloat(s.frequency);
         buf.writeVarInt(s.weight);
         buf.writeVarInt(s.total);
      }

      static StructureInfo.SetInfo read(FriendlyByteBuf buf) {
         return new StructureInfo.SetInfo(
            buf.readResourceLocation(),
            buf.readResourceLocation(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readUtf(),
            buf.readFloat(),
            buf.readVarInt(),
            buf.readVarInt()
         );
      }
   }
}
