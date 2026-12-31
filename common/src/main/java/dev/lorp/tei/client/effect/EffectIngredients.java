package dev.lorp.tei.client.effect;

import dev.lorp.tei.client.ModIngredientStacks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class EffectIngredients {
   public static final String TYPE_ID = "tei:effect";
   public static final TagKey<MobEffect> HIDDEN = TagKey.create(Registries.MOB_EFFECT, ResourceLocation.fromNamespaceAndPath("tei", "hidden_effects"));
   private static final int TOOLTIP_WIDTH = 200;
   private static final ModIngredientStacks.Handler HANDLER = new ModIngredientStacks.Handler() {
      @Override
      public void render(GuiGraphics g, Object ingredient) {
         if (ingredient instanceof Holder<?> h) {
            g.blit(-1, -1, 0, 18, 18, Minecraft.getInstance().getMobEffectTextures().get((Holder<MobEffect>)h));
         }
      }

      @Override
      public List<Component> tooltip(Object ingredient) {
         Holder<MobEffect> effect = (Holder<MobEffect>)ingredient;
         List<Component> lines = new ArrayList<>();
         lines.add(EffectIngredients.name(effect));
         lines.addAll(EffectIngredients.wrappedDescription(effect));
         return lines;
      }

      @Override
      public String name(Object ingredient) {
         return displayName((Holder<MobEffect>)ingredient).getString();
      }

      @Override
      public String namespace(Object ingredient) {
         return ((Holder<?>)ingredient).unwrapKey().map(k -> k.location().getNamespace()).orElse("minecraft");
      }

      @Override
      public String uid(Object ingredient) {
         return ((Holder<?>)ingredient).unwrapKey().map(k -> k.location().toString()).orElse("unknown");
      }
   };

   private EffectIngredients() {
   }

   public static ItemStack stack(Holder<MobEffect> effect) {
      return ModIngredientStacks.carrier("tei:effect", "tei:effect", effect, HANDLER, true);
   }

   public static boolean isHidden(Holder<MobEffect> effect) {
      return effect.is(HIDDEN);
   }

   public static MutableComponent displayName(Holder<MobEffect> effect) {
      String key = ((MobEffect)effect.value()).getDescriptionId();
      String path = effect.unwrapKey().map(k -> k.location().getPath()).orElse(key.substring(key.lastIndexOf('.') + 1));
      StringBuilder pretty = new StringBuilder();
      for (String w : path.split("[_/]")) {
         if (!w.isEmpty()) {
            if (!pretty.isEmpty()) {
               pretty.append(' ');
            }

            pretty.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }

      return Component.translatableWithFallback(key, pretty.toString());
   }

   public static MutableComponent name(Holder<MobEffect> effect) {
      return displayName(effect).withStyle(((MobEffect)effect.value()).getCategory().getTooltipFormatting());
   }

   @Nullable
   public static boolean isEffect(ItemStack stack) {
      dev.lorp.tei.client.ModIngredientStacks.Entry e = stack.is(dev.lorp.tei.client.ModIngredientStacks.CARRIER)
         ? dev.lorp.tei.client.ModIngredientStacks.entry(stack)
         : null;
      return e != null && TYPE_ID.equals(e.typeId());
   }

   public static Component description(Holder<MobEffect> effect) {
      String key = ((MobEffect)effect.value()).getDescriptionId() + ".description";
      if (Language.getInstance().has(key)) {
         return Component.translatable(key);
      } else {
         String alt = effect.unwrapKey().map(k -> "effect." + k.location().getNamespace() + "." + k.location().getPath() + ".description").orElse(key);
         return Language.getInstance().has(alt) ? Component.translatable(alt) : null;
      }
   }

   public static List<Component> wrappedDescription(Holder<MobEffect> effect) {
      Component d = description(effect);
      List<Component> out = new ArrayList<>();
      if (d == null) {
         return out;
      } else {
         for (FormattedText line : Minecraft.getInstance().font.getSplitter().splitLines(d, 200, Style.EMPTY)) {
            out.add(Component.literal(line.getString()).withStyle(ChatFormatting.GRAY));
         }

         return out;
      }
   }

   public static List<Component> tooltip(MobEffectInstance inst, boolean showDuration) {
      List<Component> lines = new ArrayList<>();
      MutableComponent name = name(inst.getEffect());
      if (inst.getAmplifier() > 0 && inst.getAmplifier() < 10) {
         name.append(" ").append(Component.translatable("enchantment.level." + (inst.getAmplifier() + 1)));
      }

      lines.add(name);
      if (showDuration) {
         Minecraft mc = Minecraft.getInstance();
         float rate = mc.level != null ? mc.level.tickRateManager().tickrate() : 20.0F;
         lines.add(MobEffectUtil.formatDuration(inst, 1.0F, rate).copy().withStyle(ChatFormatting.DARK_GRAY));
      }

      lines.addAll(wrappedDescription(inst.getEffect()));
      return lines;
   }
}
