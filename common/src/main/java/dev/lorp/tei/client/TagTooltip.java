package dev.lorp.tei.client;

import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.ClientServices;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

public record TagTooltip(List<ItemStack> stacks, List<TeiFluidStack> fluids) implements TooltipComponent {
   private static final int MAX_DISPLAYED = 63;
   private static final Map<List<ItemStack>, Optional<TagKey<Item>>> CACHE = new com.google.common.collect.MapMaker().weakKeys().makeMap();
   private static volatile int generation;
   private static final Map<List<ItemStack>, TagKey<Item>> KNOWN = new com.google.common.collect.MapMaker().weakKeys().makeMap();
   private static final Map<List<TeiFluidStack>, Optional<TagKey<Fluid>>> FLUID_CACHE = new com.google.common.collect.MapMaker().weakKeys().makeMap();
   private static final Map<List<ItemStack>, Optional<List<TagTooltip.Entry>>> LIST_CACHE = new com.google.common.collect.MapMaker().weakKeys().makeMap();
   private static final Map<List<TeiFluidStack>, Optional<List<TagTooltip.Entry>>> FLUID_LIST_CACHE = new com.google.common.collect.MapMaker().weakKeys().makeMap();

   public TagTooltip(List<ItemStack> stacks) {
      this(stacks, List.of());
   }

   public static TagTooltip ofFluids(List<TeiFluidStack> fluids) {
      return new TagTooltip(List.of(), gridFluids(fluids));
   }

   public static int generation() {
      return generation;
   }

   public static synchronized void invalidate() {
      generation++;
      TeiTags.invalidate();
      CACHE.clear();
      FLUID_CACHE.clear();
      LIST_CACHE.clear();
      FLUID_LIST_CACHE.clear();
   }

   @Nullable
   public static TagKey<Item> tagOf(@Nullable net.minecraft.world.item.crafting.Ingredient ingredient) {
      net.minecraft.world.item.crafting.Ingredient.Value[] values = ingredient == null ? null : ingredient.values;
      return values != null && values.length == 1 && values[0] instanceof net.minecraft.world.item.crafting.Ingredient.TagValue tv ? tv.tag() : null;
   }

   public static void remember(List<ItemStack> stacks, @Nullable TagKey<Item> tag) {
      if (dev.lorp.tei.core.StackPool.interned(stacks)) {
         return;
      }

      if (tag == null || stacks.isEmpty()) {
         KNOWN.remove(stacks);
      } else {
         KNOWN.put(stacks, tag);
      }
   }

   @Nullable
   public static TagKey<Item> known(List<ItemStack> stacks) {
      if (stacks.isEmpty()) {
         return null;
      } else {
         return dev.lorp.tei.core.StackPool.interned(stacks) ? (TagKey<Item>)dev.lorp.tei.core.StackPool.mark(stacks) : KNOWN.get(stacks);
      }
   }

   @Nullable
   public static TagKey<Item> find(List<ItemStack> stacks) {
      TagKey<Item> known = known(stacks);
      if (known != null && !TeiTags.values(known).isEmpty()) {
         return known;
      }

      return stacks.size() < 2 ? null : CACHE.computeIfAbsent(stacks, s -> {
         Map<Item, ItemStack> seen = new HashMap<>();

         for (ItemStack st : s) {
            if (!st.isEmpty()) {
               ItemStack prev = seen.putIfAbsent(st.getItem(), st);
               if (prev != null && !dev.lorp.tei.core.StackIdentity.same(prev, st)) {
                  return Optional.empty();
               }
            }
         }

         return Optional.ofNullable(TeiTags.exactItems(new HashSet<>(seen.keySet())));
      }).orElse(null);
   }

   @Nullable
   public static TagKey<Fluid> findFluid(List<TeiFluidStack> fluids) {
      return fluids.size() < 2 ? null : FLUID_CACHE.computeIfAbsent(fluids, s -> {
         Map<Fluid, TeiFluidStack> seen = sourceFluids((List<TeiFluidStack>)s);
         return seen == null ? Optional.empty() : Optional.ofNullable(TeiTags.exactFluids(new HashSet<>(seen.keySet())));
      }).orElse(null);
   }

   @Nullable
   private static Map<Fluid, TeiFluidStack> sourceFluids(List<TeiFluidStack> s) {
      Map<Fluid, TeiFluidStack> seen = new LinkedHashMap<>();

      for (TeiFluidStack f : s) {
         if (!f.isEmpty() && !TeiTags.isFlowingVariant(f.getFluid())) {
            TeiFluidStack prev = seen.putIfAbsent(f.getFluid(), f);
            if (prev != null && !TeiFluidStack.isSameFluidSameComponents(prev, f)) {
               return null;
            }
         }
      }

      return seen;
   }

   public static List<TeiFluidStack> gridFluids(List<TeiFluidStack> fluids) {
      Map<Fluid, TeiFluidStack> seen = sourceFluids(fluids);
      return seen != null && seen.size() >= 2 ? List.copyOf(seen.values()) : fluids;
   }

   public static ClientTooltipComponent text(Component c) {
      return ClientTooltipComponent.create(c.getVisualOrderText());
   }

   public static TagTooltip.Entry current(List<TagTooltip.Entry> entries) {
      return entries.get((int)(CycleClock.seconds() % (long)entries.size()));
   }

   public static <T> T rotating(@Nullable TagKey<?> tag, List<T> choices, long turn) {
      return choices.size() < 2 || tag == null || TeiTags.hasIcon(tag) ? choices.getFirst() : choices.get((int)(turn % (long)choices.size()));
   }

   public static long turn(List<TagTooltip.Entry> entries) {
      return CycleClock.seconds() / (long)entries.size();
   }

   @Nullable
   public static List<TagTooltip.Entry> list(List<ItemStack> stacks) {
      return stacks.size() < 2 ? null : LIST_CACHE.computeIfAbsent(stacks, s -> {
         if (find((List<ItemStack>)s) != null) {
            return Optional.empty();
         } else {
            Map<Item, ItemStack> seen = new LinkedHashMap<>();

            for (ItemStack st : s) {
               if (!st.isEmpty()) {
                  ItemStack prev = seen.putIfAbsent(st.getItem(), st);
                  if (prev != null && !dev.lorp.tei.core.StackIdentity.same(prev, st)) {
                     return Optional.empty();
                  }
               }
            }

            List<TagKey<Item>> keys = TeiTags.coverItems(seen.keySet());
            if (keys.isEmpty()) {
               return Optional.empty();
            } else {
               Set<Item> inTags = new HashSet<>();

               for (TagKey<Item> k : keys) {
                  inTags.addAll(TeiTags.values(k));
               }

               List<TagTooltip.Entry> out = new ArrayList<>();

               for (ItemStack stx : seen.values()) {
                  if (!inTags.contains(stx.getItem())) {
                     out.add(new TagTooltip.Entry(null, List.of(stx), List.of()));
                  }
               }

               for (TagKey<Item> k : keys) {
                  Set<Item> values = new HashSet<>(TeiTags.values(k));
                  List<ItemStack> in = seen.values().stream().filter(stxx -> values.contains(stxx.getItem())).toList();
                  out.add(new TagTooltip.Entry(k, in, List.of()));
               }

               return Optional.of(List.copyOf(out));
            }
         }
      }).orElse(null);
   }

   @Nullable
   public static List<TagTooltip.Entry> visibleList(List<ItemStack> stacks) {
      List<TagTooltip.Entry> entries = list(stacks);
      if (entries == null || HiddenStacks.visible(stacks) == stacks) {
         return entries;
      }

      List<TagTooltip.Entry> out = new ArrayList<>(entries.size());
      for (TagTooltip.Entry e : entries) {
         List<ItemStack> shown = HiddenStacks.visible(e.stacks());
         if (!shown.isEmpty()) {
            out.add(shown == e.stacks() ? e : new TagTooltip.Entry(e.tag(), shown, e.fluids()));
         }
      }

      return out.isEmpty() || out.size() == 1 && out.getFirst().tag() == null ? null : out;
   }

   @Nullable
   public static List<TagTooltip.Entry> fluidList(List<TeiFluidStack> fluids) {
      return fluids.size() < 2 ? null : FLUID_LIST_CACHE.computeIfAbsent(fluids, s -> {
         if (findFluid((List<TeiFluidStack>)s) != null) {
            return Optional.empty();
         } else {
            Map<Fluid, TeiFluidStack> seen = sourceFluids((List<TeiFluidStack>)s);
            if (seen != null && seen.size() >= 2) {
               List<TagKey<Fluid>> keys = TeiTags.coverFluids(seen.keySet());
               if (keys.isEmpty()) {
                  return Optional.empty();
               } else {
                  Set<Fluid> inTags = new HashSet<>();

                  for (TagKey<Fluid> k : keys) {
                     inTags.addAll(TeiTags.fluidValues(k));
                  }

                  List<TagTooltip.Entry> out = new ArrayList<>();

                  for (TeiFluidStack f : seen.values()) {
                     if (!inTags.contains(f.getFluid())) {
                        out.add(new TagTooltip.Entry(null, List.of(), List.of(f)));
                     }
                  }

                  for (TagKey<Fluid> k : keys) {
                     Set<Fluid> values = new HashSet<>(TeiTags.fluidValues(k));
                     out.add(new TagTooltip.Entry(k, List.of(), seen.values().stream().filter(fx -> values.contains(fx.getFluid())).toList()));
                  }

                  return Optional.of(List.copyOf(out));
               }
            } else {
               return Optional.empty();
            }
         }
      }).orElse(null);
   }

   public static List<ClientTooltipComponent> listTooltip(List<TagTooltip.Entry> entries) {
      return listTooltip(entries, 0L);
   }

   public static List<ClientTooltipComponent> listTooltip(List<TagTooltip.Entry> entries, long fluidAmount) {
      List<ClientTooltipComponent> out = new ArrayList<>();
      out.add(new TagTooltip.EntryGrid(entries));
      out.addAll(current(entries).tooltip(fluidAmount));
      return out;
   }

   public static Component accepts() {
      return Component.translatable("tei.tooltip.accepts");
   }

   public static Component name(TagKey<?> tag, String kind) {
      return TeiTags.name(tag);
   }

   @Nullable
   public static Component modLine(String namespace) {
      return Services.PLATFORM.modName(namespace).map(n -> Component.literal(n).withStyle(ChatFormatting.BLUE)).orElse(null);
   }

   public static Component name(TagKey<Item> tag) {
      return TeiTags.name(tag);
   }

   public static final class Client implements ClientTooltipComponent {
      private final List<ItemStack> stacks;
      private final List<TeiFluidStack> fluids;

      public Client(TagTooltip data) {
         this.stacks = data.stacks;
         this.fluids = data.fluids;
      }

      private int count() {
         return this.stacks.isEmpty() ? this.fluids.size() : this.stacks.size();
      }

      private int columns() {
         int s = this.count();
         return s < 4 ? s : (s > 16 ? 8 : 4);
      }

      public int getHeight() {
         int s = Math.min(this.count(), 63);
         return ((s - 1) / this.columns() + 1) * 18;
      }

      public int getWidth(Font font) {
         return 18 * this.columns();
      }

      public static void drawFluid(GuiGraphics g, TeiFluidStack f, int x, int y) {
         TextureAtlasSprite sprite = ClientServices.CLIENT.fluidSprite(f);
         if (sprite != null) {
            int c = ClientServices.CLIENT.fluidTint(f);
            float a = (float)(c >> 24 & 0xFF) / 255.0F;
            g.blit(x, y, 0, 16, 16, sprite, (float)(c >> 16 & 0xFF) / 255.0F, (float)(c >> 8 & 0xFF) / 255.0F, (float)(c & 0xFF) / 255.0F, a == 0.0F ? 1.0F : a);
         }
      }

      public void renderImage(Font font, int x, int y, GuiGraphics g) {
         int sw = this.columns();

         for (int i = 0; i < this.count() && i < 63; i++) {
            int ix = x + i % sw * 18;
            int iy = y + i / sw * 18;
            if (!this.stacks.isEmpty()) {
               g.renderItem(this.stacks.get(i), ix, iy);
            } else {
               drawFluid(g, this.fluids.get(i), ix, iy);
            }
         }

         if (this.count() > 63) {
            g.blit(TeiDraw.WIDGETS, x + this.getWidth(font) - 14, y + this.getHeight() - 8, 0, 192, 9, 3);
         }
      }
   }

   public static record Entry(@Nullable TagKey<?> tag, List<ItemStack> stacks, List<TeiFluidStack> fluids) {
      public ItemStack icon(long turn) {
         return this.stacks.isEmpty() ? ItemStack.EMPTY : rotating(this.tag, this.stacks, turn);
      }

      public void render(GuiGraphics g, int x, int y, boolean marker, long turn) {
         if (this.tag == null || !TeiTags.renderModel(g, this.tag, x, y)) {
            if (!this.stacks.isEmpty()) {
               g.renderItem(this.icon(turn), x, y);
            } else if (!this.fluids.isEmpty()) {
               TagTooltip.Client.drawFluid(g, rotating(this.tag, this.fluids, turn), x, y);
            }
         }

         if (marker && this.tag != null) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            TeiDraw.tex(g, TeiDraw.WIDGETS, x, y + 12, 0, 252, 4, 4);
            g.pose().popPose();
         }
      }

      public List<ClientTooltipComponent> tooltip() {
         return this.tooltip(0L);
      }

      public List<ClientTooltipComponent> tooltip(long fluidAmount) {
         Minecraft mc = Minecraft.getInstance();
         List<ClientTooltipComponent> out = new ArrayList<>();
         if (this.tag != null) {
            out.add(TagTooltip.text(TeiTags.name(this.tag)));
            if (mc.options.advancedItemTooltips) {
               out.add(TagTooltip.text(Component.literal("#" + this.tag.location()).withStyle(ChatFormatting.DARK_GRAY)));
            }

            if (!this.fluids.isEmpty() && fluidAmount > 0L) {
               out.add(TagTooltip.text(FluidAmounts.text(fluidAmount).copy().withStyle(ChatFormatting.GRAY)));
            }

            Component mod = TagTooltip.modLine(this.tag.location().getNamespace());
            if (mod != null) {
               out.add(TagTooltip.text(mod));
            }

            out.add(new TagTooltip.Client(new TagTooltip(this.stacks, this.fluids)));
         } else if (!this.stacks.isEmpty()) {
            for (Component c : Screen.getTooltipFromItem(mc, this.stacks.getFirst())) {
               out.add(TagTooltip.text(c));
            }
         } else if (!this.fluids.isEmpty()) {
            TeiFluidStack f = this.fluids.getFirst();
            out.add(TagTooltip.text(f.getHoverName()));
            if (fluidAmount > 0L) {
               out.add(TagTooltip.text(FluidAmounts.text(fluidAmount).copy().withStyle(ChatFormatting.GRAY)));
            }

            String ns = BuiltInRegistries.FLUID.getKey(f.getFluid()).getNamespace();
            Component mod = TagTooltip.modLine(ns);
            out.add(TagTooltip.text((Component)(mod != null ? mod : Component.literal(ns).withStyle(ChatFormatting.BLUE))));
         }

         return out;
      }
   }

   public static record EntryGrid(List<TagTooltip.Entry> entries) implements ClientTooltipComponent {
      private int columns() {
         int s = this.entries.size();
         return s < 4 ? s : (s > 16 ? 8 : 4);
      }

      public int getHeight() {
         int s = Math.min(this.entries.size(), 63);
         return ((s - 1) / this.columns() + 1) * 18;
      }

      public int getWidth(Font font) {
         return 18 * this.columns();
      }

      public void renderImage(Font font, int x, int y, GuiGraphics g) {
         int sw = this.columns();

         for (int i = 0; i < this.entries.size() && i < 63; i++) {
            this.entries.get(i).render(g, x + i % sw * 18, y + i / sw * 18, true, CycleClock.seconds());
         }

         if (this.entries.size() > 63) {
            g.blit(TeiDraw.WIDGETS, x + this.getWidth(font) - 14, y + this.getHeight() - 8, 0, 192, 9, 3);
         }
      }
   }
}
