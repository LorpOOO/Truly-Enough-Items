package dev.lorp.tei.plugin.vanilla;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.TeiDraw;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import org.jetbrains.annotations.Nullable;

@TeiPlugin
public final class VillagerTradesPlugin implements ITeiPlugin {
   public static final TeiCategory TRADES = new TeiCategory(
      TrulyEnoughItems.id("villager_trades"),
      Component.translatable("tei.category.tei.villager_trades"),
      new ItemStack(Items.EMERALD),
      160,
      140,
      List.of(new ItemStack(Items.VILLAGER_SPAWN_EGG), new ItemStack(Items.WANDERING_TRADER_SPAWN_EGG)),
      85
   );
   private static final int SAMPLES = 12;
   private volatile List<VillagerTradesPlugin.Profession> prepared = List.of();
   private Object preparedFor;

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("villager_trades");
   }

   @Override
   public void clear() {
      this.prepared = List.of();
      this.preparedFor = null;
   }

   @Override
   public void prepare(RegistryAccess access) {
      ClientLevel world = Minecraft.getInstance().level;
      if (world != null) {
         List<Object> key = List.of(access, VillagerTrades.TRADES, VillagerTrades.WANDERING_TRADER_TRADES);
         if (!key.equals(this.preparedFor) || this.prepared.isEmpty()) {
            List<VillagerTradesPlugin.Profession> out = new ArrayList<>();

            for (Entry<VillagerProfession, Int2ObjectMap<ItemListing[]>> e : VillagerTrades.TRADES.entrySet()) {
               VillagerProfession prof = e.getKey();
               ResourceLocation pid = BuiltInRegistries.VILLAGER_PROFESSION.getKey(prof);
               List<VillagerTradesPlugin.Level> levels = new ArrayList<>();

               for (int lvl = 1; lvl <= 5; lvl++) {
                  ItemListing[] listings = (ItemListing[])e.getValue().get(lvl);
                  if (listings != null && listings.length != 0) {
                     Villager v = new Villager(EntityType.VILLAGER, world);
                     v.setVillagerData(v.getVillagerData().setProfession(prof).setLevel(lvl));
                     List<VillagerTradesPlugin.Trade> trades = new ArrayList<>();

                     for (int i = 0; i < listings.length; i++) {
                        sample(trades, v, listings[i], pid + "/" + lvl + "/" + i);
                     }

                     if (!trades.isEmpty()) {
                        levels.add(
                           new VillagerTradesPlugin.Level(
                              Component.translatable("tei.villager.level", new Object[]{Component.translatable("merchant.level." + lvl), lvl}),
                              new VillagerTradesPlugin.Shown(prof, lvl),
                              trades
                           )
                        );
                     }
                  }
               }

               if (!levels.isEmpty()) {
                  out.add(new VillagerTradesPlugin.Profession(pid.getNamespace() + "/" + pid.getPath(), professionName(pid), jobSite(prof), levels));
               }
            }

            WanderingTrader trader = new WanderingTrader(EntityType.WANDERING_TRADER, world);
            List<VillagerTradesPlugin.Level> levels = new ArrayList<>();
            ObjectIterator var17 = VillagerTrades.WANDERING_TRADER_TRADES.int2ObjectEntrySet().iterator();

            while (var17.hasNext()) {
               it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry<ItemListing[]> e = (it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry<ItemListing[]>)var17.next();
               List<VillagerTradesPlugin.Trade> trades = new ArrayList<>();
               ItemListing[] listings = (ItemListing[])e.getValue();

               for (int i = 0; i < listings.length; i++) {
                  sample(trades, trader, listings[i], "wandering/" + e.getIntKey() + "/" + i);
               }

               if (!trades.isEmpty()) {
                  levels.add(
                     new VillagerTradesPlugin.Level(
                        Component.translatable(e.getIntKey() == 1 ? "tei.villager.wandering.common" : "tei.villager.wandering.rare"),
                        new VillagerTradesPlugin.Shown(null, 0),
                        trades
                     )
                  );
               }
            }

            if (!levels.isEmpty()) {
               out.add(
                  new VillagerTradesPlugin.Profession(
                     "minecraft/wandering_trader", Component.translatable("entity.minecraft.wandering_trader"), ItemStack.EMPTY, levels
                  )
               );
            }

            this.prepared = List.copyOf(out);
            this.preparedFor = key;
         }
      }
   }

   private static ItemStack jobSite(VillagerProfession prof) {
      return BuiltInRegistries.POINT_OF_INTEREST_TYPE
         .holders()
         .filter(h -> prof.heldJobSite().test(h))
         .flatMap(h -> ((PoiType)h.value()).matchingStates().stream())
         .map(s -> new ItemStack(s.getBlock()))
         .filter(s -> !s.isEmpty())
         .findFirst()
         .orElse(ItemStack.EMPTY);
   }

   private static Component professionName(ResourceLocation pid) {
      String vanilla = "entity.minecraft.villager." + (pid.getNamespace().equals("minecraft") ? "" : pid.getNamespace() + ".") + pid.getPath();
      if (I18n.exists(vanilla)) {
         return Component.translatable(vanilla);
      } else {
         String alt = "entity." + pid.getNamespace() + ".villager." + pid.getPath();
         return I18n.exists(alt) ? Component.translatable(alt) : Component.translatable(vanilla);
      }
   }

   private static void sample(List<VillagerTradesPlugin.Trade> out, AbstractVillager entity, ItemListing listing, String key) {
      List<ItemStack> a = new ArrayList<>();
      List<ItemStack> b = new ArrayList<>();
      List<ItemStack> r = new ArrayList<>();
      Set<String> seen = new HashSet<>();
      int maxUses = 0;
      int xp = 0;

      for (int seed = 0; seed < 12; seed++) {
         MerchantOffer offer;
         try {
            offer = listing.getOffer(entity, RandomSource.create((long)seed * 31L + (long)key.hashCode()));
         } catch (Throwable var15) {
            continue;
         }

         if (offer != null && !offer.getResult().isEmpty()) {
            ItemStack ca = offer.getCostA();
            ItemStack cb = offer.getCostB();
            ItemStack res = offer.getResult();
            if (seen.add(ca + "|" + ca.getComponentsPatch() + "|" + cb + "|" + res + "|" + res.getComponentsPatch())) {
               a.add(ca.copy());
               b.add(cb.copy());
               r.add(res.copy());
               maxUses = offer.getMaxUses();
               xp = offer.getXp();
            }
         }
      }

      if (!r.isEmpty()) {
         out.add(new VillagerTradesPlugin.Trade(a, b, r, maxUses, xp));
      }
   }

   @Override
   public void register(TeiRegistry registry) {
      registry.addCategory(TRADES);
      ResourceLocation widgets = TrulyEnoughItems.id("textures/gui/widgets.png");
      dev.lorp.tei.api.CategoryIcons.register(TRADES.id(), (g, x, y) -> {
         g.pose().pushPose();
         g.pose().translate(x + 3.0F, y + 2.0F, 0.0F);
         g.pose().scale(1.25F, 1.25F, 1.0F);
         g.blit(widgets, 0, 0, 0.0F, 224.0F, 8, 11, 256, 256);
         g.pose().popPose();
      });

      for (VillagerTradesPlugin.Profession p : this.prepared) {
         registry.addDisplay(new VillagerTradesPlugin.ProfessionDisplay(p));
      }
   }

   static record Level(Component name, VillagerTradesPlugin.Shown shown, List<VillagerTradesPlugin.Trade> trades) {
      @Nullable
      AbstractVillager entity() {
         return this.shown.entity();
      }
   }

   static final class Shown {
      @Nullable
      private final VillagerProfession profession;
      private final int level;
      private java.lang.ref.WeakReference<AbstractVillager> cached = new java.lang.ref.WeakReference<>(null);

      Shown(@Nullable VillagerProfession profession, int level) {
         this.profession = profession;
         this.level = level;
      }

      @Nullable
      AbstractVillager entity() {
         ClientLevel world = Minecraft.getInstance().level;
         if (world == null) {
            return null;
         }

         AbstractVillager e = this.cached.get();
         if (e == null || e.level() != world) {
            if (this.profession == null) {
               e = new WanderingTrader(EntityType.WANDERING_TRADER, world);
            } else {
               Villager v = new Villager(EntityType.VILLAGER, world);
               v.setVillagerData(v.getVillagerData().setProfession(this.profession).setLevel(this.level));
               e = v;
            }

            this.cached = new java.lang.ref.WeakReference<>(e);
         }

         return e;
      }
   }

   static record Profession(String key, Component name, ItemStack jobSite, List<VillagerTradesPlugin.Level> levels) {
   }

   static final class ProfessionDisplay implements TeiDisplay {
      private static final int W = 160;
      private static final int H = 143;
      private static final int TOP = 15;
      private static final int LIST_X = 38;
      private static final int HEADER = 11;
      private static final int ROW = 19;
      private final VillagerTradesPlugin.Profession prof;
      private final ResourceLocation id;
      private final List<TeiSlot> all = new ArrayList<>();
      private final List<Object[]> rows = new ArrayList<>();
      private final int contentHeight;
      private int scroll;

      ProfessionDisplay(VillagerTradesPlugin.Profession prof) {
         this.prof = prof;
         this.id = TrulyEnoughItems.id("trades/" + prof.key());
         int y = 0;

         for (VillagerTradesPlugin.Level lvl : prof.levels()) {
            this.rows.add(new Object[]{lvl, null, y});
            y += 11;

            for (VillagerTradesPlugin.Trade t : lvl.trades()) {
               this.rows.add(new Object[]{lvl, t, y});
               this.all.add(TeiSlot.input(38, y, t.costA()));
               this.all.add(TeiSlot.input(56, y, t.costB()));
               this.all.add(TeiSlot.output(102, y, t.result()));
               y += 19;
            }
         }

         this.contentHeight = y;
         if (!prof.jobSite().isEmpty()) {
            this.all.add(TeiSlot.input(9, 99, List.of(prof.jobSite())));
         }
      }

      @Nullable
      @Override
      public ResourceLocation id() {
         return this.id;
      }

      @Override
      public TeiCategory category() {
         return VillagerTradesPlugin.TRADES;
      }

      @Override
      public List<TeiSlot> slots() {
         return this.all;
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }

      @Nullable
      @Override
      public TeiDisplay withoutHiddenItems() {
         List<VillagerTradesPlugin.Level> levels = new ArrayList<>();
         boolean same = true;
         for (VillagerTradesPlugin.Level l : this.prof.levels()) {
            List<VillagerTradesPlugin.Trade> kept = l.trades().stream().filter(VillagerTradesPlugin.Trade::shown).toList();
            same &= kept.size() == l.trades().size();
            if (!kept.isEmpty()) {
               levels.add(kept.size() == l.trades().size() ? l : new VillagerTradesPlugin.Level(l.name(), l.shown(), kept));
            }
         }

         return same
            ? this
            : levels.isEmpty()
               ? null
               : new VillagerTradesPlugin.ProfessionDisplay(new VillagerTradesPlugin.Profession(this.prof.key(), this.prof.name(), this.prof.jobSite(), levels));
      }

      private int maxScroll() {
         return Math.max(0, this.contentHeight + 4 - (this.h() - 15));
      }

      private int h() {
         return Math.max(80, Math.min(143, RecipeScreen.verticalRecipeSpace(VillagerTradesPlugin.TRADES)));
      }

      @Override
      public int height() {
         return this.h();
      }

      @Override
      public List<TeiSlot> renderSlots() {
         List<TeiSlot> out = new ArrayList<>();

         for (TeiSlot s : this.all) {
            if (s.x() < 36) {
               out.add(new TeiSlot(s.x(), this.h() - 44, s.stacks(), s.role(), s.large(), s.amount(), s.note(), s.drawBack()));
            } else {
               int y = s.y() - this.scroll + 15;
               if (y >= 15 && y + 18 <= this.h()) {
                  out.add(new TeiSlot(s.x(), y, s.stacks(), s.role(), s.large(), s.amount(), s.note(), s.drawBack()));
               }
            }
         }

         return out;
      }

      @Override
      public boolean mouseScrolled(double relX, double relY, double delta) {
         if (!(relX < 36.0) && this.maxScroll() != 0) {
            int max = this.maxScroll();
            int next = this.scroll;
            if (delta < 0.0) {
               next = max;

               for (Object[] r : this.rows) {
                  if ((Integer)r[2] > this.scroll) {
                     next = Math.min((Integer)r[2], max);
                     break;
                  }
               }
            } else {
               next = 0;

               for (Object[] rx : this.rows) {
                  if ((Integer)rx[2] < this.scroll) {
                     next = (Integer)rx[2];
                  }
               }
            }

            this.scroll = Mth.clamp(next, 0, max);
            return true;
         } else {
            return false;
         }
      }

      @Nullable
      private VillagerTradesPlugin.Level levelAtTop() {
         VillagerTradesPlugin.Level current = null;

         for (Object[] r : this.rows) {
            if ((Integer)r[2] > this.scroll + 4) {
               break;
            }

            current = (VillagerTradesPlugin.Level)r[0];
         }

         return current != null ? current : this.prof.levels().getFirst();
      }

      @Override
      public void render(GuiGraphics g, Font font, int x, int y, int mx, int my, long tick) {
         this.scroll = Mth.clamp(this.scroll, 0, this.maxScroll());
         TeiDraw.fit(g, font, this.prof.name(), x, y + 4, this.maxScroll() > 0 ? W - 4 : W);
         VillagerTradesPlugin.Level shown = this.levelAtTop();
         int entityBottom = this.h() - 36;
         AbstractVillager entity = shown.entity();
         if (entity != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x, y + 15, x + 36, y + entityBottom, 24, 0.0625F, (float)mx, (float)my, entity);
         }

         g.enableScissor(x + 38 - 2, y + 15, x + 160, y + this.h());

         for (Object[] r : this.rows) {
            int ry = (Integer)r[2] - this.scroll + 15 + y;
            int rh = r[1] == null ? 11 : 18;
            if (ry >= y + 15 && ry + rh <= y + this.h()) {
               if (r[1] == null) {
                  TeiDraw.fit(g, font, ((VillagerTradesPlugin.Level)r[0]).name(), x + 38, ry, 116);
               } else {
                  TeiDraw.emptyArrow(g, x + 38 + 38, ry + 1);
               }
            }
         }

         g.disableScissor();
         int max = this.maxScroll();
         if (max > 0) {
            int top = -1;
            int bottom = this.h() + 1;
            int track = bottom - top;
            int thumb = Mth.clamp(track * (this.h() - 15) / (this.contentHeight + 4), 8, track);
            int ty = y + top + (this.scroll >= max ? track - thumb : (track - thumb) * this.scroll / max);
            g.fill(x + 160 - 2, y + top, x + 160, y + bottom, 1426063360);
            g.fill(x + 160 - 2, ty, x + 160, ty + thumb, -1);
         }
      }

      @Override
      public List<Component> tooltip(int relX, int relY) {
         if (relX >= 76 && relX < 100 && relY >= 15) {
            int cy = relY - 15 + this.scroll;

            for (Object[] r : this.rows) {
               if (r[1] instanceof VillagerTradesPlugin.Trade t && cy >= (Integer)r[2] && cy < (Integer)r[2] + 18) {
                  return List.of(
                     Component.translatable("tei.villager.max_uses", new Object[]{t.maxUses()}),
                     Component.translatable("tei.villager.xp", new Object[]{t.xp()})
                  );
               }
            }

            return List.of();
         } else {
            return List.of();
         }
      }
   }

   static record Trade(List<ItemStack> costA, List<ItemStack> costB, List<ItemStack> result, int maxUses, int xp) {
      boolean shown() {
         return Stream.of(this.costA, this.costB, this.result).allMatch(l -> l.isEmpty() || !dev.lorp.tei.client.HiddenStacks.visible(l).isEmpty());
      }

   }
}
