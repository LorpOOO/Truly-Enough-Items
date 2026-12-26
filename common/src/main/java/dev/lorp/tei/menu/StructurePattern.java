package dev.lorp.tei.menu;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class StructurePattern {
   private static final char FIRST_KEY = '\uE000';
   private static final char LAST_KEY = '\uF8FF';

   private StructurePattern() {
   }

   static void resolve(MinecraftServer server, JsonObject o) {
      if (o.has("structure")) {
         ResourceLocation id = ResourceLocation.parse(GsonHelper.getAsString(o, "structure"));
         CompoundTag saved = server.getStructureManager()
            .get(id)
            .orElseThrow(() -> new IllegalArgumentException("structure \"" + id + "\" was not found"))
            .save(new CompoundTag());
         o.remove("structure");
         write(saved, o);
      }

      for (JsonElement v : GsonHelper.getAsJsonArray(o, "variants", new JsonArray())) {
         resolve(server, v.getAsJsonObject());
      }
   }

   static void write(CompoundTag saved, JsonObject o) {
      HolderGetter<Block> blocks = BuiltInRegistries.BLOCK.asLookup();
      ListTag palette = saved.contains("palettes", Tag.TAG_LIST) ? saved.getList("palettes", Tag.TAG_LIST).getList(0) : saved.getList("palette", Tag.TAG_COMPOUND);
      JsonObject replace = GsonHelper.getAsJsonObject(o, "replace", new JsonObject());
      JsonObject mapping = new JsonObject();
      Map<Integer, String> keys = new HashMap<>();

      for (int i = 0; i < palette.size(); i++) {
         BlockState st = NbtUtils.readBlockState(blocks, palette.getCompound(i));
         if (!st.isAir() && !st.is(Blocks.STRUCTURE_VOID) && !st.is(Blocks.JIGSAW) && !st.is(Blocks.STRUCTURE_BLOCK)) {
            if (FIRST_KEY + i > LAST_KEY) {
               throw new IllegalArgumentException("structure has too many different blocks");
            }

            String key = String.valueOf((char)(FIRST_KEY + i));
            String text = BlockStateParser.serialize(st);
            String name = BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString();
            keys.put(i, key);
            mapping.add(key, replace.has(text) ? replace.get(text) : replace.has(name) ? replace.get(name) : new com.google.gson.JsonPrimitive(text));
         }
      }

      JsonObject pattern = new JsonObject();
      for (Tag t : saved.getList("blocks", Tag.TAG_COMPOUND)) {
         CompoundTag b = (CompoundTag)t;
         String key = keys.get(b.getInt("state"));
         if (key != null) {
            if (!pattern.has(key)) {
               pattern.add(key, new JsonArray());
            }

            ListTag pos = b.getList("pos", Tag.TAG_INT);
            JsonArray at = new JsonArray();
            List.of(pos.getInt(0), pos.getInt(1), pos.getInt(2)).forEach(at::add);
            pattern.getAsJsonArray(key).add(at);
         }
      }

      o.remove("replace");
      o.remove("pattern");
      o.add("mapping", mapping);
      o.add("sparse_pattern", pattern);
   }
}
