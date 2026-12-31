package dev.lorp.tei.lootview.plugin.glm;

import dev.lorp.tei.lootview.plugin.common.NodeUtils;
import dev.lorp.tei.lootview.language.Lang;
import dev.lorp.tei.lootview.core.tooltip.TooltipNode;
import java.util.function.Predicate;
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
      if (!modifier.isLootModifier()) {
         return Optional.empty();
      }

      List<LootItemCondition> all = modifier.getConditions();
      java.util.Set<ResourceLocation> own = new java.util.HashSet<>();
      targets(all, predicate, own);
      Optional<ILootModifier<?>> known = getLootModifier(all, conditions -> operations(utils, modifier, conditions, own), predicate);
      if (known.isPresent()) {
         return known;
      }

      try {
         com.google.gson.JsonElement json = modifier.serialize();
         java.util.Set<ResourceLocation> listed = listedTargets(json);
         return listed.isEmpty() || itemsIn(json).isEmpty() ? Optional.empty() : Optional.of(new ILootModifier<ResourceLocation>() {
            public boolean predicate(ResourceLocation value) {
               return listed.contains(value);
            }

            @NotNull
            @Override
            public List<IOperation> getOperations() {
               return operations(utils, modifier, all, listed);
            }

            @NotNull
            @Override
            public ILootModifier.IType<ResourceLocation> getType() {
               return ILootModifier.IType.LOOT_TABLE;
            }
         });
      } catch (Throwable t) {
         return Optional.empty();
      }
   }

   private static void targets(List<LootItemCondition> conditions, ILootTableIdConditionPredicate predicate, java.util.Set<ResourceLocation> out) {
      for (LootItemCondition c : conditions) {
         if (predicate.isLootTableIdCondition(c)) {
            out.add(predicate.getTargetLootTableId(c));
         } else if (c instanceof AnyOfCondition any) {
            targets(any.terms, predicate, out);
         }
      }
   }

   private static java.util.Set<ResourceLocation> listedTargets(com.google.gson.JsonElement json) {
      java.util.Set<ResourceLocation> out = new java.util.HashSet<>();
      if (json.isJsonObject() && json.getAsJsonObject().get("loot_tables") instanceof com.google.gson.JsonArray tables) {
         for (com.google.gson.JsonElement e : tables) {
            ResourceLocation id = e.isJsonPrimitive() ? ResourceLocation.tryParse(e.getAsString()) : null;
            if (id != null) {
               out.add(id);
            }
         }
      }

      return out;
   }

   private static List<IOperation> operations(
      IServerUtils utils, IGlobalLootModifierWrapper modifier, List<LootItemCondition> conditions, java.util.Set<ResourceLocation> targets
   ) {
      try {
         com.google.gson.JsonElement json = modifier.serialize();
         List<ResourceLocation> tables = tablesIn(utils, json, targets);
         if (!tables.isEmpty()) {
            TooltipNode tooltip = TooltipBuilder.array(b -> b.add(TooltipBuilder.keyOnly(Lang.Group.ALL)).add(utils.getValueTooltip(utils, conditions))).build();
            return tables.stream()
               .<IOperation>map(t -> new IOperation.AddOperation(i -> true, NodeUtils.getReferenceNode(utils, t, conditions, tooltip)))
               .toList();
         }

         TooltipBuilder tooltip = utils.getValueTooltip(utils, modifier.getName());
         tooltip.add(TooltipUtils.getJsonTooltip(utils, json));
         return List.of(new IOperation.AddOperation(i -> true, new GlobalLootModifierNode(tooltip.build(CoreLang.Utils.AUTO_DETECTED), itemsIn(json))));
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
   }

   public static List<ResourceLocation> tablesIn(IServerUtils utils, com.google.gson.JsonElement json, java.util.Set<ResourceLocation> except) {
      if (!(utils instanceof dev.lorp.tei.lootview.manager.LootServerRegistry registry)) {
         return List.of();
      }

      java.util.LinkedHashSet<ResourceLocation> out = new java.util.LinkedHashSet<>();
      collectTables(registry::hasLootTable, "", json, out, 0);
      out.removeAll(except);
      return List.copyOf(out);
   }

   static void collectTables(
      Predicate<ResourceLocation> isTable, String key, com.google.gson.JsonElement e, java.util.Set<ResourceLocation> out, int depth
   ) {
      if (e == null || depth > 16) {
         return;
      }

      if (e.isJsonObject()) {
         for (java.util.Map.Entry<String, com.google.gson.JsonElement> en : e.getAsJsonObject().entrySet()) {
            String k = en.getKey().toLowerCase(java.util.Locale.ROOT);
            if (!k.equals("conditions") && !k.equals("functions") && !k.equals("type") && !k.contains("into") && !k.contains("target") && !k.contains("predicate")) {
               collectTables(isTable, k, en.getValue(), out, depth + 1);
            }
         }
      } else if (e.isJsonArray()) {
         for (com.google.gson.JsonElement c : e.getAsJsonArray()) {
            collectTables(isTable, key, c, out, depth + 1);
         }
      } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
         ResourceLocation id = ResourceLocation.tryParse(e.getAsString());
         if (id != null && isTable.test(id) && (key.contains("table") || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id))) {
            out.add(id);
         }
      }
   }

   public static List<net.minecraft.world.item.Item> itemsIn(com.google.gson.JsonElement json) {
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
            if (!k.equals("conditions") && !k.equals("functions") && !k.equals("loot_tables") && !k.equals("type") && !k.endsWith("predicate") && !k.endsWith("predicates")) {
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
