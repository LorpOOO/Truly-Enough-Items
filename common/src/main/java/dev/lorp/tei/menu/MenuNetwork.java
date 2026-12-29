package dev.lorp.tei.menu;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiMenus;
import dev.lorp.tei.loot.LootAnalyzer;
import dev.lorp.tei.loot.LootInfo;
import dev.lorp.tei.platform.Net;
import dev.lorp.tei.platform.ServerHooks;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;

public final class MenuNetwork {
   public static final String FOLDER = "menu";
   public static final String MULTIBLOCK = "multiblock";
   private static final Gson GSON = new GsonBuilder().create();
   private static volatile Map<ResourceLocation, JsonObject> files = Map.of();
   private static MenuNetwork.MenusPayload cached;
   private static Map<ResourceLocation, JsonObject> cachedFiles;
   private static Object cachedRegistries;

   private MenuNetwork() {
   }

   public static void init() {
      ServerHooks.RELOAD_LISTENERS.add(registries -> new MenuNetwork.Loader());
      ServerHooks.DATAPACK_SYNC.add(MenuNetwork::onDatapackSync);
      ServerHooks.STOPPED.add(server -> clearCache());
      Net.toClient(
         MenuNetwork.MenusPayload.TYPE,
         MenuNetwork.MenusPayload.CODEC,
         "1",
         (payload, ctx) -> ctx.enqueueWork(() -> TeiMenus.receive(payload.files()))
      );
   }

   private static synchronized void clearCache() {
      cached = null;
      cachedFiles = null;
      cachedRegistries = null;
   }

   private static void onDatapackSync(MinecraftServer server, List<ServerPlayer> players) {
      List<ServerPlayer> targets = players.stream().filter(p -> Net.hasChannel(p, MenuNetwork.MenusPayload.TYPE)).toList();
      if (targets.isEmpty()) {
         return;
      }

      MenuNetwork.MenusPayload payload = payload(server);
      for (ServerPlayer p : targets) {
         Net.sendToPlayer(p, payload);
      }
   }

   private static synchronized MenuNetwork.MenusPayload payload(MinecraftServer server) {
      Map<ResourceLocation, JsonObject> current = files;
      Object registries = server.reloadableRegistries();
      if (cached != null && cachedFiles == current && cachedRegistries == registries) {
         return cached;
      }

      cached = new MenuNetwork.MenusPayload(
         resolve(
            current,
            server.reloadableRegistries(),
            id -> server.getStructureManager().get(id).map(t -> t.save(new CompoundTag()))
         )
      );
      cachedFiles = current;
      cachedRegistries = registries;
      return cached;
   }

   public static List<String> read(ResourceManager resources, ReloadableServerRegistries.Holder loot) {
      Map<ResourceLocation, JsonElement> found = new TreeMap<>();
      SimpleJsonResourceReloadListener.scanDirectory(resources, FOLDER, GSON, found);
      Map<ResourceLocation, JsonObject> current = new TreeMap<>();
      found.forEach((id, json) -> {
         if (json.isJsonObject()) {
            current.put(id, json.getAsJsonObject());
         }
      });
      return resolve(current, loot, id -> structure(resources, id));
   }

   private static Optional<CompoundTag> structure(ResourceManager resources, ResourceLocation id) {
      return resources.getResource(id.withPath(p -> "structure/" + p + ".nbt")).map(r -> {
         try (InputStream in = r.open()) {
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
         } catch (IOException e) {
            throw new UncheckedIOException(e);
         }
      });
   }

   private static List<String> resolve(
      Map<ResourceLocation, JsonObject> current, ReloadableServerRegistries.Holder loot, Function<ResourceLocation, Optional<CompoundTag>> structures
   ) {
      List<String> out = new ArrayList<>();
      for (Entry<ResourceLocation, JsonObject> e : current.entrySet()) {
         try {
            JsonObject o = e.getValue().deepCopy();
            String path = e.getKey().getPath();
            int slash = path.indexOf('/');
            String kind = slash > 0 ? path.substring(0, slash) : "other";
            String name = slash > 0 ? path.substring(slash + 1) : path;
            o.addProperty("_kind", kind);
            if (kind.equals(MULTIBLOCK)) {
               o.addProperty("_id", e.getKey().getNamespace() + ":" + name);
               StructurePattern.resolve(structures, o);
               out.add(GSON.toJson(o));
               continue;
            }

            if (!o.has("category")) {
               o.addProperty("category", e.getKey().getNamespace() + ":" + name);
            }

            if (kind.equals("loot_table")) {
               resolveLoot(loot, o);
            }

            out.add(GSON.toJson(o));
         } catch (Throwable t) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Menu {} skipped: {}", e.getKey(), t.toString());
         }
      }

      return List.copyOf(out);
   }

   private static void resolveLoot(ReloadableServerRegistries.Holder loot, JsonObject o) {
      List<ResourceLocation> tables = new ArrayList<>();
      for (JsonElement el : GsonHelper.getAsJsonArray(o, "loot_tables", new JsonArray())) {
         String s = el.getAsString();
         if (s.startsWith("/") && s.endsWith("/") && s.length() > 2) {
            Pattern pattern = Pattern.compile(s.substring(1, s.length() - 1));
            for (ResourceLocation id : LootAnalyzer.tables(loot)) {
               if (pattern.matcher(id.toString()).find() && !tables.contains(id)) {
                  tables.add(id);
               }
            }
         } else {
            ResourceLocation id = ResourceLocation.tryParse(s);
            if (id != null && !tables.contains(id)) {
               tables.add(id);
            }
         }
      }

      if (tables.isEmpty()) {
         return;
      }

      int columns = GsonHelper.getAsInt(o, "columns", 8);
      int most = 0;
      JsonArray recipes = GsonHelper.getAsJsonArray(o, "recipes", new JsonArray());
      for (ResourceLocation table : tables) {
         List<LootInfo.Drop> drops = LootAnalyzer.dropsOf(loot, table);
         if (drops.isEmpty()) {
            continue;
         }

         JsonArray slots = new JsonArray();
         for (LootInfo.Drop d : drops) {
            JsonArray stacks = new JsonArray();
            for (ItemStack st : d.stacks()) {
               stacks.add(BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
            }

            JsonObject slot = new JsonObject();
            slot.add("stacks", stacks);
            String count = d.min() == d.max() ? String.valueOf(d.min()) : d.min() + "-" + d.max();
            slot.addProperty("note", count + "x, " + String.format(Locale.ROOT, "%.1f%%", d.chance() * 100.0F));
            slots.add(slot);
         }

         most = Math.max(most, drops.size());
         JsonObject recipe = new JsonObject();
         recipe.addProperty("id", table.toString());
         recipe.add("slots", slots);
         recipes.add(recipe);
      }

      o.add("recipes", recipes);
      if (!o.has("slots")) {
         JsonArray slots = new JsonArray();
         for (int i = 0; i < most; i++) {
            JsonObject s = new JsonObject();
            s.addProperty("x", i % columns * 18);
            s.addProperty("y", i / columns * 18);
            s.addProperty("role", "output");
            slots.add(s);
         }

         o.add("slots", slots);
         if (!o.has("width")) {
            o.addProperty("width", Math.min(most, columns) * 18);
         }

         if (!o.has("height")) {
            o.addProperty("height", ((most - 1) / columns + 1) * 18);
         }
      }
   }

   private static final class Loader extends SimpleJsonResourceReloadListener {
      Loader() {
         super(GSON, FOLDER);
      }

      protected void apply(Map<ResourceLocation, JsonElement> loaded, ResourceManager manager, ProfilerFiller profiler) {
         Map<ResourceLocation, JsonObject> out = new TreeMap<>();
         for (Entry<ResourceLocation, JsonElement> e : loaded.entrySet()) {
            if (e.getValue().isJsonObject()) {
               out.put(e.getKey(), e.getValue().getAsJsonObject());
            }
         }

         files = Map.copyOf(out);
         TrulyEnoughItems.LOGGER.info("[TEI] Loaded {} menu file(s)", out.size());
      }
   }

   public static record MenusPayload(List<String> files) implements CustomPacketPayload {
      public static final CustomPacketPayload.Type<MenuNetwork.MenusPayload> TYPE = new CustomPacketPayload.Type<>(TrulyEnoughItems.id("menus"));
      public static final StreamCodec<RegistryFriendlyByteBuf, MenuNetwork.MenusPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.stringUtf8(1 << 20).apply(ByteBufCodecs.list()), MenuNetwork.MenusPayload::files, MenuNetwork.MenusPayload::new
      );

      public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}
