package dev.lorp.tei.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.lorp.tei.TrulyEnoughItems;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class TeiAliases {
   private static final Gson GSON = new Gson();
   private static final List<TeiAliases.Entry> ENTRIES = new ArrayList<>();
   private static volatile Map<Item, List<TeiAliases.Alias>> resolved;
   private static volatile int version;

   private TeiAliases() {
   }

   public static int version() {
      return version;
   }

   public static synchronized void clearSource(String source) {
      if (ENTRIES.removeIf(e -> e.source.equals(source))) {
         changed();
      }
   }

   public static synchronized void add(String source, Supplier<List<ItemStack>> stacks, List<String> keys) {
      if (!keys.isEmpty()) {
         ENTRIES.add(new TeiAliases.Entry(source, stacks, List.copyOf(keys)));
         changed();
      }
   }

   private static void changed() {
      resolved = null;
      version++;
   }

   public static void invalidate() {
      changed();
   }

   public static Map<Item, List<TeiAliases.Alias>> resolved() {
      Map<Item, List<TeiAliases.Alias>> r = resolved;
      if (r != null) {
         return r;
      } else {
         List<TeiAliases.Entry> copy;
         synchronized (TeiAliases.class) {
            copy = List.copyOf(ENTRIES);
         }

         Map<Item, List<TeiAliases.Alias>> out = new HashMap<>();

         for (TeiAliases.Entry e : copy) {
            List<ItemStack> stacks;
            try {
               stacks = e.stacks.get();
            } catch (Throwable var12) {
               continue;
            }

            for (String key : e.keys) {
               String text = (I18n.exists(key) ? I18n.get(key, new Object[0]) : key).toLowerCase(Locale.ROOT);
               if (!text.isBlank()) {
                  for (ItemStack s : stacks) {
                     if (s != null && !s.isEmpty()) {
                        out.computeIfAbsent(s.getItem(), k -> new ArrayList<>()).add(new TeiAliases.Alias(s.copyWithCount(1), text));
                     }
                  }
               }
            }
         }

         resolved = out;
         return out;
      }
   }

   public static List<String> of(ItemStack stack) {
      List<TeiAliases.Alias> list = resolved().get(stack.getItem());
      if (list == null) {
         return List.of();
      } else {
         List<String> out = new ArrayList<>(2);

         for (TeiAliases.Alias a : list) {
            if (a.stack.getComponentsPatch().isEmpty() || dev.lorp.tei.core.StackIdentity.same(a.stack, stack)) {
               out.add(a.text);
            }
         }

         return out;
      }
   }

   private static List<JsonElement> arrayOrSingleton(JsonObject json, String key) {
      List<JsonElement> out = new ArrayList<>();
      if (GsonHelper.isArrayNode(json, key)) {
         json.getAsJsonArray(key).forEach(out::add);
      } else if (json.has(key)) {
         out.add(json.get(key));
      }

      return out;
   }

   private static List<ItemStack> deserialize(List<JsonElement> stacks) {
      List<ItemStack> out = new ArrayList<>();

      for (JsonElement el : stacks) {
         try {
            EmiIngredient ing = EmiIngredientSerializer.getDeserialized(el);

            for (EmiStack es : ing.getEmiStacks()) {
               ItemStack is = es.getItemStack();
               if (!is.isEmpty()) {
                  out.add(is);
               }
            }
         } catch (Throwable var8) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Bad alias stack {}", el, var8);
         }
      }

      return out;
   }

   public static record Alias(ItemStack stack, String text) {
   }

   private static record Entry(String source, Supplier<List<ItemStack>> stacks, List<String> keys) {
   }

   public static final class Loader extends SimplePreparableReloadListener<List<TeiAliases.Entry>> {
      protected List<TeiAliases.Entry> prepare(ResourceManager manager, ProfilerFiller profiler) {
         List<TeiAliases.Entry> out = new ArrayList<>();

         for (ResourceLocation id : manager.listResources("aliases", rl -> rl.getPath().endsWith(".json")).keySet()) {
            if (id.getNamespace().equals("emi") || id.getNamespace().equals("tei")) {
               for (Resource resource : manager.getResourceStack(id)) {
                  try (Reader reader = resource.openAsReader()) {
                     JsonObject json = (JsonObject)GsonHelper.fromJson(TeiAliases.GSON, reader, JsonObject.class);
                     if (json != null && GsonHelper.isArrayNode(json, "aliases")) {
                        for (JsonElement el : json.getAsJsonArray("aliases")) {
                           if (el.isJsonObject()) {
                              JsonObject obj = el.getAsJsonObject();
                              List<JsonElement> stacks = TeiAliases.arrayOrSingleton(obj, "stacks");
                              List<String> keys = TeiAliases.arrayOrSingleton(obj, "text").stream().<String>map(JsonElement::getAsString).toList();
                              out.add(new TeiAliases.Entry("data", () -> TeiAliases.deserialize(stacks), keys));
                           }
                        }
                     }
                  } catch (Exception var17) {
                     TrulyEnoughItems.LOGGER.error("[TEI] Error loading aliases {}", id, var17);
                  }
               }
            }
         }

         return out;
      }

      protected void apply(List<TeiAliases.Entry> loaded, ResourceManager manager, ProfilerFiller profiler) {
         synchronized (TeiAliases.class) {
            TeiAliases.ENTRIES.removeIf(e -> e.source.equals("data"));
            TeiAliases.ENTRIES.addAll(loaded);
            TeiAliases.changed();
         }
      }
   }
}
