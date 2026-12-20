package dev.lorp.tei.plugin.external;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiWorldInteractionRecipe;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.lorp.tei.TrulyEnoughItems;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

final class WidgetDataLoaders {
   private static final Gson GSON = new Gson();

   private WidgetDataLoaders() {
   }

   private static void forEachJson(String path, BiConsumer<JsonObject, ResourceLocation> consumer) {
      ResourceManager manager;
      try {
         manager = Minecraft.getInstance().getResourceManager();
      } catch (Throwable var11) {
         return;
      }

      for (ResourceLocation id : manager.listResources(path, i -> i.getPath().endsWith(".json")).keySet()) {
         if (id.getNamespace().equals("emi") || id.getNamespace().equals("tei")) {
            for (Resource resource : manager.getResourceStack(id)) {
               try (Reader reader = resource.openAsReader()) {
                  JsonObject json = (JsonObject)GsonHelper.fromJson(GSON, reader, JsonObject.class);
                  if (json != null) {
                     consumer.accept(json, id);
                  }
               } catch (Throwable var13) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Error loading EMI data {}: {}", id, var13.toString());
               }
            }
         }
      }
   }

   private static Stream<JsonElement> arrayOrSingleton(JsonObject json, String key) {
      if (GsonHelper.isArrayNode(json, key)) {
         return StreamSupport.stream(json.getAsJsonArray(key).spliterator(), false);
      } else {
         return json.has(key) ? Stream.of(json.get(key)) : Stream.empty();
      }
   }

   static List<EmiRecipe> additions() {
      List<EmiRecipe> list = new ArrayList<>();
      forEachJson(
         "recipe/additions",
         (json, oid) -> {
            String type = GsonHelper.getAsString(json, "type", "");
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("emi", "/generated/" + oid.getPath());

            try {
               if (type.equals("emi:info")) {
                  list.add(
                     new EmiInfoRecipe(
                        arrayOrSingleton(json, "stacks").map(EmiIngredientSerializer::getDeserialized).toList(),
                        arrayOrSingleton(json, "text").<Component>map(tx -> Component.translatable(tx.getAsString())).toList(),
                        id
                     )
                  );
               } else if (type.equals("emi:world_interaction")) {
                  EmiWorldInteractionRecipe.Builder builder = EmiWorldInteractionRecipe.builder();
                  arrayOrSingleton(json, "left").map(EmiIngredientSerializer::getDeserialized).forEach(builder::leftInput);
                  arrayOrSingleton(json, "right").map(EmiIngredientSerializer::getDeserialized).forEach(i -> builder.rightInput(i, false));
                  arrayOrSingleton(json, "output")
                     .map(EmiIngredientSerializer::getDeserialized)
                     .filter(i -> !i.isEmpty())
                     .forEach(i -> builder.output(i.getEmiStacks().get(0)));
                  builder.id(id);
                  list.add(builder.build());
               }
            } catch (Throwable var6) {
               TrulyEnoughItems.LOGGER.warn("[TEI] Invalid EMI recipe addition {}: {}", oid, var6.toString());
            }
         }
      );
      return list;
   }

   static List<Predicate<EmiRecipe>> filters() {
      List<Predicate<EmiRecipe>> list = new ArrayList<>();
      forEachJson("recipe/filters", (json, oid) -> {
         for (JsonElement el : GsonHelper.getAsJsonArray(json, "filters", new JsonArray())) {
            if (el.isJsonObject()) {
               JsonObject obj = el.getAsJsonObject();
               List<Predicate<EmiRecipe>> predicates = new ArrayList<>();

               try {
                  if (GsonHelper.isStringValue(obj, "id")) {
                     Predicate<String> m = matcher(GsonHelper.getAsString(obj, "id"));
                     predicates.add(r -> m.test(r.getId() == null ? "null" : r.getId().toString()));
                  }

                  if (GsonHelper.isStringValue(obj, "category")) {
                     Predicate<String> m = matcher(GsonHelper.getAsString(obj, "category"));
                     predicates.add(r -> m.test(r.getCategory().getId().toString()));
                  }
               } catch (Throwable var9) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Invalid EMI recipe filter in {}: {}", oid, var9.toString());
                  continue;
               }

               if (!predicates.isEmpty()) {
                  list.add(r -> {
                     for (Predicate<EmiRecipe> p : predicates) {
                        if (!p.test(r)) {
                           return false;
                        }
                     }

                     return true;
                  });
               }
            }
         }
      });
      return list;
   }

   private static Predicate<String> matcher(String id) {
      if (id.length() > 1 && id.startsWith("/") && id.endsWith("/")) {
         Pattern pat = Pattern.compile(id.substring(1, id.length() - 1));
         java.util.concurrent.atomic.AtomicBoolean tooSlow = new java.util.concurrent.atomic.AtomicBoolean();
         return s -> {
            if (tooSlow.get()) {
               return false;
            } else {
               Boolean found = dev.lorp.tei.core.SearchIndex.boundedFind(pat, s);
               if (found == null) {
                  if (!tooSlow.getAndSet(true)) {
                     TrulyEnoughItems.LOGGER.warn("[TEI] EMI recipe filter regex /{}/ is too expensive and was stopped", pat.pattern());
                  }

                  return false;
               } else {
                  return found;
               }
            }
         };
      } else {
         return id::equals;
      }
   }
}
