package dev.lorp.tei.plugin.vanilla;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.external.CatalogPlugin;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.crafting.Ingredient.TagValue;
import net.minecraft.world.item.crafting.Ingredient.Value;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.material.Fluid;

@TeiPlugin
public final class VanillaPlugin implements ITeiPlugin {
   public static final TeiCategory CRAFTING = cat("crafting", Items.CRAFTING_TABLE, 118, 54, 0, Items.CRAFTING_TABLE);
   public static final TeiCategory SMELTING = cat("smelting", Items.FURNACE, 82, 48, 10, Items.FURNACE);
   public static final TeiCategory BLASTING = cat("blasting", Items.BLAST_FURNACE, 82, 48, 11, Items.BLAST_FURNACE);
   public static final TeiCategory SMOKING = cat("smoking", Items.SMOKER, 82, 48, 12, Items.SMOKER);
   public static final TeiCategory CAMPFIRE = cat("campfire_cooking", Items.CAMPFIRE, 82, 48, 13, Items.CAMPFIRE, Items.SOUL_CAMPFIRE);
   public static final TeiCategory STONECUTTING = cat("stonecutting", Items.STONECUTTER, 76, 18, 20, Items.STONECUTTER);
   public static final TeiCategory SMITHING = cat("smithing", Items.SMITHING_TABLE, 112, 18, 30, Items.SMITHING_TABLE);
   public static final TeiCategory ENCHANTMENTS = cat("enchantments", Items.ENCHANTED_BOOK, 160, 54, 80);
   public static final TeiCategory TAGS = cat("tags", Items.NAME_TAG, 144, 42, 95);
   public static final TeiCategory FUEL = cat("fuel", Items.COAL, 144, 18, 90, Items.FURNACE, Items.BLAST_FURNACE, Items.SMOKER);
   public static final TeiCategory COMPOSTING = cat("composting", Items.COMPOSTER, 108, 18, 91, Items.COMPOSTER);
   private static final int ENCHANT_PAGE_H = 170;

   private static TeiCategory cat(String path, Item icon, int w, int h, int order, Item... workstations) {
      ResourceLocation id = !path.equals("enchantments") && !path.equals("tags") ? ResourceLocation.withDefaultNamespace(path) : TrulyEnoughItems.id(path);
      return new TeiCategory(
         id,
         Component.translatable("tei.category." + id.getNamespace() + "." + path),
         new ItemStack(icon),
         w,
         h,
         Arrays.stream(workstations).<ItemStack>map(ItemStack::new).toList(),
         order
      );
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("vanilla");
   }

   @Override
   public int priority() {
      return -1000;
   }

   @Override
   public void register(TeiRegistry r) {
      for (TeiCategory c : List.of(CRAFTING, SMELTING, BLASTING, SMOKING, CAMPFIRE, STONECUTTING, SMITHING, ENCHANTMENTS, TAGS, FUEL, COMPOSTING)) {
         r.addCategory(c);
      }

      RegistryAccess access = r.registryAccess();
      r.addDisplays(
         r.recipeManager()
            .getAllRecipesFor(RecipeType.CRAFTING)
            .parallelStream()
            .map(h -> guard(h, () -> crafting((RecipeHolder<CraftingRecipe>)h, access)))
            .filter(Objects::nonNull)
            .toList()
      );
      if (!dev.lorp.tei.api.TeiMenus.replaced(SMELTING)) {
         cooking(r, RecipeType.SMELTING, SMELTING, access, 1, false);
      }

      if (!dev.lorp.tei.api.TeiMenus.replaced(BLASTING)) {
         cooking(r, RecipeType.BLASTING, BLASTING, access, 2, false);
      }

      if (!dev.lorp.tei.api.TeiMenus.replaced(SMOKING)) {
         cooking(r, RecipeType.SMOKING, SMOKING, access, 2, false);
      }

      if (!dev.lorp.tei.api.TeiMenus.replaced(CAMPFIRE)) {
         cooking(r, RecipeType.CAMPFIRE_COOKING, CAMPFIRE, access, 1, true);
      }

      r.addDisplays(
         r.recipeManager()
            .getAllRecipesFor(RecipeType.STONECUTTING)
            .parallelStream()
            .map(h -> guard(h, () -> stonecutting((RecipeHolder<StonecutterRecipe>)h, access)))
            .filter(Objects::nonNull)
            .toList()
      );
      r.addDisplays(
         r.recipeManager()
            .getAllRecipesFor(RecipeType.SMITHING)
            .parallelStream()
            .map(h -> guard(h, () -> smithing((RecipeHolder<SmithingRecipe>)h, access)))
            .filter(Objects::nonNull)
            .toList()
      );
      enchantments(r, access);
      if (!dev.lorp.tei.api.TeiMenus.replaced(FUEL)) {
         fuel(r);
      }
      if (!dev.lorp.tei.api.TeiMenus.replaced(COMPOSTING)) {
         composting(r);
      }
      tags(r, access);
   }

   private static void tags(TeiRegistry r, RegistryAccess access) {
      List<TeiDisplay> out = new ArrayList<>();
      int perPage = 32;

      for (TagKey<Item> key : TeiTags.itemTags()) {
         List<ItemStack> items = TeiTags.values(key).stream().<ItemStack>map(ItemStack::new).filter(s -> !s.isEmpty()).toList();
         if (items.size() >= 2) {
            ResourceLocation tag = key.location();
            Component note = Component.literal("#" + tag);

            for (int start = 0; start < items.size(); start += perPage) {
               List<ItemStack> chunk = items.subList(start, Math.min(items.size(), start + perPage));
               int rows = (chunk.size() - 1) / 8 + 1;
               SimpleDisplay.Builder b = SimpleDisplay.builder(
                     TAGS, TrulyEnoughItems.id("tag/" + tag.getNamespace() + "/" + tag.getPath() + (start == 0 ? "" : "/" + start / perPage))
                  )
                  .size(144, rows * 18 + 24)
                  .slot(TeiSlot.input(63, 0, items).withNote(note));

               for (int i = 0; i < chunk.size(); i++) {
                  b.slot(TeiSlot.output(i % 8 * 18, i / 8 * 18 + 24, List.of(chunk.get(i))).withNote(note));
               }

               out.add(new VanillaPlugin.InfoDisplay(b));
            }
         }
      }

      java.util.Set<ResourceLocation> itemTagIds = new java.util.HashSet<>();

      for (TagKey<Item> key : TeiTags.itemTags()) {
         itemTagIds.add(key.location());
      }

      try {
         for (TagKey<net.minecraft.world.level.block.Block> bkey : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getTagNames().toList()) {
            ResourceLocation tag = bkey.location();
            if (!itemTagIds.contains(tag)) {
               java.util.LinkedHashSet<Item> seen = new java.util.LinkedHashSet<>();
               net.minecraft.core.registries.BuiltInRegistries.BLOCK.getTag(bkey).ifPresent(set -> set.forEach(h -> {
                  Item item = h.value().asItem();
                  if (item != net.minecraft.world.item.Items.AIR) {
                     seen.add(item);
                  }
               }));
               List<ItemStack> items = seen.stream().map(ItemStack::new).toList();
               if (items.size() >= 2) {
                  Component note = Component.translatable("tei.tag.block", "#" + tag);

                  for (int start = 0; start < items.size(); start += perPage) {
                     List<ItemStack> chunk = items.subList(start, Math.min(items.size(), start + perPage));
                     int rows = (chunk.size() - 1) / 8 + 1;
                     SimpleDisplay.Builder b = SimpleDisplay.builder(
                           TAGS, TrulyEnoughItems.id("tag_block/" + tag.getNamespace() + "/" + tag.getPath() + (start == 0 ? "" : "/" + start / perPage))
                        )
                        .size(144, rows * 18 + 24)
                        .slot(TeiSlot.input(63, 0, items).withNote(note));

                     for (int i = 0; i < chunk.size(); i++) {
                        b.slot(TeiSlot.output(i % 8 * 18, i / 8 * 18 + 24, List.of(chunk.get(i))).withNote(note));
                     }

                     out.add(new VanillaPlugin.InfoDisplay(b));
                  }
               }
            }
         }
      } catch (Throwable t) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not list block tags: {}", t.toString());
      }

      for (TagKey<Fluid> keyx : TeiTags.fluidTags()) {
         List<Fluid> fluids = TeiTags.fluidValues(keyx);
         if (fluids.size() >= 2) {
            for (int start = 0; start < fluids.size(); start += perPage) {
               List<Fluid> chunk = fluids.subList(start, Math.min(fluids.size(), start + perPage));
               ResourceLocation id = TrulyEnoughItems.id(fluidTagPath(keyx.location()) + (start == 0 ? "" : "/" + start / perPage));
               out.add(new FluidTagDisplay(TAGS, id, keyx, fluids, chunk));
            }
         }
      }

      r.addDisplays(out);
   }

   public static String fluidTagPath(ResourceLocation tag) {
      return "tag_fluid/" + tag.getNamespace() + "/" + tag.getPath();
   }

   static List<ItemStack> stacks(Ingredient ingredient) {
      return ingredient != null && !ingredient.isEmpty()
         ? Arrays.stream(ingredient.getItems()).filter(s -> !s.isEmpty()).<ItemStack>map(ItemStack::copy).toList()
         : List.of();
   }

   static TeiSlot in(int x, int y, Ingredient ing) {
      TeiSlot slot = TeiSlot.input(x, y, stacks(ing));
      if (ing != null && !ing.isEmpty()) {
         Value[] values = ing.values;
         if (values.length == 1 && values[0] instanceof TagValue tv) {
            dev.lorp.tei.client.TagTooltip.remember(slot.stacks(), tv.tag());
            return slot.withNote(Component.literal("#" + tv.tag().location()));
         }

         return slot;
      } else {
         return slot;
      }
   }

   private static ItemStack result(Recipe<?> recipe, RegistryAccess access) {
      try {
         return recipe.getResultItem(access).copy();
      } catch (Throwable var3) {
         return ItemStack.EMPTY;
      }
   }

   public static boolean showsCrafting(CraftingRecipe recipe, RegistryAccess access) {
      ItemStack out = result(recipe, access);

      List<Ingredient> ings;
      try {
         ings = recipe.getIngredients();
      } catch (Throwable var5) {
         return false;
      }

      return !out.isEmpty() && !ings.isEmpty() && !ings.stream().allMatch(Ingredient::isEmpty) ? recipe instanceof ShapedRecipe || ings.size() <= 9 : false;
   }

   private static SimpleDisplay crafting(RecipeHolder<CraftingRecipe> holder, RegistryAccess access) {
      if (CatalogPlugin.craftingExtensionRecipes.contains(holder.id())) {
         return null;
      } else {
         CraftingRecipe recipe = (CraftingRecipe)holder.value();
         if (!showsCrafting(recipe, access)) {
            return null;
         } else {
            ItemStack out = result(recipe, access);
            List<Ingredient> ings = recipe.getIngredients();
            boolean shaped = recipe instanceof ShapedRecipe;
            int w = shaped ? ((ShapedRecipe)recipe).getWidth() : 3;
            SimpleDisplay.Builder b = SimpleDisplay.builder(CRAFTING, holder.id());
            Ingredient[] grid = new Ingredient[9];

            for (int i = 0; i < ings.size(); i++) {
               int col = i % w;
               int row = i / w;
               if (col <= 2 && row <= 2) {
                  grid[row * 3 + col] = ings.get(i);
               }
            }

            for (int ix = 0; ix < 9; ix++) {
               b.slot(in(ix % 3 * 18, ix / 3 * 18, grid[ix]));
            }

            b.slot(TeiSlot.largeOutput(92, 14, List.of(out)));
            b.decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 60, y + 18));
            if (!shaped) {
               b.decorate((g, font, x, y, mx, my, tick) -> TeiDraw.shapeless(g, x + 97, y));
               b.tooltip(97, 0, 16, 13, List.of(Component.translatable("tei.recipe.shapeless")));
            }

            return b.build();
         }
      }
   }

   private static final java.util.concurrent.atomic.AtomicInteger RECIPE_FAILURES = new java.util.concurrent.atomic.AtomicInteger();

   private static <T> T guard(RecipeHolder<?> holder, java.util.function.Supplier<T> build) {
      try {
         return build.get();
      } catch (Throwable var3) {
         if (RECIPE_FAILURES.getAndIncrement() < 10) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Skipping recipe {}: {}", holder.id(), var3.toString());
         }

         return null;
      }
   }

   private static void cooking(
      TeiRegistry r, RecipeType<? extends AbstractCookingRecipe> type, TeiCategory category, RegistryAccess access, int fuelMultiplier, boolean infiniBurn
   ) {
      List<RecipeHolder<AbstractCookingRecipe>> list = r.recipeManager().getAllRecipesFor((RecipeType)type);
      r.addDisplays(
         list.parallelStream()
            .map(
               h -> guard(h, () -> {
                  AbstractCookingRecipe recipe = (AbstractCookingRecipe)h.value();
                  ItemStack out = result(recipe, access);
                  if (!out.isEmpty() && !recipe.getIngredients().isEmpty()) {
                     int time = Math.max(1, recipe.getCookingTime());
                     float xp = recipe.getExperience();
                     Component xpText = Component.translatable("tei.recipe.experience", new Object[]{TeiDraw.number((double)xp)});
                     Component timeText = TeiDraw.time(time);
                     return new VanillaPlugin.CookingDisplay(
                        time,
                        xp,
                        SimpleDisplay.builder(category, h.id())
                           .slot(in(0, 14, (Ingredient)recipe.getIngredients().getFirst()))
                           .slot(TeiSlot.largeOutput(56, 10, List.of(out)))
                           .decorate((g, font, x, y, mx, my, tick) -> {
                              TeiDraw.fitCentered(g, font, timeText, x + 41, y + 1, 82);
                              TeiDraw.fillingArrow(g, x + 24, y + 15, 50 * time);
                              if (infiniBurn) {
                                 TeiDraw.fullFlame(g, x + 1, y + 34);
                              } else {
                                 TeiDraw.burningFlame(g, x + 1, y + 34, 4000 / fuelMultiplier);
                              }

                              TeiDraw.fit(g, font, xpText, x + 26, y + 38, 56);
                           })
                     );
                  } else {
                     return null;
                  }
               })
            )
            .filter(Objects::nonNull)
            .toList()
      );
   }

   private static SimpleDisplay stonecutting(RecipeHolder<StonecutterRecipe> h, RegistryAccess access) {
      ItemStack out = result(h.value(), access);
      return !out.isEmpty() && !((StonecutterRecipe)h.value()).getIngredients().isEmpty()
         ? SimpleDisplay.builder(STONECUTTING, h.id())
            .slot(in(0, 0, (Ingredient)((StonecutterRecipe)h.value()).getIngredients().getFirst()))
            .slot(TeiSlot.output(58, 0, List.of(out)))
            .decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 26, y + 1))
            .build()
         : null;
   }

   private static SimpleDisplay smithing(RecipeHolder<SmithingRecipe> h, RegistryAccess access) {
      if (h.value() instanceof SmithingTransformRecipe recipe) {
         ItemStack out = result(recipe, access);
         return out.isEmpty()
            ? null
            : SimpleDisplay.builder(SMITHING, h.id())
               .slot(in(0, 0, recipe.template))
               .slot(in(18, 0, recipe.base))
               .slot(in(36, 0, recipe.addition))
               .slot(TeiSlot.output(94, 0, List.of(out)))
               .decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 62, y + 1))
               .build();
      } else {
         return null;
      }
   }

   private static void enchantments(TeiRegistry r, RegistryAccess access) {
      List<SimpleDisplay> out = new ArrayList<>();
      access.registryOrThrow(Registries.ENCHANTMENT).holders().forEach(holder -> {
         try {
            out.addAll(enchantment((Reference<Enchantment>)holder));
         } catch (Throwable var3) {
            TrulyEnoughItems.LOGGER.debug("[TEI] enchantment display {} failed", holder.key(), var3);
         }
      });
      r.addDisplays(out);
   }

   private static List<SimpleDisplay> enchantment(Reference<Enchantment> holder) {
      Enchantment e = (Enchantment)holder.value();
      boolean curse = holder.is(EnchantmentTags.CURSE);
      boolean treasure = holder.is(EnchantmentTags.TREASURE);
      boolean trade = holder.is(EnchantmentTags.TRADEABLE);
      boolean table = holder.is(EnchantmentTags.IN_ENCHANTING_TABLE);
      boolean randomLoot = holder.is(EnchantmentTags.ON_RANDOM_LOOT);
      int max = e.getMaxLevel();
      int weight = e.definition().weight();
      List<ItemStack> books = new ArrayList<>();

      for (int lvl = e.getMinLevel(); lvl <= max; lvl++) {
         books.add(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, lvl)));
      }

      Component name = e.description().copy().withStyle(curse ? ChatFormatting.RED : ChatFormatting.AQUA);
      String rarity = weight >= 10 ? "common" : (weight >= 5 ? "uncommon" : (weight >= 2 ? "rare" : "very_rare"));
      List<Component> lines = new ArrayList<>();
      lines.add(flag("tei.enchant.curse", curse, true));
      lines.add(flag("tei.enchant.treasure", treasure, false));
      lines.add(flag("tei.enchant.villager_trade", trade, false));
      lines.add(flag("tei.enchant.table", table, false));
      lines.add(flag("tei.enchant.random_loot", randomLoot, false));
      lines.add(Component.translatable("tei.enchant.max_level", new Object[]{Component.translatable("enchantment.level." + max)}));
      lines.add(Component.translatable("tei.enchant.weight", new Object[]{weight, Component.translatable("tei.enchant.rarity." + rarity)}));
      lines.add(Component.translatable("tei.enchant.anvil_cost", new Object[]{e.getAnvilCost()}));
      if (table) {
         lines.add(Component.translatable("tei.enchant.table_levels", new Object[]{e.getMinCost(e.getMinLevel()), e.getMaxCost(max)}));
      }

      List<ItemStack> supported = new ArrayList<>();

      for (Holder<Item> item : e.definition().supportedItems()) {
         supported.add(new ItemStack(item));
      }

      List<ItemStack> incompatible = new ArrayList<>();

      for (Holder<Enchantment> other : e.exclusiveSet()) {
         if (!other.equals(holder) && other.value() != e) {
            incompatible.add(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(other, ((Enchantment)other.value()).getMaxLevel())));
         }
      }

      ResourceLocation key = holder.key().location();
      SimpleDisplay.Builder b = SimpleDisplay.builder(ENCHANTMENTS, TrulyEnoughItems.id("enchantment/" + key.getNamespace() + "/" + key.getPath()))
         .slot(TeiSlot.output(0, 0, books));
      int top = 21 + lines.size() * 10 + 2;
      int y = top;
      List<Object[]> labels = new ArrayList<>();
      if (!supported.isEmpty()) {
         labels.add(new Object[]{"tei.enchant.applies_to", top});
         y = grid(b, supported, top + 10, Component.translatable("tei.enchant.applies_to"));
      }

      if (!incompatible.isEmpty()) {
         labels.add(new Object[]{"tei.enchant.incompatible", y});
         y = grid(b, incompatible, y + 10, Component.translatable("tei.enchant.incompatible"));
      }

      int content = y - top;
      int h = Math.max(36, Math.min(y, 170));
      int[] scroll = new int[]{0};
      b.size(160, h);
      b.decorate((g, font, x, yy, mx, my, tick) -> {
         TeiDraw.fit(g, font, name, x + 21, yy + 5, 139);

         for (int i = 0; i < lines.size(); i++) {
            TeiDraw.fit(g, font, lines.get(i), x, yy + 21 + i * 10, 160);
         }

         g.enableScissor(x, yy + top, x + 160, yy + h);

         for (Object[] l : labels) {
            int ly = (Integer)l[1] - scroll[0];
            if (ly + 9 > top && ly < h) {
               TeiDraw.fit(g, font, Component.translatable((String)l[0]).withStyle(ChatFormatting.GRAY), x, yy + ly, 152);
            }
         }

         g.disableScissor();
      });
      return List.of(new VanillaPlugin.EnchantDisplay(b, top, content, scroll));
   }

   private static int grid(SimpleDisplay.Builder b, List<ItemStack> items, int y, Component note) {
      int cap = Integer.MAX_VALUE;
      int shown = Math.min(items.size(), cap);

      for (int i = 0; i < shown; i++) {
         List<ItemStack> stacks = i == cap - 1 && items.size() > cap ? items.subList(i, items.size()) : List.of(items.get(i));
         b.slot(TeiSlot.input(i % 8 * 18, y + i / 8 * 18, stacks).withNote(note));
      }

      return y + ((shown - 1) / 8 + 1) * 18 + 2;
   }

   private static Component flag(String key, boolean value, boolean badWhenYes) {
      boolean good = value != badWhenYes;
      return Component.translatable(
         key, new Object[]{Component.translatable(value ? "tei.yes" : "tei.no").withStyle(good ? ChatFormatting.GREEN : ChatFormatting.RED)}
      );
   }

   private static void fuel(TeiRegistry r) {
      List<SimpleDisplay> out = new ArrayList<>();

      for (Item item : BuiltInRegistries.ITEM) {
         ItemStack stack = new ItemStack(item);

         int burn;
         try {
            burn = Services.PLATFORM.burnTime(stack);
         } catch (Throwable var7) {
            continue;
         }

         if (burn > 0) {
            Component text = Component.translatable("tei.recipe.fuel.smelts", new Object[]{TeiDraw.number((double)burn / 200.0)});
            out.add(
               new VanillaPlugin.InfoDisplay(
                  SimpleDisplay.builder(FUEL, TrulyEnoughItems.id("fuel/" + BuiltInRegistries.ITEM.getKey(item).toString().replace(':', '/')))
                     .slot(TeiSlot.output(18, 0, List.of(stack)))
                     .decorate((g, font, x, y, mx, my, tick) -> {
                        TeiDraw.burningFlame(g, x + 1, y + 1, 1000 * burn / 20);
                        TeiDraw.fit(g, font, text, x + 38, y + 5, 106);
                     })
                     .tooltip(0, 0, 16, 16, List.of(Component.translatable("tei.recipe.fuel.burns", new Object[]{TeiDraw.time(burn)})))
               )
            );
         }
      }

      r.addDisplays(out);
   }

   private static void composting(TeiRegistry r) {
      List<SimpleDisplay> out = new ArrayList<>();
      List<ItemStack> boneMeal = List.of(new ItemStack(Items.BONE_MEAL));

      for (Item item : BuiltInRegistries.ITEM) {
         float compostChance;
         try {
            compostChance = Services.PLATFORM.compostChance(item);
         } catch (Throwable var7) {
            continue;
         }

         if (!(compostChance <= 0.0F)) {
            Component chance = Component.literal(TeiDraw.number((double)(compostChance * 100.0F)) + "%");
            out.add(
               new VanillaPlugin.InfoDisplay(
                  SimpleDisplay.builder(COMPOSTING, TrulyEnoughItems.id("composting/" + BuiltInRegistries.ITEM.getKey(item).toString().replace(':', '/')))
                     .slot(TeiSlot.input(0, 0, List.of(new ItemStack(item))))
                     .slot(TeiSlot.output(90, 0, boneMeal))
                     .decorate((g, font, x, y, mx, my, tick) -> {
                        TeiDraw.fitCentered(g, font, chance, x + 32, y + 5, 26);
                        TeiDraw.emptyArrow(g, x + 46, y + 1);
                        TeiDraw.text(g, font, Component.literal("x7"), x + 74, y + 5);
                     })
               )
            );
         }
      }

      r.addDisplays(out);
   }

   public static final class CookingDisplay extends SimpleDisplay {
      private final int time;
      private final float xp;

      CookingDisplay(int time, float xp, SimpleDisplay.Builder b) {
         super(b);
         this.time = time;
         this.xp = xp;
      }

      public int time() {
         return this.time;
      }

      public float experience() {
         return this.xp;
      }
   }

   private static final class EnchantDisplay extends SimpleDisplay {
      private final int top;
      private final int content;
      private final int[] scroll;

      EnchantDisplay(SimpleDisplay.Builder b, int top, int content, int[] scroll) {
         super(b);
         this.top = top;
         this.content = content;
         this.scroll = scroll;
      }

      private int maxScroll() {
         return Math.max(0, this.content - (this.height() - this.top));
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }

      @Override
      public List<TeiSlot> renderSlots() {
         if (this.maxScroll() == 0) {
            return this.slots();
         } else {
            List<TeiSlot> out = new ArrayList<>();

            for (TeiSlot s : this.slots()) {
               if (s.y() < this.top) {
                  out.add(s);
               } else {
                  int y = s.y() - this.scroll[0];
                  if (y >= this.top && y + 18 <= this.height()) {
                     out.add(new TeiSlot(s.x(), y, s.stacks(), s.role(), s.large(), s.amount(), s.note(), s.drawBack()));
                  }
               }
            }

            return out;
         }
      }

      @Override
      public boolean mouseScrolled(double relX, double relY, double delta) {
         if (!(relY < (double)this.top) && this.maxScroll() != 0) {
            this.scroll[0] = Mth.clamp(this.scroll[0] + (delta < 0.0 ? 18 : -18), 0, this.maxScroll());
            return true;
         } else {
            return false;
         }
      }

      @Override
      public void render(GuiGraphics g, Font font, int x, int y, int mx, int my, long tick) {
         super.render(g, font, x, y, mx, my, tick);
         int max = this.maxScroll();
         if (max != 0) {
            int trackTop = this.top;
            int trackBottom = this.height() - 1;
            int track = trackBottom - trackTop;
            int thumb = Math.max(8, track * (this.height() - this.top) / this.content);
            int ty = y + trackTop + (track - thumb) * this.scroll[0] / max;
            g.fill(x + 156, y + trackTop, x + 158, y + trackBottom, 1426063360);
            g.fill(x + 156, ty, x + 158, ty + thumb, -1);
         }
      }
   }

   private static final class InfoDisplay extends SimpleDisplay {
      InfoDisplay(SimpleDisplay.Builder b) {
         super(b);
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }
   }
}
