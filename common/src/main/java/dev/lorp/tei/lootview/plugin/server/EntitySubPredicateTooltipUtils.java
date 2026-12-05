package dev.lorp.tei.lootview.plugin.server;

import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import net.minecraft.advancements.critereon.FishingHookPredicate;
import net.minecraft.advancements.critereon.LightningBoltPredicate;
import net.minecraft.advancements.critereon.PlayerPredicate;
import net.minecraft.advancements.critereon.RaiderPredicate;
import net.minecraft.advancements.critereon.SlimePredicate;
import net.minecraft.advancements.critereon.EntitySubPredicates.EntityHolderVariantPredicateType;
import net.minecraft.advancements.critereon.EntitySubPredicates.EntityVariantPredicateType;
import org.jetbrains.annotations.NotNull;

public class EntitySubPredicateTooltipUtils {
   @NotNull
   public static TooltipBuilder getLightningBoltPredicateTooltip(IServerUtils utils, LightningBoltPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.blocksSetOnFire()).build(Lang.Value.BLOCKS_ON_FIRE));
         b.add(utils.getValueTooltip(utils, predicate.entityStruck()).build(Lang.Branch.STUCK_ENTITY));
      }, Lang.EntitySubPredicates.LIGHTNING_BOLT);
   }

   @NotNull
   public static TooltipBuilder getFishingHookPredicateTooltip(IServerUtils utils, FishingHookPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.inOpenWater()).build(Lang.Value.IN_OPEN_WATER));
         b.showEmpty();
      }, Lang.EntitySubPredicates.FISHING_HOOK);
   }

   @NotNull
   public static TooltipBuilder getPlayerPredicateTooltip(IServerUtils utils, PlayerPredicate predicate) {
      return TooltipBuilder.array(
         b -> {
            b.add(utils.getValueTooltip(utils, predicate.level()).build(Lang.Value.LEVEL));
            b.add(utils.getValueTooltip(utils, predicate.gameType()).build(Lang.Branch.GAME_TYPES));
            b.add(utils.getValueTooltip(utils, predicate.stats()).build(Lang.Branch.STATS));
            b.add(GenericTooltipUtils.getMapTooltip(utils, predicate.recipes(), GenericTooltipUtils::getRecipeEntryTooltip).build(Lang.Branch.RECIPES));
            b.add(
               GenericTooltipUtils.getMapTooltip(utils, predicate.advancements(), GenericTooltipUtils::getAdvancementEntryTooltip)
                  .build(Lang.Branch.ADVANCEMENTS)
            );
            b.add(utils.getValueTooltip(utils, predicate.lookingAt()).build(Lang.Branch.LOOKING_AT));
         },
         Lang.EntitySubPredicates.PLAYER
      );
   }

   @NotNull
   public static TooltipBuilder getSlimePredicateTooltip(IServerUtils utils, SlimePredicate predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.size()).build(Lang.Value.SIZE)), Lang.EntitySubPredicates.SLIME);
   }

   @NotNull
   public static TooltipBuilder getRaiderPredicateTooltip(IServerUtils utils, RaiderPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, Boolean.valueOf(predicate.hasRaid())).build(Lang.Value.HAS_RAID));
         b.add(utils.getValueTooltip(utils, Boolean.valueOf(predicate.isCaptain())).build(Lang.Value.IS_CAPTAIN));
      }, Lang.EntitySubPredicates.RAIDER);
   }

   @NotNull
   public static <V> TooltipBuilder getVariantPredicateTooltip(IServerUtils utils, EntityVariantPredicateType<V>.Instance predicate) {
      TooltipBuilder tooltip = RegistriesTooltipUtils.getEntitySubPredicateTooltip(utils, predicate);
      if (predicate.variant instanceof Enum<?> variant) {
         tooltip.add(utils.getValueTooltip(utils, variant).build(Lang.Value.VARIANT));
      }

      return tooltip.key(Lang.Value.TYPE);
   }

   @NotNull
   public static <V> TooltipBuilder getHolderVariantPredicateTooltip(IServerUtils utils, EntityHolderVariantPredicateType<V>.Instance predicate) {
      return RegistriesTooltipUtils.getEntitySubPredicateTooltip(utils, predicate)
         .add(utils.getValueTooltip(utils, predicate.variants).build(Lang.Branch.VARIANTS))
         .key(Lang.Value.TYPE);
   }
}
