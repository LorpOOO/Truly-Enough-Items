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

   /**
    * Index rebuilds call register again with the same server data. Decompressing it and creating an entity per type
    * took 30-75 ms on the render thread every time, so the registry calls of the last run are recorded and replayed
    * while the data, level and config are unchanged.
    */
   private static byte[] cachedData;
   private static ClientLevel cachedLevel;
   private static LootViewConfig cachedConfig;
   private static List<Object[]> cachedCalls;

   public static synchronized void clearCache() {
      cachedData = null;
      cachedLevel = null;
      cachedConfig = null;
      cachedCalls = null;
   }

   private void registerData(EmiRegistry registry, byte[] fullCompressedData) {
      ClientLevel lvl = Minecraft.getInstance().level;
      LootViewConfig cfg = PluginManager.getInstance().commonRegistry.getConfiguration();
      List<Object[]> calls;
      synchronized (LootRecipePlugin.class) {
         calls = cachedData == fullCompressedData && cachedLevel == lvl && cachedConfig == cfg ? cachedCalls : null;
      }

      if (calls != null && lvl != null) {
         for (Object[] c : calls) {
            try {
               ((Method)c[0]).invoke(registry, (Object[])c[1]);
            } catch (ReflectiveOperationException e) {
               LOGGER.warn("Replaying cached loot registration failed: {}", e.toString());
            }
         }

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
      this.registerDataUncached(recording, fullCompressedData);
      if (lvl != null) {
         synchronized (LootRecipePlugin.class) {
            cachedData = fullCompressedData;
            cachedLevel = lvl;
            cachedConfig = cfg;
            cachedCalls = List.copyOf(recorded);
         }
      }
   }

   private void registerDataUncached(EmiRegistry registry, byte[] fullCompressedData) {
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
            (node, location, entity, outputs) -> addRecipe(
                  registry, entityCategories, entity, category -> new EntityLootRecipe(category, location, entity, node, outputs)
               ),
            (node, location, outputs) -> addRecipe(registry, gameplayCategories, location, category -> new GameplayLootRecipe(category, location, node, outputs)),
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

   private static <T, U extends EmiRecipe> void addRecipe(
      EmiRegistry registry, Map<LootCategory<T>, EmiRecipeCategory> categories, T object, Function<EmiRecipeCategory, U> supplier
   ) {
      Entry<LootCategory<T>, EmiRecipeCategory> category = null;

      for (Entry<LootCategory<T>, EmiRecipeCategory> entry : categories.entrySet()) {
         if (entry.getKey().validate(object)) {
            if (entry.getKey().isHidden()) {
               return;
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
   }

   @NotNull
   /** Hero of the Village gifts use the effect's own icon instead of an emerald; everything else keeps its item. */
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
