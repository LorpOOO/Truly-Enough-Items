package dev.lorp.tei.lootview.neoforge.plugin;

import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import dev.lorp.tei.lootview.api.TeiLootEntrypoint;
import dev.lorp.tei.lootview.api.IDataNode;
import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IOperation;
import dev.lorp.tei.lootview.api.IPlugin;
import dev.lorp.tei.lootview.api.IServerRegistry;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import dev.lorp.tei.lootview.neoforge.mixin.MixinAddTableLootModifier;
import dev.lorp.tei.lootview.neoforge.mixin.MixinCanItemPerformAbility;
import dev.lorp.tei.lootview.neoforge.mixin.MixinLootModifier;
import dev.lorp.tei.lootview.neoforge.mixin.MixinLootTableIdCondition;
import dev.lorp.tei.lootview.neoforge.mixin.MixinNeoForgeEventHandler;
import dev.lorp.tei.lootview.neoforge.platform.NeoForgePlatformHelper;
import dev.lorp.tei.lootview.platform.Services;
import dev.lorp.tei.lootview.plugin.common.NodeUtils;
import dev.lorp.tei.lootview.plugin.glm.GlobalLootModifierUtils;
import dev.lorp.tei.lootview.plugin.glm.IGlobalLootModifierPlugin;
import dev.lorp.tei.lootview.plugin.glm.IGlobalLootModifierWrapper;
import dev.lorp.tei.lootview.plugin.glm.ILootTableIdConditionPredicate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.loot.AddTableLootModifier;
import net.neoforged.neoforge.common.loot.CanItemPerformAbility;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.common.loot.LootModifierManager;
import net.neoforged.neoforge.common.loot.LootTableIdCondition;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;
import org.slf4j.Logger;

@TeiLootEntrypoint
public class NeoForgePlugin implements IPlugin {
   private static final Logger LOGGER = LogUtils.getLogger();

   @NotNull
   @Override
   public String getModId() {
      return "neoforge";
   }

   public void registerServer(IServerRegistry registry) {
      registry.registerConditionTooltip(CanItemPerformAbility.class, NeoForgePlugin::getCanToolPerformActionTooltip);
      registry.registerConditionTooltip(LootTableIdCondition.class, NeoForgePlugin::getLootTableIdTooltip);
      registry.registerLootModifiers(NeoForgePlugin::registerLootModifiers);
      registry.registerItemListing(
         net.neoforged.neoforge.common.BasicItemListing.class,
         (utils, listing, condition) -> dev.lorp.tei.lootview.plugin.common.trades.TradeUtils.getNode(
            utils, listing.getOffer(null, net.minecraft.util.RandomSource.create(0L)), condition
         )
      );
      registry.registerItemListingCollector(
         net.neoforged.neoforge.common.BasicItemListing.class,
         (utils, listing) -> dev.lorp.tei.lootview.plugin.common.trades.TradeUtils.collectItems(utils, listing.getOffer(null, net.minecraft.util.RandomSource.create(0L)))
      );
      registry.registerValueTooltip(ItemAbility.class, NeoForgePlugin::getItemAbilityTooltip);
   }

   @NotNull
   @Unmodifiable
   public static TooltipBuilder getCanToolPerformActionTooltip(IServerUtils utils, CanItemPerformAbility condition) {
      MixinCanItemPerformAbility cond = (MixinCanItemPerformAbility)condition;
      return utils.getValueTooltip(utils, cond.getAbility()).key(Lang.Conditions.CAN_ITEM_PERFORM_ABILITY);
   }

   @NotNull
   @Unmodifiable
   public static TooltipBuilder getLootTableIdTooltip(IServerUtils utils, LootTableIdCondition condition) {
      MixinLootTableIdCondition cond = (MixinLootTableIdCondition)condition;
      return utils.getValueTooltip(utils, cond.getTargetLootTableId()).key(Lang.Conditions.LOOT_TABLE_ID);
   }

   private static TooltipBuilder getItemAbilityTooltip(IServerUtils utils, ItemAbility ability) {
      return TooltipBuilder.value(TooltipBuilder.prettify(ability.name()));
   }

   @NotNull
   private static List<ILootModifier<?>> registerLootModifiers(IServerUtils utils) {
      Map<Class<?>, BiFunction<IServerUtils, IGlobalLootModifier, Optional<ILootModifier<?>>>> glmMap = new HashMap<>();
      Set<Class<?>> missingGLM = new HashSet<>();
      List<ILootModifier<?>> lootModifiers = new ArrayList<>();
      ILootTableIdConditionPredicate tablePredicate = getLootTableIdConditionPredicate();
      IGlobalLootModifierPlugin.IRegistry forgeRegistry = getForgeRegistry(glmMap);

      for (IPlugin plugin : Services.getPlatform().getPlugins()) {
         if (plugin instanceof IForgePlugin forgePlugin) {
            try {
               forgePlugin.registerGlobalLootModifier(forgeRegistry, tablePredicate);
            } catch (Throwable t) {
               LOGGER.error("Failed to register global loot modifiers of {} with error: {}", new Object[]{plugin.getModId(), t.getMessage(), t});
            }
         }
      }

      LootModifierManager local = NeoForgePlatformHelper.LOCAL_MODIFIERS;
      NeoForgePlatformHelper.LOCAL_MODIFIERS = null;
      LootModifierManager lootModifierManager = local != null ? local : MixinNeoForgeEventHandler.getLootModifierManager();
      forgeRegistry.registerGlobalLootModifier(AddTableLootModifier.class, (u, m) -> {
         List<LootItemCondition> conditionList = Arrays.asList(((MixinLootModifier)m).getConditions());
         return GlobalLootModifierUtils.getLootModifier(conditionList, c -> {
            TooltipNode tooltip = TooltipBuilder.array(b -> b.add(TooltipBuilder.keyOnly(Lang.Group.ALL)).add(utils.getValueTooltip(utils, c))).build();
            IDataNode node = NodeUtils.getReferenceNode(utils, ((MixinAddTableLootModifier)m).getTable().location(), c, tooltip);
            return List.of(new IOperation.AddOperation(i -> true, node));
         }, tablePredicate);
      });

      for (IGlobalLootModifier globalLootModifier : lootModifierManager.getAllLootMods()) {
         try {
            IGlobalLootModifierWrapper wrapper = wrap(utils, globalLootModifier);
            BiFunction<IServerUtils, IGlobalLootModifier, Optional<ILootModifier<?>>> getter = glmMap.get(globalLootModifier.getClass());
            if (getter != null) {
               Optional<ILootModifier<?>> lootModifier = getter.apply(utils, globalLootModifier);
               if (lootModifier.isPresent()) {
                  lootModifiers.add(lootModifier.get());
               } else {
                  LOGGER.debug("Unable to locate destination for GLM {}", wrapper.getName());
               }
            } else {
               Optional<ILootModifier<?>> modifier = GlobalLootModifierUtils.getMissingGlobalLootModifier(utils, wrapper, tablePredicate);
               missingGLM.add(globalLootModifier.getClass());
               if (modifier.isPresent()) {
                  lootModifiers.add(modifier.get());
               } else {
                  LOGGER.debug("Unable to locate destination for auto GLM {}", wrapper.getName());
               }
            }
         } catch (Throwable var12) {
            LOGGER.warn("Failed to add GLM with error {}", var12.getMessage(), var12);
         }
      }

      missingGLM.forEach(c -> LOGGER.debug("Missing GLM for {}", c.getName()));
      return lootModifiers;
   }

   @NotNull
   private static ILootTableIdConditionPredicate getLootTableIdConditionPredicate() {
      return new ILootTableIdConditionPredicate() {
         @Override
         public boolean isLootTableIdCondition(LootItemCondition condition) {
            return condition instanceof LootTableIdCondition;
         }

         @Override
         public ResourceLocation getTargetLootTableId(LootItemCondition condition) {
            return ((MixinLootTableIdCondition)condition).getTargetLootTableId();
         }
      };
   }

   @NotNull
   private static IGlobalLootModifierWrapper wrap(final IServerUtils utils, final IGlobalLootModifier modifier) {
      return new IGlobalLootModifierWrapper() {
         @Override
         public ResourceLocation getName() {
            return NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS.getKey(modifier.codec());
         }

         @Override
         public Class<?> getLootModifierClass() {
            return LootModifier.class;
         }

         @Override
         public boolean isLootModifier() {
            return modifier instanceof LootModifier;
         }

         @Override
         public List<LootItemCondition> getConditions() {
            return Arrays.asList(((MixinLootModifier)modifier).getConditions());
         }

         @Override
         public JsonElement serialize() {
            RegistryOps<JsonElement> registryOps = RegistryOps.create(JsonOps.INSTANCE, utils.lookupProvider());
            MapCodec<IGlobalLootModifier> codec = (MapCodec)modifier.codec();
            return (JsonElement)codec.codec().encodeStart(registryOps, modifier).getPartialOrThrow();
         }
      };
   }

   @NotNull
   private static IGlobalLootModifierPlugin.IRegistry getForgeRegistry(
      final Map<Class<?>, BiFunction<IServerUtils, IGlobalLootModifier, Optional<ILootModifier<?>>>> glmMap
   ) {
      return new IGlobalLootModifierPlugin.IRegistry() {
         @Override
         public <T> void registerGlobalLootModifier(Class<T> type, BiFunction<IServerUtils, T, Optional<ILootModifier<?>>> getter) {
            glmMap.put(type, (u, t) -> getter.apply(u, (T)t));
         }
      };
   }
}
