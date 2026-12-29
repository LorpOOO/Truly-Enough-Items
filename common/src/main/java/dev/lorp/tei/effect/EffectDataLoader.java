package dev.lorp.tei.effect;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.ServerHooks;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

public final class EffectDataLoader extends SimpleJsonResourceReloadListener {
   public static final String FOLDER = "tei_effects";
   private static final Gson GSON = new GsonBuilder().create();
   private static final Map<ResourceManager, Map<ResourceLocation, JsonElement>> FROM_RECIPES = new WeakHashMap<>();
   private static volatile EffectDataLoader.Data current = EffectDataLoader.Data.EMPTY;
   private static volatile int generation;
   private final Provider registries;

   public static void init() {
      ServerHooks.RELOAD_LISTENERS.add(EffectDataLoader::new);
   }

   public static EffectDataLoader.Data current() {
      return current;
   }

   public static int generation() {
      return generation;
   }

   private EffectDataLoader(Provider registries) {
      super(GSON, "tei_effects");
      this.registries = registries;
   }

   public static void takeFromRecipes(ResourceManager manager, Map<ResourceLocation, JsonElement> recipes) {
      Map<ResourceLocation, JsonElement> taken = new LinkedHashMap<>();
      Iterator<Entry<ResourceLocation, JsonElement>> it = recipes.entrySet().iterator();

      while (it.hasNext()) {
         Entry<ResourceLocation, JsonElement> e = it.next();
         Object var7 = e.getValue();
         if (var7 instanceof JsonObject) {
            JsonObject o = (JsonObject)var7;
            var7 = o.get("type");
            if (var7 instanceof JsonPrimitive) {
               JsonPrimitive p = (JsonPrimitive)var7;
               if (p.isString() && EffectRecipes.isEffectType(p.getAsString())) {
                  taken.put(e.getKey(), o);
                  it.remove();
               }
            }
         }
      }

      synchronized (FROM_RECIPES) {
         FROM_RECIPES.put(manager, taken);
      }
   }

   protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
      Map<ResourceLocation, JsonElement> all = new TreeMap<>(files);
      Map<ResourceLocation, JsonElement> recipes;
      synchronized (FROM_RECIPES) {
         recipes = FROM_RECIPES.remove(manager);
      }

      if (recipes != null) {
         for (Entry<ResourceLocation, JsonElement> e : recipes.entrySet()) {
            ResourceLocation id = all.containsKey(e.getKey()) ? e.getKey().withSuffix("_recipe") : e.getKey();
            all.put(id, e.getValue());
         }
      }

      current = parse(all, this.registries);
      generation++;
      TrulyEnoughItems.LOGGER.debug("[TEI] Loaded {} effect providers and {} potion providers", current.effects().size(), current.potions().size());
   }

   public static EffectDataLoader.Data read(ResourceManager resources, Provider registries) {
      Map<ResourceLocation, JsonElement> files = new TreeMap<>();
      scanDirectory(resources, FOLDER, GSON, files);
      return parse(files, registries);
   }

   private static EffectDataLoader.Data parse(Map<ResourceLocation, JsonElement> all, Provider registries) {
      DynamicOps<JsonElement> ops = Services.PLATFORM.dataOps(registries);
      Codec<Optional<EffectProviderRecipe>> effectCodec = Services.PLATFORM.conditionalCodec(EffectProviderRecipe.CODEC.codec());
      Codec<Optional<PotionProviderRecipe>> potionCodec = Services.PLATFORM.conditionalCodec(PotionProviderRecipe.CODEC.codec());
      List<EffectProviderRecipe> effects = new ArrayList<>();
      List<PotionProviderRecipe> potions = new ArrayList<>();

      for (Entry<ResourceLocation, JsonElement> e : all.entrySet()) {
         ResourceLocation id = e.getKey();
         if (!id.getPath().startsWith("_")) {
            try {
               String var10000;
               label51: {
                  if (e.getValue() instanceof JsonObject o && o.has("type")) {
                     var10000 = o.get("type").getAsString();
                     break label51;
                  }

                  var10000 = "";
               }

               String type = var10000;
               if (type.equals(EffectRecipes.EFFECT_PROVIDER.toString())) {
                  ((Optional<EffectProviderRecipe>)effectCodec.parse(ops, e.getValue()).getOrThrow()).ifPresent(effects::add);
               } else if (type.equals(EffectRecipes.POTION_PROVIDER.toString())) {
                  ((Optional<PotionProviderRecipe>)potionCodec.parse(ops, e.getValue()).getOrThrow()).ifPresent(potions::add);
               } else {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Effect data {} has an unknown type '{}'", id, type);
               }
            } catch (Throwable var18) {
               TrulyEnoughItems.LOGGER.error("[TEI] Couldn't load effect data {}: {}", id, var18.toString());
            }
         }
      }

      return new EffectDataLoader.Data(List.copyOf(effects), List.copyOf(potions));
   }

   public static record Data(List<EffectProviderRecipe> effects, List<PotionProviderRecipe> potions) {
      public static final EffectDataLoader.Data EMPTY = new EffectDataLoader.Data(List.of(), List.of());
   }
}
