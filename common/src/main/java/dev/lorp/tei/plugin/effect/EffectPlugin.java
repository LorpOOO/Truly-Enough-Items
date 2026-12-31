package dev.lorp.tei.plugin.effect;

import dev.lorp.tei.client.MobIngredients;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.entity.EntityType;
import java.util.LinkedHashSet;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.ScrollingDisplay;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.effect.EffectIngredients;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.effect.EffectData;
import dev.lorp.tei.effect.EffectProviderRecipe;
import dev.lorp.tei.effect.PotionProviderRecipe;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.FoodProperties.PossibleEffect;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.component.SuspiciousStewEffects.Entry;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.SuspiciousEffectHolder;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

@TeiPlugin
public final class EffectPlugin implements ITeiPlugin {
   private static final int W = 160;
   private static final int COLS = 8;
   private static final int SLOT = 18;
   private static final int MAX_HEIGHT = 166;
   private static final int MAX_LINES = 8;
   private static final int MAX_ROWS = 2;
   private static final int TEXT_Y = 32;
   private static final int LINE = 10;
   public static final TeiCategory CATEGORY = new TeiCategory(
      TrulyEnoughItems.id("effect_info"),
      Component.translatable("tei.category.tei.effect_info"),
      PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS),
      160,
      64,
      List.of(),
      110
   );
   private volatile List<ItemStack> listStacks = List.of();
   private volatile Map<ResourceLocation, List<FormattedCharSequence>> descriptionLines = Map.of();

   @Override
   public void clear() {
      this.listStacks = List.of();
      this.descriptionLines = Map.of();
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("effects");
   }

   private static List<Reference<MobEffect>> effects(RegistryAccess access) {
      return access.registryOrThrow(Registries.MOB_EFFECT).holders().filter(h -> !EffectIngredients.isHidden(h)).toList();
   }

   @Override
   public void prepare(RegistryAccess access) {
      List<ItemStack> out = new ArrayList<>();
      Map<ResourceLocation, List<FormattedCharSequence>> lines = new HashMap<>();
      Font font = Minecraft.getInstance().font;

      for (Reference<MobEffect> e : effects(access)) {
         out.add(EffectIngredients.stack(e));

         try {
            lines.put(e.key().location(), List.copyOf(font.split(description(e), 156)));
         } catch (Throwable var8) {
            TrulyEnoughItems.LOGGER.debug("[TEI] effect description {} failed", e.key().location(), var8);
         }
      }

      this.listStacks = List.copyOf(out);
      this.descriptionLines = Map.copyOf(lines);
   }

   private static Component description(Holder<MobEffect> effect) {
      Component desc = EffectIngredients.description(effect);
      return (Component)(desc != null ? desc : Component.translatable("tei.effect.no_description"));
   }

   @Override
   public List<ItemStack> extraListStacks() {
      return this.listStacks;
   }

   @Override
   public void register(TeiRegistry r) {
      List<Reference<MobEffect>> all = effects(r.registryAccess());
      if (!all.isEmpty()) {
         r.addCategory(CATEGORY);
         EffectPlugin.Sources sources = EffectPlugin.Sources.scan(r);
         Map<ResourceLocation, List<FormattedCharSequence>> split = this.descriptionLines;

         for (Reference<MobEffect> effect : all) {
            try {
               build(r, effect, sources, split.get(effect.key().location()));
            } catch (Throwable var8) {
               TrulyEnoughItems.LOGGER.debug("[TEI] effect page {} failed", effect.key().location(), var8);
            }
         }
      }
   }

   private static void build(TeiRegistry r, Reference<MobEffect> effect, EffectPlugin.Sources sources, @Nullable List<FormattedCharSequence> split) {
      List<FormattedCharSequence> lines = split != null ? split : List.of();
      Component lazyText = split != null ? null : description(effect);
      List<ItemStack> providers = providers(effect, sources);
      ItemStack self = EffectIngredients.stack(effect);
      Component name = EffectIngredients.name(effect);
      ResourceLocation key = effect.key().location();
      ResourceLocation id = TrulyEnoughItems.id("effect/" + key.getNamespace() + "/" + key.getPath());
      int textLines = lazyText != null ? 8 : lines.size();
      int slotsTop = 32 + textLines * 10 + (textLines == 0 ? 0 : 4);
      int rows = (providers.size() + 8 - 1) / 8;
      int bottom = Math.max(30, slotsTop + rows * 18);
      int top = 30;
      SimpleDisplay.Builder b = SimpleDisplay.builder(CATEGORY, id).size(160, ScrollingDisplay.height(top, bottom - top, MAX_HEIGHT - top));
      b.slot(TeiSlot.output(71, 11, List.of(self)));

      for (int i = 0; i < providers.size(); i++) {
         int row = i / 8;
         int inRow = Math.min(8, providers.size() - row * 8);
         b.slot(TeiSlot.input((160 - inRow * 18) / 2 + i % 8 * 18, slotsTop + row * 18, List.of(providers.get(i))));
      }

      b.decorate((g, f, x, y, mx, my, tick) -> TeiDraw.fitCentered(g, f, name, x + 80, y + 1, 156));
      List<FormattedCharSequence>[] lazyLines = new List[1];
      r.addDisplay(new ScrollingDisplay(b, top, bottom - top, (g, f, x, y, from, to) -> {
         List<FormattedCharSequence> drawn = lines;
         if (lazyText != null) {
            if (lazyLines[0] == null) {
               List<FormattedCharSequence> all = f.split(lazyText, 156);
               lazyLines[0] = List.copyOf(all.subList(0, Math.min(all.size(), 8)));
            }

            drawn = lazyLines[0];
         }

         for (int i = 0; i < drawn.size(); i++) {
            int ly = 32 + i * 10;
            if (ly + 9 > from && ly < to) {
               g.drawString(f, drawn.get(i), x + 2, y + ly, -1, true);
            }
         }
      }));
   }

   private static List<ItemStack> providers(Holder<MobEffect> effect, EffectPlugin.Sources sources) {
      List<ItemStack> out = new ArrayList<>();
      Set<Object> seen = new HashSet<>();
      Consumer<ItemStack> add = sx -> {
         if (!sx.isEmpty()) {
            ItemStack cx = sx.copyWithCount(1);
            if (seen.add(List.of(cx.getItem(), cx.getComponentsPatch()))) {
               out.add(cx);
            }
         }
      };

      Set<EntityType<?>> mobs = new LinkedHashSet<>();

      for (EffectProviderRecipe rec : EffectData.effects()) {
         if (rec.appliesTo(effect)) {
            for (Ingredient ing : rec.providers()) {
               for (ItemStack s : ing.getItems()) {
                  if (s.getItem() instanceof SpawnEggItem egg) {
                     mobs.add(egg.getType(s));
                  } else {
                     add.accept(s);
                  }
               }
            }

            mobs.addAll(rec.mobTypes());
         }
      }

      for (EntityType<?> mob : mobs) {
         add.accept(MobIngredients.stack(mob));
      }

      for (EffectProviderRecipe recx : EffectData.effects()) {
         if (recx.appliesTo(effect)) {
            for (Holder<MobEffect> other : recx.effectProviders()) {
               add.accept(EffectIngredients.stack(other));
            }

            for (Holder<Fluid> fluid : recx.fluidProviders()) {
               if (fluid.value() != Fluids.EMPTY) {
                  add.accept(FluidIngredients.stack((Fluid)fluid.value()));
               }
            }
         }
      }

      List<PotionProviderRecipe> containers = EffectData.potions();

      for (Holder<Potion> potion : sources.potions().getOrDefault(effect.value(), List.of())) {
         if (containers.isEmpty()) {
            for (Item item : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW)) {
               add.accept(PotionContents.createItemStack(item, potion));
            }
         } else {
            for (PotionProviderRecipe recxx : containers) {
               if (recxx.potions().isEmpty() || !recxx.potions().stream().noneMatch(p -> p.value() == potion.value())) {
                  for (Ingredient ing : recxx.providers()) {
                     for (ItemStack s : ing.getItems()) {
                        ItemStack c = s.copyWithCount(1);
                        c.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
                        add.accept(c);
                     }
                  }
               }
            }
         }
      }

      for (ItemStack food : sources.foods().getOrDefault(effect.value(), List.of())) {
         add.accept(food);
      }

      for (ItemStack stew : sources.stews().getOrDefault(effect.value(), List.of())) {
         add.accept(stew);
      }

      for (List<Holder<MobEffect>> tier : BeaconBlockEntity.BEACON_EFFECTS) {
         if (tier.stream().anyMatch(e -> e.value() == effect.value())) {
            add.accept(new ItemStack(Items.BEACON));
         }
      }

      return out;
   }

   private static record Sources(Map<MobEffect, List<ItemStack>> foods, Map<MobEffect, List<ItemStack>> stews, Map<MobEffect, List<Holder<Potion>>> potions) {
      static EffectPlugin.Sources scan(TeiRegistry r) {
         Map<MobEffect, List<ItemStack>> foods = new HashMap<>();
         Map<MobEffect, List<ItemStack>> stews = new HashMap<>();
         Map<MobEffect, List<Holder<Potion>>> potions = new HashMap<>();

         int broken = 0;

         for (Item item : BuiltInRegistries.ITEM) {
            try {
               FoodProperties food = (FoodProperties)item.components().get(DataComponents.FOOD);
               if (food != null) {
                  for (PossibleEffect pe : food.effects()) {
                     MobEffectInstance inst = pe.effect();
                     if (inst != null) {
                        foods.computeIfAbsent((MobEffect)inst.getEffect().value(), k -> new ArrayList<>()).add(new ItemStack(item));
                     }
                  }
               }
            } catch (Throwable var12) {
               broken++;
            }
         }

         try {
            for (SuspiciousEffectHolder holder : SuspiciousEffectHolder.getAllEffectHolders()) {
               try {
                  SuspiciousStewEffects effects = holder.getSuspiciousEffects();
                  ItemStack stew = new ItemStack(Items.SUSPICIOUS_STEW);
                  stew.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, effects);
                  Set<MobEffect> given = new HashSet<>();

                  for (Entry e : effects.effects()) {
                     if (given.add((MobEffect)e.effect().value())) {
                        stews.computeIfAbsent((MobEffect)e.effect().value(), k -> new ArrayList<>()).add(stew);
                     }
                  }
               } catch (Throwable var11) {
                  broken++;
               }
            }
         } catch (Throwable var14) {
            broken++;
         }

         try {
            for (Holder<Potion> potion : r.registryAccess().registryOrThrow(Registries.POTION).holders().toList()) {
               try {
                  Set<MobEffect> given = new HashSet<>();

                  for (MobEffectInstance ex : ((Potion)potion.value()).getEffects()) {
                     if (given.add((MobEffect)ex.getEffect().value())) {
                        potions.computeIfAbsent((MobEffect)ex.getEffect().value(), k -> new ArrayList<>()).add(potion);
                     }
                  }
               } catch (Throwable var10) {
                  broken++;
               }
            }
         } catch (Throwable var13) {
            broken++;
         }

         if (broken > 0) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Effect sources: skipped {} item(s), stew holder(s) or potion(s) that threw", broken);
         }

         return new EffectPlugin.Sources(foods, stews, potions);
      }
   }
}
