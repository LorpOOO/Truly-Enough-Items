package dev.lorp.tei.lootview.plugin.server;

import dev.lorp.tei.lootview.core.tooltip.TooltipBuilder;
import dev.lorp.tei.lootview.api.IServerUtils;
import dev.lorp.tei.lootview.language.Lang;
import net.minecraft.advancements.critereon.ItemAttributeModifiersPredicate;
import net.minecraft.advancements.critereon.ItemBundlePredicate;
import net.minecraft.advancements.critereon.ItemContainerPredicate;
import net.minecraft.advancements.critereon.ItemCustomDataPredicate;
import net.minecraft.advancements.critereon.ItemDamagePredicate;
import net.minecraft.advancements.critereon.ItemFireworkExplosionPredicate;
import net.minecraft.advancements.critereon.ItemFireworksPredicate;
import net.minecraft.advancements.critereon.ItemJukeboxPlayablePredicate;
import net.minecraft.advancements.critereon.ItemPotionsPredicate;
import net.minecraft.advancements.critereon.ItemTrimPredicate;
import net.minecraft.advancements.critereon.ItemWritableBookPredicate;
import net.minecraft.advancements.critereon.ItemWrittenBookPredicate;
import net.minecraft.advancements.critereon.ItemEnchantmentsPredicate.Enchantments;
import net.minecraft.advancements.critereon.ItemEnchantmentsPredicate.StoredEnchantments;
import org.jetbrains.annotations.NotNull;

public class ItemSubPredicateTooltipUtils {
   @NotNull
   public static TooltipBuilder getItemDamagePredicateTooltip(IServerUtils utils, ItemDamagePredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.damage()).build(Lang.Value.DAMAGE));
         b.add(utils.getValueTooltip(utils, predicate.durability()).build(Lang.Value.DURABILITY));
      }, Lang.ItemSubPredicates.DAMAGE);
   }

   @NotNull
   public static TooltipBuilder getItemEnchantmentsPredicateTooltip(IServerUtils utils, Enchantments predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.enchantments)), Lang.ItemSubPredicates.ENCHANTMENTS);
   }

   @NotNull
   public static TooltipBuilder getItemStoredEnchantmentsPredicateTooltip(IServerUtils utils, StoredEnchantments predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.enchantments)), Lang.ItemSubPredicates.STORED_ENCHANTMENTS);
   }

   @NotNull
   public static TooltipBuilder getItemPotionsPredicateTooltip(IServerUtils utils, ItemPotionsPredicate predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.potions())), Lang.ItemSubPredicates.POTIONS);
   }

   @NotNull
   public static TooltipBuilder getItemCustomDataPredicateTooltip(IServerUtils utils, ItemCustomDataPredicate predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.value()).build(Lang.Value.NBT)), Lang.ItemSubPredicates.CUSTOM_DATA);
   }

   @NotNull
   public static TooltipBuilder getItemContainerPredicateTooltip(IServerUtils utils, ItemContainerPredicate predicate) {
      return utils.getValueTooltip(utils, predicate.items()).key(Lang.ItemSubPredicates.CONTAINER);
   }

   @NotNull
   public static TooltipBuilder getItemBundlePredicateTooltip(IServerUtils utils, ItemBundlePredicate predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.items())), Lang.ItemSubPredicates.BUNDLE);
   }

   @NotNull
   public static TooltipBuilder getItemFireworkExplosionPredicateTooltip(IServerUtils utils, ItemFireworkExplosionPredicate predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.predicate())), Lang.ItemSubPredicates.FIREWORK_EXPLOSION);
   }

   @NotNull
   public static TooltipBuilder getItemFireworksPredicateTooltip(IServerUtils utils, ItemFireworksPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.explosions()).build(Lang.Branch.EXPLOSIONS));
         b.add(utils.getValueTooltip(utils, predicate.flightDuration()).build(Lang.Value.FLIGHT_DURATION));
      }, Lang.ItemSubPredicates.FIREWORKS);
   }

   @NotNull
   public static TooltipBuilder getItemWritableBookPredicateTooltip(IServerUtils utils, ItemWritableBookPredicate predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.pages())), Lang.ItemSubPredicates.WRITABLE_BOOK);
   }

   @NotNull
   public static TooltipBuilder getItemWrittenBookPredicateTooltip(IServerUtils utils, ItemWrittenBookPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.pages()).build(Lang.Branch.PAGES));
         b.add(utils.getValueTooltip(utils, predicate.author()).build(Lang.Value.AUTHOR));
         b.add(utils.getValueTooltip(utils, predicate.title()).build(Lang.Value.TITLE));
         b.add(utils.getValueTooltip(utils, predicate.generation()).build(Lang.Value.GENERATION));
         b.add(utils.getValueTooltip(utils, predicate.resolved()).build(Lang.Value.RESOLVED));
      }, Lang.ItemSubPredicates.WRITTEN_BOOK);
   }

   @NotNull
   public static TooltipBuilder getItemAttributeModifiersPredicateTooltip(IServerUtils utils, ItemAttributeModifiersPredicate predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.modifiers())), Lang.ItemSubPredicates.ATTRIBUTE_MODIFIERS);
   }

   @NotNull
   public static TooltipBuilder getItemTrimPredicateTooltip(IServerUtils utils, ItemTrimPredicate predicate) {
      return TooltipBuilder.array(b -> {
         b.add(utils.getValueTooltip(utils, predicate.material()).build(Lang.Branch.MATERIALS));
         b.add(utils.getValueTooltip(utils, predicate.pattern()).build(Lang.Branch.PATTERNS));
      }, Lang.ItemSubPredicates.TRIM);
   }

   @NotNull
   public static TooltipBuilder getItemJukeboxPlayableTooltip(IServerUtils utils, ItemJukeboxPlayablePredicate predicate) {
      return TooltipBuilder.array(b -> b.add(utils.getValueTooltip(utils, predicate.song()).build(Lang.Branch.SONGS)), Lang.ItemSubPredicates.JUKEBOX_PLAYABLE);
   }
}
