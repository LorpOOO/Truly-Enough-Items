package dev.lorp.tei.plugin.structure;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.loot.LootData;
import dev.lorp.tei.loot.LootInfo;
import dev.lorp.tei.structure.StructureData;
import dev.lorp.tei.structure.StructureInfo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

@TeiPlugin
public final class StructurePlugin implements ITeiPlugin {
   private static final int W = 162;
   private static final int COLS = 9;
   private static final int LOOT_ROWS = 4;
   private static final int MOB_ROWS = 2;
   private static final int HEADER = 34;
   private static final int MAX_BIOME_LINES = 30;
   private static final int BIOMES_Y = 21;
   private static final int BIOMES_W = 79;
   private static final int BIOMES_H = 10;
   public static final TeiCategory STRUCTURES = new TeiCategory(
      TrulyEnoughItems.id("structures"), Component.translatable("tei.category.tei.structures"), new ItemStack(Items.FILLED_MAP), 162, 60, List.of(), 110
   );
   private static final Map<String, Item> ICONS = new LinkedHashMap<>();

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("structures");
   }

   @Override
   public void register(TeiRegistry r) {
      List<StructureInfo> structures = StructureData.structures();
      if (!structures.isEmpty() && !dev.lorp.tei.api.TeiMenus.replaced(STRUCTURES)) {
         r.addCategory(STRUCTURES);
         Map<ResourceLocation, LootInfo> loot = new HashMap<>();

         for (LootInfo info : LootData.tables()) {
            loot.put(info.table(), info);
         }

         List<SimpleDisplay> out = new ArrayList<>();

         for (StructureInfo s : structures) {
            try {
               build(s, loot, out);
            } catch (Throwable var8) {
               TrulyEnoughItems.LOGGER.debug("[TEI] structure display {} failed", s.id(), var8);
            }
         }

         r.addDisplays(out);
      }
   }

   private static void build(StructureInfo s, Map<ResourceLocation, LootInfo> lootTables, List<SimpleDisplay> out) {
      Component title = name(s.id());
      ItemStack icon = new ItemStack(icon(s.id()));
      Map<String, StructurePlugin.Found> merged = new LinkedHashMap<>();

      for (ResourceLocation table : s.loot()) {
         LootInfo info = lootTables.get(table);
         if (info != null) {
            for (LootInfo.Drop d : info.drops()) {
               if (!d.stacks().isEmpty()) {
                  String key = BuiltInRegistries.ITEM.getKey(d.stacks().getFirst().getItem()) + "#" + d.stacks().size();
                  StructurePlugin.Found old = merged.get(key);
                  if (old == null) {
                     merged.put(key, new StructurePlugin.Found(d.stacks(), new ArrayList<>(List.of(table)), d.chance(), d.min(), d.max()));
                  } else {
                     if (!old.tables.contains(table)) {
                        old.tables.add(table);
                     }

                     merged.put(
                        key,
                        new StructurePlugin.Found(
                           old.stacks, old.tables, Math.max(old.chance, d.chance()), Math.min(old.min, d.min()), Math.max(old.max, d.max())
                        )
                     );
                  }
               }
            }
         }
      }

      List<StructurePlugin.Found> drops = new ArrayList<>(merged.values());
      List<ItemStack> eggs = new ArrayList<>();
      List<Component> otherMobs = new ArrayList<>();

      for (ResourceLocation e : s.entities()) {
         EntityType<?> type = (EntityType<?>)BuiltInRegistries.ENTITY_TYPE.get(e);
         SpawnEggItem egg = SpawnEggItem.byId(type);
         if (egg != null) {
            eggs.add(new ItemStack(egg));
         } else if (type.getCategory() != MobCategory.MISC) {
            otherMobs.add(type.getDescription());
         }
      }

      if (eggs.size() > 18) {
         eggs = eggs.subList(0, 18);
      }

      int mobRows = eggs.isEmpty() ? 0 : (eggs.size() - 1) / 9 + 1;
      List<Component> titleTip = titleTooltip(s, title, otherMobs);
      List<Component> biomeTip = biomeTooltip(s);
      List<Component> biomeTipAll = biomeTooltip(s, true);
      List<Component> placeTip = placementTooltip(s);
      Component dims = dimensions(s);
      Component biomeLine = Component.translatable("tei.structure.biomes", new Object[]{s.biomes().size()}).withStyle(ChatFormatting.UNDERLINE);
      Component placeLine = placementLine(s);
      int perPage = 36;
      int pages = Math.max(1, (drops.size() - 1) / perPage + 1);

      for (int page = 0; page < pages; page++) {
         List<StructurePlugin.Found> chunk = drops.isEmpty() ? List.of() : drops.subList(page * perPage, Math.min(drops.size(), (page + 1) * perPage));
         int mobTop = 34;
         int lootTop = mobTop + mobRows * 18 + (mobRows > 0 && !chunk.isEmpty() ? 4 : 0);
         int lootRows = chunk.isEmpty() ? 0 : (chunk.size() - 1) / 9 + 1;
         int h = Math.max(34, lootTop + lootRows * 18);
         ResourceLocation id = TrulyEnoughItems.id("structure/" + s.id().getNamespace() + "/" + s.id().getPath() + (page == 0 ? "" : "/" + page));
         Component shownTitle = (Component)(pages > 1 ? title.copy().append(" (" + (page + 1) + "/" + pages + ")") : title);
         SimpleDisplay.Builder b = SimpleDisplay.builder(STRUCTURES, id).size(162, h);

         for (int i = 0; i < eggs.size(); i++) {
            b.slot(
               TeiSlot.input(i % 9 * 18, mobTop + i / 9 * 18, List.of(eggs.get(i)))
                  .withNote(Component.translatable("tei.structure.mob").withStyle(ChatFormatting.GRAY))
            );
         }

         List<String> counts = new ArrayList<>();
         List<Boolean> ranges = new ArrayList<>();

         for (int i = 0; i < chunk.size(); i++) {
            StructurePlugin.Found dx = chunk.get(i);
            b.slot(TeiSlot.output(i % 9 * 18, lootTop + i / 9 * 18, dx.stacks).withNote(describe(dx)));
            boolean range = dx.min != dx.max;
            counts.add(range ? dx.min + "-" + dx.max : (dx.max > 1 ? String.valueOf(dx.max) : ""));
            ranges.add(range);
         }

         b.tooltip(0, 0, 162, 20, titleTip);
         b.tooltip(0, BIOMES_Y, BIOMES_W, BIOMES_H, biomeTip, biomeTipAll);
         b.tooltip(81, 21, 81, 10, placeTip);
         b.decorate((g, font, x, y, mx, my, tick) -> {
            g.renderItem(icon, x, y + 1);
            TeiDraw.fit(g, font, shownTitle, x + 20, y + 1, 142);
            TeiDraw.fit(g, font, dims, x + 20, y + 11, 142, -5592406, false);
            TeiDraw.fit(g, font, biomeLine, x, y + 22, 77, -1, false);
            TeiDraw.fit(g, font, placeLine, x + 81, y + 22, 81, -5592406, false);
         });
         b.overlay((g, font, x, y) -> {
            for (int i = 0; i < counts.size(); i++) {
               String c = counts.get(i);
               if (!c.isEmpty()) {
                  int sx = x + i % 9 * 18;
                  int sy = y + lootTop + i / 9 * 18;
                  g.pose().pushPose();
                  if (ranges.get(i)) {
                     g.pose().translate((float)(sx + 17), (float)(sy + 13), 200.0F);
                     g.pose().scale(0.5F, 0.5F, 0.5F);
                     g.drawString(font, c, -font.width(c), 0, 16777215, false);
                  } else {
                     g.pose().translate((float)(sx + 18), (float)(sy + 10), 200.0F);
                     g.drawString(font, c, -font.width(c), 0, 16777215, true);
                  }

                  g.pose().popPose();
               }
            }
         });
         out.add(new StructurePlugin.StructureDisplay(b, s.biomes()));
      }
   }

   private static Component describe(StructurePlugin.Found d) {
      String pct = d.chance >= 0.995F ? "100" : TeiDraw.number((double)(d.chance * 100.0F));
      MutableComponent c = Component.translatable("tei.loot.chance", new Object[]{pct});
      if (d.min != d.max || d.max != 1) {
         c.append(" · ").append(Component.translatable("tei.loot.count", new Object[]{d.min == d.max ? String.valueOf(d.max) : d.min + "–" + d.max}));
      }

      String from = pretty(d.tables.getFirst()) + (d.tables.size() > 1 ? " +" + (d.tables.size() - 1) : "");
      c.append(" · ").append(Component.translatable("tei.structure.loot_from", new Object[]{from}));
      return c;
   }

   private static List<Component> titleTooltip(StructureInfo s, Component title, List<Component> otherMobs) {
      List<Component> lines = new ArrayList<>();
      lines.add(title);
      lines.add(Component.literal(s.id().toString()).withStyle(ChatFormatting.DARK_GRAY));
      lines.add(Component.translatable("tei.structure.type", new Object[]{s.type().toString()}).withStyle(ChatFormatting.GRAY));
      lines.add(Component.translatable("tei.structure.step", new Object[]{s.step()}).withStyle(ChatFormatting.GRAY));
      lines.add(Component.translatable("tei.structure.terrain", new Object[]{s.terrain()}).withStyle(ChatFormatting.GRAY));
      if (s.templates() > 0) {
         lines.add(Component.translatable("tei.structure.templates", new Object[]{s.templates()}).withStyle(ChatFormatting.GRAY));
      }

      if (!otherMobs.isEmpty()) {
         MutableComponent m = Component.empty();

         for (int i = 0; i < otherMobs.size(); i++) {
            if (i > 0) {
               m.append(", ");
            }

            m.append(otherMobs.get(i));
         }

         lines.add(Component.translatable("tei.structure.mobs.other", new Object[]{m}).withStyle(ChatFormatting.GRAY));
      }

      if (!s.loot().isEmpty()) {
         lines.add(Component.translatable("tei.structure.loot_tables").withStyle(ChatFormatting.GRAY));

         for (ResourceLocation t : s.loot()) {
            lines.add(Component.literal(" " + t).withStyle(ChatFormatting.DARK_GRAY));
         }
      }

      return lines;
   }

   private static List<Component> biomeTooltip(StructureInfo s) {
      return biomeTooltip(s, false);
   }

   private static List<Component> biomeTooltip(StructureInfo s, boolean expanded) {
      List<Component> lines = new ArrayList<>();
      if (s.biomes().isEmpty()) {
         lines.add(Component.translatable("tei.structure.no_biomes"));
         return lines;
      } else {
         lines.add(Component.translatable("tei.structure.biomes", new Object[]{s.biomes().size()}));
         List<ResourceLocation> biomes = s.biomes();

         List<Component> names = new ArrayList<>(biomes.size());
         for (ResourceLocation b : biomes) {
            names.add(Component.translatableWithFallback("biome." + b.getNamespace() + "." + b.getPath(), prettyLast(b)));
         }

         dev.lorp.tei.client.LongList.append(lines, names, 30, ChatFormatting.GRAY, expanded);
         lines.add(Component.translatable("tei.biome.click_all").withStyle(ChatFormatting.DARK_GRAY));

         return lines;
      }
   }

   public static Component placementLine(StructureInfo s) {
      if (s.sets().isEmpty()) {
         return Component.translatable("tei.structure.no_placement");
      } else {
         StructureInfo.SetInfo set = s.sets().getFirst();
         if (set.c() > 0) {
            return Component.translatable("tei.structure.rings", new Object[]{set.c()});
         } else {
            return set.a() > 0
               ? Component.translatable("tei.structure.spacing", new Object[]{set.a(), set.b()})
               : Component.literal(prettyLast(set.placement()));
         }
      }
   }

   private static List<Component> placementTooltip(StructureInfo s) {
      List<Component> lines = new ArrayList<>();
      if (s.sets().isEmpty()) {
         lines.add(Component.translatable("tei.structure.no_placement"));
         lines.add(Component.translatable("tei.structure.unplaced").withStyle(ChatFormatting.GRAY));
         return lines;
      } else {
         for (StructureInfo.SetInfo set : s.sets()) {
            lines.add(Component.translatable("tei.structure.set", new Object[]{set.set().toString()}));
            lines.add(Component.translatable("tei.structure.placement_type", new Object[]{set.placement().toString()}).withStyle(ChatFormatting.GRAY));
            if (set.c() > 0) {
               lines.add(Component.translatable("tei.structure.rings.detail", new Object[]{set.a(), set.b(), set.c()}).withStyle(ChatFormatting.GRAY));
            } else if (set.a() > 0) {
               lines.add(Component.translatable("tei.structure.spacing.detail", new Object[]{set.a(), set.b()}).withStyle(ChatFormatting.GRAY));
               if (!set.spread().isEmpty()) {
                  lines.add(Component.translatable("tei.structure.spread_type", new Object[]{set.spread()}).withStyle(ChatFormatting.GRAY));
               }
            }

            if (set.frequency() < 1.0F) {
               lines.add(
                  Component.translatable("tei.structure.frequency", new Object[]{TeiDraw.number((double)(set.frequency() * 100.0F))})
                     .withStyle(ChatFormatting.GRAY)
               );
            }

            if (set.total() > set.weight()) {
               lines.add(Component.translatable("tei.structure.weight", new Object[]{set.weight(), set.total()}).withStyle(ChatFormatting.GRAY));
            }
         }

         return lines;
      }
   }

   public static Component dimensions(StructureInfo s) {
      if (s.dimensions().isEmpty()) {
         return Component.translatable("tei.structure.dimension.unknown");
      } else {
         MutableComponent c = Component.empty();

         for (int i = 0; i < s.dimensions().size(); i++) {
            ResourceLocation d = s.dimensions().get(i);
            if (i > 0) {
               c.append(", ");
            }

            c.append(Component.translatableWithFallback("dimension." + d.getNamespace() + "." + d.getPath(), prettyLast(d)));
         }

         return c;
      }
   }

   public static Component name(ResourceLocation id) {
      String ns = id.getNamespace();
      String path = id.getPath();
      String dotted = path.replace('/', '.');
      Language lang = Language.getInstance();

      for (String key : List.of(
         "tei.structure.name." + ns + "." + dotted,
         "structure." + ns + "." + path,
         "structure." + ns + "." + dotted,
         ns + ".structure." + dotted,
         "structure." + dotted
      )) {
         if (lang.has(key)) {
            return Component.translatable(key);
         }
      }

      return Component.literal(prettyLast(id));
   }

   public static Item icon(ResourceLocation id) {
      String path = id.getPath();

      for (Entry<String, Item> e : ICONS.entrySet()) {
         if (path.contains(e.getKey())) {
            return e.getValue();
         }
      }

      return Items.FILLED_MAP;
   }

   public static String prettyLast(ResourceLocation id) {
      String[] parts = id.getPath().split("/");
      return capitalize(parts[parts.length - 1].replace('_', ' '));
   }

   private static String pretty(ResourceLocation id) {
      String path = id.getPath();
      if (path.startsWith("chests/")) {
         path = path.substring("chests/".length());
      }

      return capitalize(path.replace('/', ' ').replace('_', ' '));
   }

   private static String capitalize(String s) {
      return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
   }

   static {
      ICONS.put("village", Items.BELL);
      ICONS.put("mineshaft", Items.RAIL);
      ICONS.put("stronghold", Items.ENDER_EYE);
      ICONS.put("fortress", Items.NETHER_BRICKS);
      ICONS.put("bastion", Items.GILDED_BLACKSTONE);
      ICONS.put("end_city", Items.PURPUR_BLOCK);
      ICONS.put("monument", Items.PRISMARINE);
      ICONS.put("mansion", Items.DARK_OAK_LOG);
      ICONS.put("shipwreck", Items.OAK_BOAT);
      ICONS.put("ocean_ruin", Items.SUSPICIOUS_GRAVEL);
      ICONS.put("ruined_portal", Items.CRYING_OBSIDIAN);
      ICONS.put("igloo", Items.SNOW_BLOCK);
      ICONS.put("swamp_hut", Items.CAULDRON);
      ICONS.put("outpost", Items.CROSSBOW);
      ICONS.put("ancient_city", Items.SCULK_SHRIEKER);
      ICONS.put("trail_ruins", Items.BRUSH);
      ICONS.put("trial_chambers", Items.TRIAL_SPAWNER);
      ICONS.put("desert_pyramid", Items.SANDSTONE);
      ICONS.put("jungle", Items.MOSSY_COBBLESTONE);
      ICONS.put("buried_treasure", Items.HEART_OF_THE_SEA);
      ICONS.put("fossil", Items.BONE_BLOCK);
   }

   private static record Found(List<ItemStack> stacks, List<ResourceLocation> tables, float chance, int min, int max) {
   }

   private static final class StructureDisplay extends SimpleDisplay {
      private final List<ResourceLocation> biomes;

      StructureDisplay(SimpleDisplay.Builder b, List<ResourceLocation> biomes) {
         super(b);
         this.biomes = biomes;
      }

      @Override
      public boolean mouseClicked(double relX, double relY, int button) {
         boolean onBiomes = relX >= 0.0 && relX < BIOMES_W && relY >= BIOMES_Y && relY < BIOMES_Y + BIOMES_H;
         return onBiomes && (button == 0 || button == 1) && RecipeScreen.openBiomes(this.biomes);
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }
   }
}
