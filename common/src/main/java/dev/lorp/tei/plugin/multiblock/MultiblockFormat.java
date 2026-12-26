package dev.lorp.tei.plugin.multiblock;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.lorp.tei.api.TeiMenus;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

final class MultiblockFormat {
   private static final int MAX_CELLS = 32768;
   private static final int MAX_STATES = 64;
   private static final char CENTER = '0';

   private MultiblockFormat() {
   }

   record Blocks(Map<BlockPos, MultiblockShape.Cell> cells, @Nullable BlockPos center, ItemStack controller) {
   }

   static List<MultiblockShape> shapes(ResourceLocation id, JsonObject o, @Nullable Component fallbackTitle, ItemStack fallbackController) {
      List<MultiblockShape> out = new ArrayList<>();
      List<JsonObject> variants = new ArrayList<>();
      if (o.has("variants")) {
         for (JsonElement e : GsonHelper.getAsJsonArray(o, "variants")) {
            JsonObject v = o.deepCopy();
            v.remove("variants");
            for (Entry<String, JsonElement> field : e.getAsJsonObject().entrySet()) {
               if (field.getKey().equals("mapping") && v.has("mapping")) {
                  JsonObject mapping = v.getAsJsonObject("mapping");
                  field.getValue().getAsJsonObject().entrySet().forEach(m -> mapping.add(m.getKey(), m.getValue()));
               } else {
                  v.add(field.getKey(), field.getValue());
               }
            }

            for (String key : new String[]{"pattern", "sparse_pattern"}) {
               if (e.getAsJsonObject().has(key)) {
                  v.remove(key.equals("pattern") ? "sparse_pattern" : "pattern");
               }
            }

            variants.add(v);
         }
      } else {
         variants.add(o);
      }

      for (JsonObject v : variants) {
         MultiblockFormat.Blocks b = blocks(v);
         ItemStack controller = v.has("controller") ? TeiMenus.stacks(v.get("controller")).stream().findFirst().orElse(ItemStack.EMPTY) : b.controller();
         if (controller.isEmpty()) {
            controller = fallbackController.isEmpty() ? MultiblockShape.guessController(b.cells(), b.center()) : fallbackController;
         }

         Component title = v.has("title") ? TeiMenus.text(v.get("title")) : fallbackTitle;
         out.add(
            new MultiblockShape(
               id,
               title != null ? title : controller.isEmpty() ? Component.literal(words(id.getPath())) : controller.getHoverName(),
               controller,
               b.cells(),
               v.has("label") ? TeiMenus.text(v.get("label")) : null,
               texts(v.get("text")),
               view(v),
               null
            )
         );
      }

      return out;
   }

   static MultiblockShape.View view(JsonObject o) {
      JsonObject v = GsonHelper.getAsJsonObject(o, "view", new JsonObject());
      return new MultiblockShape.View(
         GsonHelper.getAsFloat(v, "yaw", MultiblockShape.View.DEFAULT.yaw()),
         Math.max(-90.0F, Math.min(90.0F, GsonHelper.getAsFloat(v, "pitch", MultiblockShape.View.DEFAULT.pitch()))),
         Math.max(MultiblockScene.MIN_ZOOM, Math.min(MultiblockScene.MAX_ZOOM, GsonHelper.getAsFloat(v, "zoom", MultiblockShape.View.DEFAULT.zoom())))
      );
   }

   static String words(String path) {
      String name = path.substring(path.lastIndexOf('/') + 1).replace('_', ' ').trim();
      return name.isEmpty() ? path : name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
   }

   static MultiblockFormat.Blocks blocks(JsonObject o) {
      Map<Character, MultiblockShape.Cell> mapping = new LinkedHashMap<>();
      ItemStack controller = ItemStack.EMPTY;

      for (Entry<String, JsonElement> e : GsonHelper.getAsJsonObject(o, "mapping", new JsonObject()).entrySet()) {
         if (e.getKey().length() != 1) {
            throw new IllegalArgumentException("mapping key \"" + e.getKey() + "\" must be one character");
         }

         MultiblockShape.Cell cell = cell(e.getValue());
         mapping.put(e.getKey().charAt(0), cell);
         if (cell != null && e.getValue().isJsonObject() && GsonHelper.getAsBoolean(e.getValue().getAsJsonObject(), "controller", false) && !cell.items().isEmpty()) {
            controller = cell.items().getFirst();
         }
      }

      Map<BlockPos, MultiblockShape.Cell> cells = new LinkedHashMap<>();
      BlockPos[] center = new BlockPos[1];
      if (o.has("pattern") == o.has("sparse_pattern")) {
         throw new IllegalArgumentException("needs either \"pattern\" or \"sparse_pattern\"");
      }

      if (o.has("pattern")) {
         JsonArray layers = GsonHelper.getAsJsonArray(o, "pattern");
         if (!layers.isEmpty() && layers.get(0).isJsonPrimitive()) {
            JsonArray only = new JsonArray();
            only.add(layers);
            layers = only;
         }

         for (int l = 0; l < layers.size(); l++) {
            JsonArray rows = layers.get(l).getAsJsonArray();
            int y = layers.size() - 1 - l;
            for (int x = 0; x < rows.size(); x++) {
               String row = rows.get(x).getAsString();
               for (int z = 0; z < row.length(); z++) {
                  put(cells, mapping, row.charAt(z), new BlockPos(x, y, z), center);
               }
            }
         }
      } else {
         for (Entry<String, JsonElement> e : GsonHelper.getAsJsonObject(o, "sparse_pattern").entrySet()) {
            if (e.getKey().length() != 1) {
               throw new IllegalArgumentException("sparse_pattern key \"" + e.getKey() + "\" must be one character");
            }

            for (JsonElement p : e.getValue().getAsJsonArray()) {
               JsonArray at = p.getAsJsonArray();
               put(cells, mapping, e.getKey().charAt(0), new BlockPos(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()), center);
            }
         }
      }

      if (cells.isEmpty()) {
         throw new IllegalArgumentException("has no blocks to show");
      }

      return new MultiblockFormat.Blocks(cells, center[0], controller);
   }

   private static void put(
      Map<BlockPos, MultiblockShape.Cell> cells, Map<Character, MultiblockShape.Cell> mapping, char c, BlockPos pos, BlockPos[] center
   ) {
      if (c == CENTER) {
         center[0] = pos;
      }

      if (!mapping.containsKey(c)) {
         if (c == CENTER || c == '_' || c == ' ') {
            return;
         }

         throw new IllegalArgumentException("character '" + c + "' is not in \"mapping\"");
      }

      MultiblockShape.Cell cell = mapping.get(c);
      if (cell != null) {
         cells.put(pos, cell);
         if (cells.size() > MAX_CELLS) {
            throw new IllegalArgumentException("has more than " + MAX_CELLS + " blocks");
         }
      }
   }

   @Nullable
   private static MultiblockShape.Cell cell(JsonElement el) {
      JsonObject o = el.isJsonObject() ? el.getAsJsonObject() : null;
      Set<BlockState> states = new LinkedHashSet<>();
      JsonElement blocks = o != null ? o.get("block") : el;
      if (blocks != null && blocks.isJsonArray()) {
         blocks.getAsJsonArray().forEach(b -> states.addAll(states(b.getAsString())));
      } else if (blocks != null) {
         states.addAll(states(blocks.getAsString()));
      }

      states.removeIf(BlockState::isAir);
      if (states.isEmpty()) {
         return null;
      }

      List<BlockState> shown = List.copyOf(states).subList(0, Math.min(MAX_STATES, states.size()));
      if (o == null) {
         return MultiblockShape.Cell.of(shown);
      }

      List<ItemStack> items = o.has("item") ? List.copyOf(TeiMenus.stacks(o.get("item"))) : MultiblockShape.itemsOf(shown);
      List<Component> accepts = texts(o.get("accepts"));
      return new MultiblockShape.Cell(
         shown, items, texts(o.get("text")), accepts, o.has("color") ? color(o.get("color")) : accepts.isEmpty() ? MultiblockShape.Cell.NO_COLOR : MultiblockScene.MIXED_COLOR
      );
   }

   private static int color(JsonElement el) {
      String s = el.getAsString();
      return (s.startsWith("#") ? Integer.parseInt(s.substring(1), 16) : Integer.decode(s)) & 0xFFFFFF;
   }

   static List<Component> texts(@Nullable JsonElement el) {
      if (el == null || el.isJsonNull()) {
         return List.of();
      }

      List<Component> out = new ArrayList<>();
      if (el.isJsonArray()) {
         el.getAsJsonArray().forEach(e -> out.add(TeiMenus.text(e)));
      } else {
         out.add(TeiMenus.text(el));
      }

      return List.copyOf(out);
   }

   static Collection<BlockState> states(String text) {
      String s = text.trim();
      if (s.equals("ANY") || s.equals("AIR")) {
         return List.of();
      }

      try {
         return BlockStateParser.parseForTesting(BuiltInRegistries.BLOCK.asLookup(), s, true)
            .map(block -> List.of(block.blockState()), tag -> {
               List<BlockState> out = new ArrayList<>();
               for (Holder<Block> h : tag.tag()) {
                  BlockState st = withProperties(h.value().defaultBlockState(), tag.vagueProperties());
                  if (st != null) {
                     out.add(st);
                  }
               }

               return out;
            });
      } catch (CommandSyntaxException e) {
         throw new IllegalArgumentException("block \"" + s + "\": " + e.getMessage());
      }
   }

   @Nullable
   private static BlockState withProperties(BlockState state, Map<String, String> properties) {
      BlockState st = state;
      for (Entry<String, String> e : properties.entrySet()) {
         Property<?> p = st.getBlock().getStateDefinition().getProperty(e.getKey());
         st = p == null ? null : with(st, p, e.getValue());
         if (st == null) {
            return null;
         }
      }

      return st;
   }

   @Nullable
   private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
      return property.getValue(value).map(v -> state.setValue(property, v)).orElse(null);
   }
}
