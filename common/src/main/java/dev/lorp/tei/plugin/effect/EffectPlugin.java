package dev.lorp.tei.plugin.effect;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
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
      int perPage = 16;
      int textPages = Math.max(1, (lines.size() + 8 - 1) / 8);
      int providerPages = Math.max(1, (providers.size() + perPage - 1) / perPage);
      int pages = Math.max(textPages, providerPages);
      ItemStack self = EffectIngredients.stack(effect);
      Component name = EffectIngredients.name(effect);
      ResourceLocation key = effect.key().location();

      ResourceLocation id = TrulyEnoughItems.id("effect/" + key.getNamespace() + "/" + key.getPath());
      List<List<FormattedCharSequence>> texts = new ArrayList<>();
      List<List<TeiSlot>> pageSlots = new ArrayList<>();
      int maxH = 30;

      for (int page = 0; page < pages; page++) {
         List<FormattedCharSequence> text = lines.subList(Math.min(lines.size(), page * 8), Math.min(lines.size(), (page + 1) * 8));
         List<ItemStack> chunk = providers.subList(Math.min(providers.size(), page * perPage), Math.min(providers.size(), (page + 1) * perPage));
         int rows = (chunk.size() + 8 - 1) / 8;
         int textLines = lazyText != null && page == 0 ? 8 : text.size();
         int slotsTop = 32 + textLines * 10 + (textLines == 0 ? 0 : 4);
         maxH = Math.max(maxH, slotsTop + rows * 18);
         List<TeiSlot> slots = new ArrayList<>();

         for (int i = 0; i < chunk.size(); i++) {
            int row = i / 8;
            int inRow = Math.min(8, chunk.size() - row * 8);
            slots.add(TeiSlot.input((160 - inRow * 18) / 2 + i % 8 * 18, slotsTop + row * 18, List.of(chunk.get(i))));
         }

         texts.add(List.copyOf(text));
         pageSlots.add(List.copyOf(slots));
      }

      SimpleDisplay.Builder b = SimpleDisplay.builder(CATEGORY, id).size(160, maxH);
      TeiSlot selfSlot = TeiSlot.output(71, 11, List.of(self));
      b.slot(selfSlot);

      for (List<TeiSlot> ps : pageSlots) {
         ps.forEach(b::slot);
      }

      int[] page = new int[1];
      int n = pages;
      List<FormattedCharSequence>[] lazyLines = new List[1];
      b.decorate((g, f, x, y, mx, my, tick) -> {
         boolean arrows = n > 1;
         TeiDraw.fitCentered(g, f, name, x + 80, y + 1, arrows ? 128 : 156);
         if (arrows) {
            TeiDraw.button(g, x + 2, y, 12, 12, 0, 0, mx >= x + 2 && mx < x + 14 && my >= y && my < y + 12, true);
            TeiDraw.button(g, x + 146, y, 12, 12, 12, 0, mx >= x + 146 && mx < x + 158 && my >= y && my < y + 12, true);
         }

         List<FormattedCharSequence> drawn = texts.get(page[0]);
         if (lazyText != null && page[0] == 0) {
            if (lazyLines[0] == null) {
               List<FormattedCharSequence> all = f.split(lazyText, 156);
               lazyLines[0] = List.copyOf(all.subList(0, Math.min(all.size(), 8)));
            }

            drawn = lazyLines[0];
         }

         for (int i = 0; i < drawn.size(); i++) {
            g.drawString(f, drawn.get(i), x + 2, y + 32 + i * 10, -1, true);
         }
      });
      r.addDisplay(new EffectPlugin.EffectDisplay(b, selfSlot, pageSlots, page));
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

      for (EffectProviderRecipe rec : EffectData.effects()) {
         if (rec.appliesTo(effect)) {
            for (Ingredient ing : rec.providers()) {
               for (ItemStack s : ing.getItems()) {
                  add.accept(s);
               }
            }
         }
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

   private static final class EffectDisplay extends SimpleDisplay {
      private final TeiSlot self;
      private final List<List<TeiSlot>> pages;
      private final int[] page;
      private final List<List<TeiSlot>> shown = new ArrayList<>();

      EffectDisplay(SimpleDisplay.Builder b, TeiSlot self, List<List<TeiSlot>> pages, int[] page) {
         super(b);
         this.self = self;
         this.pages = pages;
         this.page = page;

         for (List<TeiSlot> p : pages) {
            List<TeiSlot> l = new ArrayList<>(p.size() + 1);
            l.add(self);
            l.addAll(p);
            this.shown.add(List.copyOf(l));
         }
      }

      @Override
      public List<TeiSlot> renderSlots() {
         return this.shown.get(this.page[0]);
      }

      @Override
      public boolean mouseClicked(double relX, double relY, int button) {
         int n = this.pages.size();
         if (n > 1 && button == 0 && relY >= 0.0 && relY < 12.0) {
            int step = relX >= 2.0 && relX < 14.0 ? -1 : (relX >= 146.0 && relX < 158.0 ? 1 : 0);
            if (step != 0) {
               this.page[0] = Math.floorMod(this.page[0] + step, n);
               Minecraft.getInstance()
                  .getSoundManager()
                  .play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
               return true;
            }
         }

         return false;
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }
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
