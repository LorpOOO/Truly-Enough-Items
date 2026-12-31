package dev.lorp.tei.lootview.display;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.compatibility.common.GenericUtils;
import dev.lorp.tei.lootview.configuration.LootViewConfig;
import dev.lorp.tei.lootview.configuration.LootCategory;
import dev.lorp.tei.lootview.display.BlockLootRecipe;
import dev.lorp.tei.lootview.display.EntityLootRecipe;
import dev.lorp.tei.lootview.display.GameplayLootRecipe;
import dev.lorp.tei.lootview.display.TradeLootRecipe;
import dev.lorp.tei.lootview.manager.LootClientRegistry;
import dev.lorp.tei.lootview.manager.LootCommonRegistry;
import dev.lorp.tei.lootview.manager.PluginManager;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import dev.lorp.tei.lootview.network.LootType;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Function;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

@EmiEntrypoint
public class LootRecipePlugin implements EmiPlugin {
   private static final Logger LOGGER = LogUtils.getLogger();

   @Override
   public void register(EmiRegistry emiRegistry) {
      GenericUtils.register(emiRegistry, this::registerData);
   }

   private static byte[] cachedData;
   private static java.lang.ref.WeakReference<ClientLevel> cachedLevel;
   private static LootViewConfig cachedConfig;
   private static List<Object[]> cachedCalls;
   private static java.util.Set<EntityType<?>> cachedMobs = java.util.Set.of();

   public static synchronized void clearCache() {
      cachedData = null;
      cachedLevel = null;
      cachedConfig = null;
      cachedCalls = null;
      cachedMobs = java.util.Set.of();
   }

   private void registerData(EmiRegistry registry, byte[] fullCompressedData) {
      ClientLevel lvl = Minecraft.getInstance().level;
      LootViewConfig cfg = PluginManager.getInstance().commonRegistry.getConfiguration();
      List<Object[]> calls;
      synchronized (LootRecipePlugin.class) {
         calls = cachedData == fullCompressedData && cachedLevel != null && cachedLevel.get() == lvl && cachedConfig == cfg ? cachedCalls : null;
      }

      if (calls != null && lvl != null) {
         for (Object[] c : calls) {
            try {
               ((Method)c[0]).invoke(registry, (Object[])c[1]);
            } catch (ReflectiveOperationException e) {
               LOGGER.warn("Replaying cached loot registration failed: {}", e.toString());
            }
         }

         listMobs(registry, cachedMobs);

         return;
      }

      List<Object[]> recorded = new ArrayList<>();
      EmiRegistry recording = (EmiRegistry)Proxy.newProxyInstance(EmiRegistry.class.getClassLoader(), new Class<?>[]{EmiRegistry.class}, (px, m, a) -> {
         if (m.getDeclaringClass() == Object.class) {
            return m.invoke(registry, a);
         }

         String n = m.getName();
         if (n.equals("addCategory") || n.equals("addRecipe") || n.equals("addWorkstation")) {
            recorded.add(new Object[]{m, a == null ? new Object[0] : a.clone()});
         }

         try {
            return m.invoke(registry, a);
         } catch (InvocationTargetException e) {
            throw e.getCause();
         }
      });
      java.util.Set<EntityType<?>> mobs = new java.util.LinkedHashSet<>();
      this.registerDataUncached(recording, fullCompressedData, mobs);
      listMobs(registry, mobs);
      if (lvl != null) {
         synchronized (LootRecipePlugin.class) {
            cachedData = fullCompressedData;
            cachedLevel = new java.lang.ref.WeakReference<>(lvl);
            cachedConfig = cfg;
            cachedCalls = List.copyOf(recorded);
            cachedMobs = mobs;
         }
      }
   }

   private static void listMobs(EmiRegistry registry, java.util.Set<EntityType<?>> mobs) {
      mobs.stream()
         .sorted(java.util.Comparator.comparing(t -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t)))
         .forEach(t -> registry.addEmiStack(EmiStack.of(dev.lorp.tei.client.MobIngredients.stack(t))));
   }

   private void registerDataUncached(EmiRegistry registry, byte[] fullCompressedData, java.util.Set<EntityType<?>> mobs) {
      LootClientRegistry clientRegistry = PluginManager.getInstance().clientRegistry;
      LootCommonRegistry commonRegistry = PluginManager.getInstance().commonRegistry;
      LootViewConfig config = commonRegistry.getConfiguration();
      ClientLevel level = Minecraft.getInstance().level;
      LOGGER.info("Adding loot information to EMI");
      if (level != null) {
         Map<LootCategory<Block>, EmiRecipeCategory> blockCategories = config.blockCategories.stream().collect(getCollector());
         Map<LootCategory<EntityType<?>>, EmiRecipeCategory> entityCategories = config.entityCategories.stream().collect(getCollector());
         Map<LootCategory<ResourceLocation>, EmiRecipeCategory> gameplayCategories = config.gameplayCategories.stream().collect(getCollector());
         Map<LootCategory<ResourceLocation>, EmiRecipeCategory> tradeCategories = config.tradeCategories.stream().collect(getCollector());
         blockCategories.values().forEach(registry::addCategory);
         entityCategories.values().forEach(registry::addCategory);
         gameplayCategories.values().forEach(registry::addCategory);
         tradeCategories.values().forEach(registry::addCategory);
         GenericUtils.processData(
            level,
            clientRegistry,
            config,
            fullCompressedData,
            (node, location, block, outputs) -> addRecipe(
                  registry, blockCategories, block, category -> new BlockLootRecipe(category, location, block, node, outputs)
               ),
            (node, location, entity, outputs) -> {
               if (addRecipe(registry, entityCategories, entity, category -> new EntityLootRecipe(category, location, entity, node, outputs))) {
                  mobs.add(entity);
               }
            },
            (node, location, type, outputs) -> {
               if (gameplayCategories.keySet().stream().anyMatch(c -> c.validate(location))) {
                  addRecipe(registry, gameplayCategories, location, category -> new GameplayLootRecipe(category, location, node, outputs));
                  return;
               }

               Entry<? extends LootCategory<?>, EmiRecipeCategory> tab = tab(LootType.tab(type, location), blockCategories, entityCategories, gameplayCategories);
               tab = tab != null ? tab : tab(LootType.CHESTS, gameplayCategories);
               if (tab != null && !tab.getKey().isHidden()) {
                  registry.addRecipe(new GameplayLootRecipe(tab.getValue(), location, node, outputs));
               }
            },
            (tradeEntry, location, profession, inputs, outputs) -> addRecipe(
                  registry, tradeCategories, location, category -> new TradeLootRecipe(category, location, profession, tradeEntry, inputs, outputs)
               ),
            (tradeEntry, location, inputs, outputs) -> addRecipe(
                  registry, tradeCategories, location, category -> new TradeLootRecipe(category, location, null, tradeEntry, inputs, outputs)
               )
         );
      } else {
         LOGGER.warn("EMI integration was not loaded! Level is null!");
      }
   }

   @Nullable
   @SafeVarargs
   private static Entry<? extends LootCategory<?>, EmiRecipeCategory> tab(
      ResourceLocation key, Map<? extends LootCategory<?>, EmiRecipeCategory>... tabs
   ) {
      for (Map<? extends LootCategory<?>, EmiRecipeCategory> map : tabs) {
         for (Entry<? extends LootCategory<?>, EmiRecipeCategory> e : map.entrySet()) {
            if (e.getKey().getKey().equals(key)) {
               return e;
            }
         }
      }

      return null;
   }

   private static <T, U extends EmiRecipe> boolean addRecipe(
      EmiRegistry registry, Map<LootCategory<T>, EmiRecipeCategory> categories, T object, Function<EmiRecipeCategory, U> supplier
   ) {
      Entry<LootCategory<T>, EmiRecipeCategory> category = null;

      for (Entry<LootCategory<T>, EmiRecipeCategory> entry : categories.entrySet()) {
         if (entry.getKey().validate(object)) {
            if (entry.getKey().isHidden()) {
               return false;
            }

            category = entry;
            break;
         }
      }

      if (category != null) {
         registry.addRecipe(supplier.apply(category.getValue()));
         if (!category.getKey().getCatalysts().isEmpty()) {
            for (Ingredient catalyst : category.getKey().getCatalysts()) {
               registry.addWorkstation(category.getValue(), EmiIngredient.of(catalyst));
            }
         }
      }

      return category != null;
   }

   @NotNull
   private static dev.emi.emi.api.render.EmiRenderable categoryIcon(LootCategory<?> category) {
      if (category.getKey().getPath().equals("hero_loot")) {
         return (g, x, y, delta) -> g.blit(
            x - 1, y - 1, 0, 18, 18, net.minecraft.client.Minecraft.getInstance().getMobEffectTextures().get(net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE)
         );
      }

      return EmiStack.of(category.getIcon());
   }

   private static <T> Collector<LootCategory<T>, ?, Map<LootCategory<T>, EmiRecipeCategory>> getCollector() {
      return Collectors.toMap(r -> r, r -> new EmiRecipeCategory(r.getKey(), categoryIcon(r)), (e, r) -> e, LinkedHashMap::new);
   }
}
