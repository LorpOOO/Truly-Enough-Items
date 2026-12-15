package dev.lorp.tei.lootview.plugin.glm;

import com.mojang.logging.LogUtils;
import dev.lorp.tei.lootview.core.language.CoreLang;
import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.ILootModifier;
import dev.lorp.tei.lootview.api.IOperation;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.plugin.common.nodes.GlobalLootModifierNode;
import dev.lorp.tei.lootview.plugin.mods.BaseAccessor;
import dev.lorp.tei.lootview.plugin.mods.ClassAccessor;
import dev.lorp.tei.lootview.plugin.mods.ReflectionUtils;
import dev.lorp.tei.lootview.plugin.server.TooltipUtils;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.EntityTypePredicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootContext.EntityTarget;
import net.minecraft.world.level.storage.loot.predicates.AnyOfCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemBlockStatePropertyCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public class GlobalLootModifierUtils {
   private static final Logger LOGGER = LogUtils.getLogger();

   public static Optional<ILootModifier<?>> getLootModifier(
      final List<LootItemCondition> conditions,
      final Function<List<LootItemCondition>, List<IOperation>> operationSupplier,
      final ILootTableIdConditionPredicate predicate
   ) {
      if (entityPredicate(conditions)) {
         return Optional.of(new ILootModifier<Entity>() {
            public boolean predicate(Entity value) {
               return GlobalLootModifierUtils.entityPredicate(conditions, value);
            }

            @NotNull
            @Override
            public List<IOperation> getOperations() {
               return operationSupplier.apply(conditions.stream().filter(c -> !GlobalLootModifierUtils.entityPredicate(c)).toList());
            }

            @NotNull
            @Override
            public ILootModifier.IType<Entity> getType() {
               return ILootModifier.IType.ENTITY;
            }
         });
      } else if (blockPredicate(conditions)) {
         return Optional.of(new ILootModifier<Block>() {
            public boolean predicate(Block value) {
               return GlobalLootModifierUtils.blockPredicate(conditions, value);
            }

            @NotNull
            @Override
            public List<IOperation> getOperations() {
               return operationSupplier.apply(conditions.stream().filter(c -> !GlobalLootModifierUtils.blockPredicate(c)).toList());
            }

            @NotNull
            @Override
            public ILootModifier.IType<Block> getType() {
               return ILootModifier.IType.BLOCK;
            }
         });
      } else {
         return tablePredicate(conditions, predicate) ? Optional.of(new ILootModifier<ResourceLocation>() {
            public boolean predicate(ResourceLocation value) {
               return GlobalLootModifierUtils.tablePredicate(conditions, value, predicate);
            }

            @NotNull
            @Override
            public List<IOperation> getOperations() {
               return operationSupplier.apply(conditions.stream().filter(c -> !GlobalLootModifierUtils.tablePredicate(c, predicate)).toList());
            }

            @NotNull
            @Override
            public ILootModifier.IType<ResourceLocation> getType() {
               return ILootModifier.IType.LOOT_TABLE;
            }
         }) : Optional.empty();
      }
   }

   public static boolean entityPredicate(LootItemCondition c) {
      if (c instanceof LootItemEntityPropertyCondition condition
         && condition.entityTarget() == EntityTarget.THIS
         && condition.predicate().isPresent()
         && ((EntityPredicate)condition.predicate().get()).entityType().isPresent()) {
         return true;
      }

      if (c instanceof AnyOfCondition condition && entityPredicate(condition.terms)) {
         return true;
      }

      return false;
   }

   public static boolean entityPredicate(List<LootItemCondition> conditions) {
      return conditions.stream().anyMatch(GlobalLootModifierUtils::entityPredicate);
   }

   public static boolean entityPredicate(List<LootItemCondition> conditions, Entity entity) {
      return conditions.stream()
         .anyMatch(
            c -> {
               if (c instanceof LootItemEntityPropertyCondition condition
                  && condition.entityTarget() == EntityTarget.THIS
                  && condition.predicate().isPresent()
                  && ((EntityPredicate)condition.predicate().get()).entityType().isPresent()
                  && ((EntityTypePredicate)((EntityPredicate)condition.predicate().get()).entityType().get()).matches(entity.getType())) {
                  return true;
               }

               if (c instanceof AnyOfCondition condition && entityPredicate(condition.terms, entity)) {
                  return true;
               }

               return false;
            }
         );
   }

   public static boolean blockPredicate(LootItemCondition c) {
      if (c instanceof LootItemBlockStatePropertyCondition) {
         return true;
      } else {
         if (c instanceof AnyOfCondition condition && blockPredicate(condition.terms)) {
            return true;
         }

         return false;
      }
   }

   public static boolean blockPredicate(List<LootItemCondition> conditions) {
      return conditions.stream().anyMatch(GlobalLootModifierUtils::blockPredicate);
   }

   public static boolean blockPredicate(List<LootItemCondition> conditions, Block block) {
      return conditions.stream().anyMatch(c -> {
         if (c instanceof LootItemBlockStatePropertyCondition condition && condition.block().equals(block)) {
            return true;
         }

         if (c instanceof AnyOfCondition condition && blockPredicate(condition.terms, block)) {
            return true;
         }

         return false;
      });
   }

   public static boolean tablePredicate(LootItemCondition c, ILootTableIdConditionPredicate predicate) {
      if (predicate.isLootTableIdCondition(c)) {
         return true;
      } else {
         if (c instanceof AnyOfCondition condition && tablePredicate(condition.terms, predicate)) {
            return true;
         }

         return false;
      }
   }

   public static boolean tablePredicate(List<LootItemCondition> conditions, ILootTableIdConditionPredicate predicate) {
      return conditions.stream().anyMatch(c -> tablePredicate(c, predicate));
   }

   public static boolean tablePredicate(List<LootItemCondition> conditions, ResourceLocation location, ILootTableIdConditionPredicate predicate) {
      return conditions.stream().anyMatch(c -> {
         if (predicate.isLootTableIdCondition(c) && predicate.getTargetLootTableId(c).equals(location)) {
            return true;
         } else {
            if (c instanceof AnyOfCondition condition && tablePredicate(condition.terms, location, predicate)) {
               return true;
            }

            return false;
         }
      });
   }

   public static <T extends BaseAccessor<?> & IGlobalLootModifierAccessor> void registerGlobalLootModifier(
      IGlobalLootModifierPlugin.IRegistry registry, Class<T> clazz, ILootTableIdConditionPredicate predicate
   ) {
      ClassAccessor classAnnotation = clazz.getAnnotation(ClassAccessor.class);
      if (classAnnotation != null) {
         try {
            Class<?> functionClass = Class.forName(classAnnotation.value());
            registry.registerGlobalLootModifier(functionClass, (u, c) -> ReflectionUtils.<T>copyClassData(clazz, c).getLootModifier(u, predicate));
         } catch (Throwable var5) {
            LOGGER.warn("Failed to register GLM for {} with error {}", new Object[]{classAnnotation.value(), var5.getMessage(), var5});
         }
      } else {
         throw new IllegalStateException("Missing ClassAccessor annotation for GLM " + clazz.getName());
      }
   }

   public static Optional<ILootModifier<?>> getMissingGlobalLootModifier(
      IServerUtils utils, IGlobalLootModifierWrapper modifier, ILootTableIdConditionPredicate predicate
   ) {
      return modifier.isLootModifier() ? getLootModifier(modifier.getConditions(), conditions -> {
         try {
            TooltipBuilder tooltip = utils.getValueTooltip(utils, modifier.getName());
            com.google.gson.JsonElement json = modifier.serialize();
            tooltip.add(TooltipUtils.getJsonTooltip(utils, json));
            return List.of(
               new IOperation.AddOperation(i -> true, new GlobalLootModifierNode(tooltip.build(CoreLang.Utils.AUTO_DETECTED), itemsIn(json)))
            );
         } catch (Throwable var5) {
            if (utils.getConfiguration().logMoreStatistics) {
               LOGGER.warn("Failed to get GLM info from serialized data for {}", modifier.getName(), var5);
            }

            TooltipBuilder tooltipx = TooltipBuilder.array(b -> {
               TooltipBuilder fieldsTooltip = utils.getValueTooltip(utils, modifier.getName());
               TooltipUtils.addObjectFields(utils, fieldsTooltip, modifier, modifier.getLootModifierClass());
               b.add(fieldsTooltip.build(CoreLang.Utils.AUTO_DETECTED));
               b.add(utils.getValueTooltip(utils, conditions));
            });
            return List.of(new IOperation.AddOperation(i -> true, new GlobalLootModifierNode(tooltipx.build())));
         }
      }, predicate) : Optional.empty();
   }

   /**
    * Items a rule names in its own data (outside its conditions, which only say where it applies): what it adds, shown
    * as items instead of a bare marker. Every string that is a registered item id counts, as mods name the field freely.
    */
   static List<net.minecraft.world.item.Item> itemsIn(com.google.gson.JsonElement json) {
      java.util.LinkedHashSet<net.minecraft.world.item.Item> out = new java.util.LinkedHashSet<>();
      collectItems(json, out, 0);
      return List.copyOf(out).subList(0, Math.min(out.size(), 27));
   }

   private static void collectItems(com.google.gson.JsonElement e, java.util.Set<net.minecraft.world.item.Item> out, int depth) {
      if (e == null || depth > 16) {
         return;
      }

      if (e.isJsonObject()) {
         for (java.util.Map.Entry<String, com.google.gson.JsonElement> en : e.getAsJsonObject().entrySet()) {
            String k = en.getKey();
            if (!k.equals("conditions") && !k.equals("type") && !k.endsWith("predicate") && !k.endsWith("predicates")) {
               collectItems(en.getValue(), out, depth + 1);
            }
         }
      } else if (e.isJsonArray()) {
         for (com.google.gson.JsonElement c : e.getAsJsonArray()) {
            collectItems(c, out, depth + 1);
         }
      } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
         ResourceLocation id = ResourceLocation.tryParse(e.getAsString());
         if (id != null) {
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).filter(i -> i != net.minecraft.world.item.Items.AIR).ifPresent(out::add);
         }
      }
   }
}
