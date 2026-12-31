package dev.lorp.tei.plugin.vanilla;

import com.google.common.collect.BiMap;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.SimpleDisplay;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.platform.Platform;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.HolderSet.ListBacked;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.PotionBrewing.Mix;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SuspiciousEffectHolder;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import dev.lorp.tei.client.FluidIngredients;
import org.jetbrains.annotations.Nullable;

@TeiPlugin
public final class ExtraVanillaPlugin implements ITeiPlugin {
   private static final ResourceLocation BREWING_TEX = ResourceLocation.withDefaultNamespace("textures/gui/container/brewing_stand.png");
   private static final ResourceLocation GRINDSTONE_TEX = ResourceLocation.withDefaultNamespace("textures/gui/container/grindstone.png");
   public static final TeiCategory BREWING = cat(ResourceLocation.withDefaultNamespace("brewing"), Items.BREWING_STAND, 120, 61, 40, Items.BREWING_STAND);
   public static final TeiCategory ANVIL = cat(
      ResourceLocation.withDefaultNamespace("anvil"), Items.ANVIL, 125, 18, 50, Items.ANVIL, Items.CHIPPED_ANVIL, Items.DAMAGED_ANVIL
   );
   public static final TeiCategory GRINDSTONE = cat(ResourceLocation.withDefaultNamespace("grindstone"), Items.GRINDSTONE, 116, 56, 51, Items.GRINDSTONE);
   public static final TeiCategory WORLD = cat(TrulyEnoughItems.id("world_interaction"), Items.GRASS_BLOCK, 125, 18, 60);
   public static final TeiCategory BEACON_PAYMENT = cat(TrulyEnoughItems.id("beacon_payment"), Items.BEACON, 144, 42, 70, Items.BEACON);
   public static final TeiCategory BEACON_BASE = cat(TrulyEnoughItems.id("beacon_base"), Items.BEACON, 144, 42, 71, Items.BEACON);
   public static final TeiCategory OXIDIZING = cat(TrulyEnoughItems.id("oxidizing"), Items.WEATHERED_COPPER, 82, 18, 61);

   private static TeiCategory cat(ResourceLocation id, Item icon, int w, int h, int order, Item... ws) {
      return new TeiCategory(
         id,
         Component.translatable("tei.category." + id.getNamespace() + "." + id.getPath()),
         new ItemStack(icon),
         w,
         h,
         Arrays.stream(ws).<ItemStack>map(ItemStack::new).toList(),
         order
      );
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("vanilla_extra");
   }

   @Override
   public int priority() {
      return -900;
   }

   @Override
   public List<ItemStack> extraListStacks() {
      return dev.lorp.tei.client.PackData.addedStacks();
   }

   @Override
   public void register(TeiRegistry r) {
      for (TeiCategory c : List.of(BREWING, ANVIL, GRINDSTONE, WORLD, OXIDIZING, BEACON_PAYMENT, BEACON_BASE)) {
         r.addCategory(c);
      }

      RegistryAccess access = r.registryAccess();
      List<Item> damageable = BuiltInRegistries.ITEM.stream().filter(i -> new ItemStack(i).isDamageableItem()).toList();
      if (!dev.lorp.tei.api.TeiMenus.replaced(BREWING)) {
         run("brewing", () -> brewing(r));
      }

      if (!dev.lorp.tei.api.TeiMenus.replaced(ANVIL)) {
         run("anvil", () -> anvil(r, damageable));
      }

      if (!dev.lorp.tei.api.TeiMenus.replaced(GRINDSTONE)) {
         run("grindstone", () -> grindstone(r, access, damageable));
      }

      run("trims", () -> trims(r, access));
      if (!dev.lorp.tei.api.TeiMenus.replaced(WORLD)) {
         run("world", () -> world(r, access));
      }

      if (!dev.lorp.tei.api.TeiMenus.replaced(OXIDIZING)) {
         run("oxidizing", () -> oxidizing(r));
      }

      run("beacon", () -> {
         tagGrid(r, access, BEACON_PAYMENT, ItemTags.BEACON_PAYMENT_ITEMS, "beacon_payment");
         List<ItemStack> base = new ArrayList<>();

         for (Holder<Block> b : BuiltInRegistries.BLOCK.getTagOrEmpty(BlockTags.BEACON_BASE_BLOCKS)) {
            ItemStack s = new ItemStack((ItemLike)b.value());
            if (!s.isEmpty()) {
               base.add(s);
            }
         }

         grid(r, BEACON_BASE, base, "beacon_base", null);
      });
      run("special", () -> special(r, access, damageable));
      if (!dev.lorp.tei.api.TeiMenus.replaced(WORLD)) {
         run("world extra", () -> worldExtra(r, access));
      }

      run("anvil extra", () -> anvilExtra(r, access, damageable));
      run("crafting extra", () -> craftingExtra(r, access));
   }

   private static void run(String what, Runnable task) {
      try {
         task.run();
      } catch (Throwable var3) {
         TrulyEnoughItems.LOGGER.error("[TEI] {} recipes failed", what, var3);
      }
   }

   private static List<ItemStack> tag(RegistryAccess access, TagKey<Item> key) {
      return access.registryOrThrow(Registries.ITEM)
         .getTag(key)
         .map(ListBacked::stream)
         .map(s -> s.map(ItemStack::new).toList())
         .orElse(List.of());
   }

   private static void brewing(TeiRegistry r) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         PotionBrewing brewing = level.potionBrewing();
         List<Item> containers = new ArrayList<>();

         for (Ingredient c : brewing.containers) {
            for (ItemStack s : c.getItems()) {
               containers.add(s.getItem());
            }
         }

         if (containers.isEmpty()) {
            containers = List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION);
         }

         List<SimpleDisplay> out = new ArrayList<>();
         int n = 0;

         for (Mix<Potion> mix : brewing.potionMixes) {
            List<ItemStack> in = new ArrayList<>();
            List<ItemStack> res = new ArrayList<>();

            for (Item c : containers) {
               in.add(PotionContents.createItemStack(c, mix.from()));
               res.add(PotionContents.createItemStack(c, mix.to()));
            }

            out.add(brew(in, mix.ingredient(), res, "potion/" + n++));
         }

         List<Reference<Potion>> potions = BuiltInRegistries.POTION.holders().toList();

         for (Mix<Item> mix : brewing.containerMixes) {
            List<ItemStack> in = new ArrayList<>();
            List<ItemStack> res = new ArrayList<>();

            for (Holder<Potion> p : potions) {
               in.add(PotionContents.createItemStack((Item)mix.from().value(), p));
               res.add(PotionContents.createItemStack((Item)mix.to().value(), p));
            }

            out.add(brew(in, mix.ingredient(), res, "container/" + n++));
         }

         for (Platform.BrewingMix br : Services.PLATFORM.extraBrewingRecipes(brewing)) {
            out.add(brew(VanillaPlugin.stacks(br.input()), br.ingredient(), List.of(br.output()), "neoforge/" + n++));
         }

         r.addDisplays(out);
      }
   }

   private static SimpleDisplay brew(List<ItemStack> input, Ingredient ingredient, List<ItemStack> output, String id) {
      return new ExtraVanillaPlugin.NoMark(SimpleDisplay.builder(BREWING, TrulyEnoughItems.id("brewing/" + id))
         .background((g, x, y) -> TeiDraw.tex(g, BREWING_TEX, x, y, 103, 61, 16, 14, 103, 61))
         .slot(TeiSlot.catalyst(0, 2, List.of(new ItemStack(Items.BLAZE_POWDER))).noBack())
         .slot(TeiSlot.input(39, 36, input).noBack())
         .slot(VanillaPlugin.in(62, 2, ingredient).noBack())
         .slot(TeiSlot.output(85, 36, output).noBack())
         .decorate((g, font, x, y, mx, my, tick) -> {
            TeiDraw.animated(g, BREWING_TEX, x + 81, y + 2, 9, 28, 176, 0, 20000, false, false, false);
            TeiDraw.animated(g, BREWING_TEX, x + 47, y, 12, 29, 185, 0, 700, false, true, false);
            TeiDraw.tex(g, BREWING_TEX, x + 44, y + 30, 176, 29, 18, 4);
         })
         .tooltip(81, 2, 9, 28, List.of(Component.translatable("tei.recipe.time", new Object[]{TeiDraw.time(400)}))), true);
   }

   private static void anvil(TeiRegistry r, List<Item> damageable) {
      List<ItemStack> candidates = new ArrayList<>();

      for (Item cand : BuiltInRegistries.ITEM) {
         ItemStack c = new ItemStack(cand);
         if (!c.isEmpty()) {
            candidates.add(c);
         }
      }

      ConcurrentHashMap<Object, List<ItemStack>> byKey = new ConcurrentHashMap<>();
      r.addDisplays(
         damageable.parallelStream()
            .map(
               tool -> {
                  ItemStack t = new ItemStack(tool);
                  Object key = repairKey(tool);
                  List<ItemStack> res;
                  if (key != null) {
                     List<ItemStack> shared = byKey.computeIfAbsent(key, k -> scanRepair(tool, t, candidates, null));
                     res = shared;

                     for (ItemStack cx : shared) {
                        if (cx.getItem() == tool) {
                           res = new ArrayList<>(shared);
                           res.removeIf(s -> s.getItem() == tool);
                           break;
                        }
                     }
                  } else {
                     res = scanRepair(tool, t, candidates, tool);
                  }

                  return res.isEmpty()
                     ? null
                     : twoPlusOne(ANVIL, TrulyEnoughItems.id("anvil/repair/" + path(tool)), List.of(damaged(tool, 0.75)), res, List.of(damaged(tool, 0.5)));
               }
            )
            .filter(Objects::nonNull)
            .toList()
      );
   }

   private static List<ItemStack> scanRepair(Item tool, ItemStack t, List<ItemStack> candidates, Item exclude) {
      List<ItemStack> res = new ArrayList<>();

      for (ItemStack c : candidates) {
         if (c.getItem() != exclude && tool.isValidRepairItem(t, c)) {
            res.add(c);
         }
      }

      return res;
   }

   private static Object repairKey(Item tool) {
      try {
         Class<?> declaring = tool.getClass().getMethod("isValidRepairItem", ItemStack.class, ItemStack.class).getDeclaringClass();
         if (tool instanceof TieredItem ti && declaring == TieredItem.class) {
            return List.of("tier", ti.getTier());
         }

         if (tool instanceof ArmorItem ai && declaring == ArmorItem.class) {
            return List.of("armor", ai.getMaterial());
         }
      } catch (Throwable var3) {
      }

      return null;
   }

   private static ItemStack damaged(Item item, double fraction) {
      ItemStack s = new ItemStack(item);
      s.setDamageValue((int)((double)s.getMaxDamage() * fraction));
      return s;
   }

   private static String path(Item i) {
      ResourceLocation k = BuiltInRegistries.ITEM.getKey(i);
      return k.getNamespace() + "/" + k.getPath();
   }

   private static String ids(List<ItemStack> stacks) {
      com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
      for (ItemStack st : stacks) {
         arr.add(BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
      }

      return arr.toString();
   }

   private static List<Item> damageable() {
      return BuiltInRegistries.ITEM.stream().filter(i -> new ItemStack(i).isDamageableItem()).toList();
   }

   private static com.google.gson.JsonObject stackJson(ItemStack st) {
      com.google.gson.JsonObject o = new com.google.gson.JsonObject();
      o.addProperty("item", BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
      if (st.getCount() != 1) {
         o.addProperty("count", st.getCount());
      }

      PotionContents pc = st.get(DataComponents.POTION_CONTENTS);
      if (pc != null && pc.potion().isPresent()) {
         pc.potion().get().unwrapKey().ifPresent(k -> o.addProperty("potion", k.location().toString()));
      }

      return o;
   }

   private static String json(List<ItemStack> stacks) {
      com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
      for (ItemStack st : stacks) {
         arr.add(stackJson(st));
      }

      return arr.toString();
   }

   public static List<java.util.Map<String, String>> brewingEntries() {
      List<java.util.Map<String, String>> out = new ArrayList<>();
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return out;
      }

      PotionBrewing brewing = level.potionBrewing();
      List<Item> containers = new ArrayList<>();
      for (Ingredient c : brewing.containers) {
         for (ItemStack st : c.getItems()) {
            containers.add(st.getItem());
         }
      }

      if (containers.isEmpty()) {
         containers = List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION);
      }

      int n = 0;
      for (Mix<Potion> mix : brewing.potionMixes) {
         List<ItemStack> in = new ArrayList<>();
         List<ItemStack> res = new ArrayList<>();
         for (Item c : containers) {
            in.add(PotionContents.createItemStack(c, mix.from()));
            res.add(PotionContents.createItemStack(c, mix.to()));
         }

         out.add(java.util.Map.of("key", "potion/" + n++, "input", json(in), "ingredient", json(List.of(mix.ingredient().getItems())), "output", json(res)));
      }

      List<Reference<Potion>> potions = BuiltInRegistries.POTION.holders().toList();
      for (Mix<Item> mix : brewing.containerMixes) {
         List<ItemStack> in = new ArrayList<>();
         List<ItemStack> res = new ArrayList<>();
         for (Holder<Potion> pot : potions) {
            in.add(PotionContents.createItemStack((Item)mix.from().value(), pot));
            res.add(PotionContents.createItemStack((Item)mix.to().value(), pot));
         }

         out.add(java.util.Map.of("key", "container/" + n++, "input", json(in), "ingredient", json(List.of(mix.ingredient().getItems())), "output", json(res)));
      }

      for (Platform.BrewingMix br : Services.PLATFORM.extraBrewingRecipes(brewing)) {
         out.add(
            java.util.Map.of(
               "key", "neoforge/" + n++, "input", json(VanillaPlugin.stacks(br.input())), "ingredient", json(List.of(br.ingredient().getItems())), "output", json(List.of(br.output()))
            )
         );
      }

      return out;
   }

   public static List<java.util.Map<String, String>> grindstoneDisenchantEntries(RegistryAccess access) {
      List<java.util.Map<String, String>> out = new ArrayList<>();
      access.registryOrThrow(Registries.ENCHANTMENT).holders().forEach(e -> {
         if (!e.is(EnchantmentTags.CURSE)) {
            ResourceLocation k = e.key().location();
            out.add(java.util.Map.of("key", k.toString(), "enchantment", k.toString(), "level", String.valueOf(e.value().getMaxLevel())));
         }
      });
      return out;
   }

   private static java.util.Map<String, String> pair(Block from, Block to) {
      String a = BuiltInRegistries.ITEM.getKey(from.asItem()).toString();
      return java.util.Map.of("key", a, "from", a, "to", BuiltInRegistries.ITEM.getKey(to.asItem()).toString());
   }

   public static List<java.util.Map<String, String>> blockPairs(String kind) {
      List<java.util.Map<String, String>> out = new ArrayList<>();
      java.util.function.BiConsumer<Block, Block> add = (from, to) -> {
         if (from != null && to != null && from.asItem() != Items.AIR && to.asItem() != Items.AIR) {
            out.add(pair(from, to));
         }
      };
      switch (kind) {
         case "stripping" -> {
            for (Block b : BuiltInRegistries.BLOCK) {
               add.accept(b, Services.PLATFORM.strippedBlock(b));
            }
         }
         case "waxing" -> ((BiMap<Block, Block>)HoneycombItem.WAXABLES.get()).forEach(add);
         case "unwaxing" -> ((BiMap<Block, Block>)HoneycombItem.WAXABLES.get()).forEach((from, to) -> add.accept(to, from));
         case "scraping" -> ((BiMap<Block, Block>)WeatheringCopper.PREVIOUS_BY_BLOCK.get()).forEach(add);
         case "flattening" -> ShovelItem.FLATTENABLES.forEach((from, to) -> add.accept(from, to.getBlock()));
         default -> {
         }
      }

      return out;
   }

   public static List<java.util.Map<String, String>> fluidEntries() {
      List<java.util.Map<String, String>> out = new ArrayList<>();
      for (Fluid f : BuiltInRegistries.FLUID) {
         try {
            Item bucket = f.getBucket();
            if (f instanceof FlowingFluid && f.isSource(f.defaultFluidState()) && bucket != Items.AIR && !f.defaultFluidState().createLegacyBlock().isAir()) {
               String k = BuiltInRegistries.FLUID.getKey(f).toString();
               out.add(java.util.Map.of("key", k, "fluid", k, "bucket", BuiltInRegistries.ITEM.getKey(bucket).toString()));
            }
         } catch (Throwable ignored) {
         }
      }

      return out;
   }

   public static List<java.util.Map<String, String>> tallFlowerEntries() {
      List<java.util.Map<String, String>> out = new ArrayList<>();
      for (Item i : BuiltInRegistries.ITEM) {
         if (i instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() instanceof net.minecraft.world.level.block.TallFlowerBlock) {
            String k = BuiltInRegistries.ITEM.getKey(i).toString();
            out.add(java.util.Map.of("key", k, "item", k));
         }
      }

      return out;
   }

   public static List<java.util.Map<String, String>> anvilRepairEntries() {
      List<Item> damageable = damageable();
      List<ItemStack> candidates = new ArrayList<>();
      for (Item cand : BuiltInRegistries.ITEM) {
         ItemStack c = new ItemStack(cand);
         if (!c.isEmpty()) {
            candidates.add(c);
         }
      }

      ConcurrentHashMap<Object, List<ItemStack>> byKey = new ConcurrentHashMap<>();
      return damageable.parallelStream().map(tool -> {
         ItemStack t = new ItemStack(tool);
         Object key = repairKey(tool);
         List<ItemStack> res = key != null ? new ArrayList<>(byKey.computeIfAbsent(key, k -> scanRepair(tool, t, candidates, null))) : scanRepair(tool, t, candidates, tool);
         res.removeIf(x -> x.getItem() == tool);
         if (res.isEmpty()) {
            return null;
         }

         String id = BuiltInRegistries.ITEM.getKey(tool).toString();
         return java.util.Map.of("key", id, "item", id, "materials", ids(res));
      }).filter(Objects::nonNull).toList();
   }

   public static List<java.util.Map<String, String>> anvilCombineEntries() {
      List<java.util.Map<String, String>> out = new ArrayList<>();
      for (Item tool : damageable()) {
         String id = BuiltInRegistries.ITEM.getKey(tool).toString();
         out.add(java.util.Map.of("key", id, "item", id));
      }

      return out;
   }

   private record AnvilBook(Holder.Reference<Enchantment> enchantment, String id, int level, ItemStack stack) {
   }

   private static List<ExtraVanillaPlugin.AnvilBook> anvilBooks(RegistryAccess access) {
      List<ExtraVanillaPlugin.AnvilBook> out = new ArrayList<>();
      access.registryOrThrow(Registries.ENCHANTMENT).holders().forEach(e -> {
         int max = e.value().getMaxLevel();
         out.add(
            new ExtraVanillaPlugin.AnvilBook(e, e.key().location().toString(), max, EnchantedBookItem.createForEnchantment(new EnchantmentInstance(e, max)))
         );
      });
      return out;
   }

   private static List<ExtraVanillaPlugin.AnvilBook> accepted(ItemStack base, List<ExtraVanillaPlugin.AnvilBook> books) {
      List<ExtraVanillaPlugin.AnvilBook> out = new ArrayList<>();
      for (ExtraVanillaPlugin.AnvilBook b : books) {
         try {
            if (dev.lorp.tei.platform.Services.PLATFORM.anvilAccepts(base, b.enchantment(), b.stack())) {
               out.add(b);
            }
         } catch (Throwable ignored) {
         }
      }

      return out;
   }

   private static boolean anvilEnchantable(Item item, ItemStack base) {
      return !base.isEmpty() && item != Items.BOOK && item != Items.ENCHANTED_BOOK && base.isEnchantable();
   }

   private static String joined(List<ExtraVanillaPlugin.AnvilBook> books, java.util.function.Function<ExtraVanillaPlugin.AnvilBook, String> text) {
      return books.stream().map(text).collect(java.util.stream.Collectors.joining(",", "[", "]"));
   }

   public static List<java.util.Map<String, String>> anvilEnchantEntries(RegistryAccess access) {
      List<java.util.Map<String, String>> out = new ArrayList<>();
      List<ExtraVanillaPlugin.AnvilBook> all = anvilBooks(access);
      java.util.Map<List<ExtraVanillaPlugin.AnvilBook>, String[]> shared = new java.util.HashMap<>();
      for (Item item : BuiltInRegistries.ITEM) {
         ItemStack base = new ItemStack(item);
         if (!anvilEnchantable(item, base)) {
            continue;
         }

         List<ExtraVanillaPlugin.AnvilBook> books = accepted(base, all);
         if (books.isEmpty()) {
            continue;
         }

         String id = BuiltInRegistries.ITEM.getKey(item).toString();
         String[] same = shared.computeIfAbsent(
            books,
            k -> new String[]{
               joined(k, b -> "{\"item\":\"minecraft:enchanted_book\",\"stored_enchantments\":{\"" + b.id() + "\":" + b.level() + "}}"),
               k.stream().map(ExtraVanillaPlugin.AnvilBook::id).collect(java.util.stream.Collectors.joining(","))
            }
         );
         String results = joined(books, b -> "{\"item\":\"" + id + "\",\"enchantments\":{\"" + b.id() + "\":" + b.level() + "}}");
         out.add(java.util.Map.of("key", id, "item", id, "books", same[0], "results", results, "rows", same[1]));
      }

      return out;
   }

   private static SimpleDisplay twoPlusOne(TeiCategory cat, ResourceLocation id, List<ItemStack> a, List<ItemStack> b, List<ItemStack> out) {
      return twoPlusOne(cat, id, a, b, out, List.of());
   }

   private static SimpleDisplay twoPlusOne(
      TeiCategory cat, ResourceLocation id, List<ItemStack> a, List<ItemStack> b, List<ItemStack> out, List<String> rows
   ) {
      return new ExtraVanillaPlugin.Info(
         SimpleDisplay.builder(cat, id)
            .slot(TeiSlot.input(0, 0, a))
            .slot(TeiSlot.input(49, 0, b))
            .slot(TeiSlot.output(107, 0, out))
            .decorate((g, font, x, y, mx, my, tick) -> {
               TeiDraw.plus(g, x + 27, y + 3);
               TeiDraw.emptyArrow(g, x + 75, y + 1);
            })
            .rows(rows)
      );
   }

   private static void grindstone(TeiRegistry r, RegistryAccess access, List<Item> damageable) {
      List<SimpleDisplay> out = new ArrayList<>();
      access.registryOrThrow(Registries.ENCHANTMENT)
         .holders()
         .forEach(
            e -> {
               if (!e.is(EnchantmentTags.CURSE)) {
                  ItemStack book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(e, ((Enchantment)e.value()).getMaxLevel()));
                  ResourceLocation k = e.key().location();
                  out.add(
                     grind(
                        TrulyEnoughItems.id("grindstone/disenchant/" + k.getNamespace() + "/" + k.getPath()),
                        List.of(book),
                        List.of(),
                        List.of(new ItemStack(Items.BOOK))
                     )
                  );
               }
            }
         );

      for (Item tool : damageable) {
         out.add(
            grind(
               TrulyEnoughItems.id("grindstone/repair/" + path(tool)), List.of(damaged(tool, 0.75)), List.of(damaged(tool, 0.75)), List.of(damaged(tool, 0.45))
            )
         );
      }

      r.addDisplays(out);
   }

   public static SimpleDisplay grind(ResourceLocation id, List<ItemStack> top, List<ItemStack> bottom, List<ItemStack> out) {
      return new ExtraVanillaPlugin.Info(
         SimpleDisplay.builder(GRINDSTONE, id)
            .background((g, x, y) -> TeiDraw.tex(g, GRINDSTONE_TEX, x, y, 116, 56, 30, 15, 116, 56))
            .slot(TeiSlot.input(18, 3, top).noBack())
            .slot(TeiSlot.input(18, 24, bottom).noBack())
            .slot(TeiSlot.output(98, 18, out).noBack())
      );
   }

   private static void trims(TeiRegistry r, RegistryAccess access) {
      List<SimpleDisplay> out = new ArrayList<>();

      for (RecipeHolder<SmithingRecipe> h : r.recipeManager().getAllRecipesFor(RecipeType.SMITHING)) {
         Recipe templates = h.value();
         if (templates instanceof SmithingTrimRecipe) {
            SmithingTrimRecipe trim = (SmithingTrimRecipe)templates;
            List<ItemStack> templatesx = VanillaPlugin.stacks(trim.template);
            List<ItemStack> bases = VanillaPlugin.stacks(trim.base);
            List<ItemStack> adds = VanillaPlugin.stacks(trim.addition);
            if (!templatesx.isEmpty() && !bases.isEmpty() && !adds.isEmpty()) {
               int combos = Math.min(48, Math.max(bases.size(), adds.size()));
               List<ItemStack> tb = new ArrayList<>();
               List<ItemStack> ta = new ArrayList<>();
               List<ItemStack> tr = new ArrayList<>();

               for (int i = 0; i < combos; i++) {
                  ItemStack b = bases.get(i % bases.size());
                  ItemStack a = adds.get(i % adds.size());

                  ItemStack res;
                  try {
                     res = trim.assemble(new SmithingRecipeInput(templatesx.getFirst(), b, a), access);
                  } catch (Throwable var18) {
                     continue;
                  }

                  if (!res.isEmpty()) {
                     tb.add(b);
                     ta.add(a);
                     tr.add(res);
                  }
               }

               if (!tr.isEmpty()) {
                  out.add(
                     new ExtraVanillaPlugin.Info(
                        SimpleDisplay.builder(VanillaPlugin.SMITHING, h.id())
                           .slot(TeiSlot.input(0, 0, templatesx))
                           .slot(TeiSlot.input(18, 0, tb))
                           .slot(TeiSlot.input(36, 0, ta))
                           .slot(TeiSlot.output(94, 0, tr))
                           .decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 62, y + 1))
                     )
                  );
               }
            }
         }
      }

      r.addDisplays(out);
   }

   private static void world(TeiRegistry r, RegistryAccess access) {
      List<ItemStack> axes = tag(access, ItemTags.AXES);
      List<ItemStack> hoes = tag(access, ItemTags.HOES);
      List<ItemStack> shovels = tag(access, ItemTags.SHOVELS);
      List<ItemStack> honey = List.of(new ItemStack(Items.HONEYCOMB));
      List<SimpleDisplay> out = new ArrayList<>();

      for (Block b : BuiltInRegistries.BLOCK) {
         Block strip = Services.PLATFORM.strippedBlock(b);
         if (strip != null) {
            worldPair(out, "strip", b, axes, strip);
         }
      }

      ((BiMap<Block, Block>)HoneycombItem.WAXABLES.get()).forEach((from, to) -> {
         worldPair(out, "wax", from, honey, to);
         worldPair(out, "unwax", to, axes, from);
      });
      ((BiMap<Block, Block>)WeatheringCopper.PREVIOUS_BY_BLOCK.get()).forEach((from, to) -> worldPair(out, "scrape", from, axes, to));
      ShovelItem.FLATTENABLES.forEach((from, to) -> worldPair(out, "path", from, shovels, to.getBlock()));
      worldPair(out, "till", Blocks.DIRT, hoes, Blocks.FARMLAND);
      worldPair(out, "till", Blocks.GRASS_BLOCK, hoes, Blocks.FARMLAND);
      worldPair(out, "till", Blocks.DIRT_PATH, hoes, Blocks.FARMLAND);
      worldPair(out, "till", Blocks.COARSE_DIRT, hoes, Blocks.DIRT);
      out.add(
         worldN(
            "till/minecraft/rooted_dirt",
            List.of(in(List.of(new ItemStack(Blocks.ROOTED_DIRT))), in(hoes)),
            List.of(List.of(new ItemStack(Blocks.DIRT)), List.of(new ItemStack(Items.HANGING_ROOTS)))
         )
      );
      r.addDisplays(out);
   }

   private static void oxidizing(TeiRegistry r) {
      List<SimpleDisplay> out = new ArrayList<>();
      ((BiMap<Block, Block>)WeatheringCopper.NEXT_BY_BLOCK.get()).forEach((from, to) -> {
         ItemStack a = new ItemStack(from);
         ItemStack c = new ItemStack(to);
         if (!a.isEmpty() && !c.isEmpty()) {
            ResourceLocation k = BuiltInRegistries.BLOCK.getKey(from);
            out.add(
               new ExtraVanillaPlugin.Info(
                  SimpleDisplay.builder(OXIDIZING, TrulyEnoughItems.id("oxidizing/" + k.getNamespace() + "/" + k.getPath()))
                     .size(82, 18)
                     .slot(TeiSlot.input(0, 0, List.of(a)))
                     .slot(TeiSlot.output(64, 0, List.of(c)))
                     .decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 28, y + 1))
               )
            );
         }
      });
      r.addDisplays(out);
   }

   private static void worldPair(List<SimpleDisplay> out, String kind, Block from, List<ItemStack> tools, Block to) {
      ItemStack a = new ItemStack(from);
      ItemStack c = new ItemStack(to);
      if (!a.isEmpty() && !c.isEmpty() && !tools.isEmpty()) {
         ResourceLocation k = BuiltInRegistries.BLOCK.getKey(from);
         out.add(twoPlusOne(WORLD, TrulyEnoughItems.id("world/" + kind + "/" + k.getNamespace() + "/" + k.getPath()), List.of(a), tools, List.of(c)));
      }
   }

   private static void tagGrid(TeiRegistry r, RegistryAccess access, TeiCategory cat, TagKey<Item> key, String id) {
      grid(r, cat, tag(access, key), id, Component.literal("#" + key.location()));
   }

   private static void grid(TeiRegistry r, TeiCategory cat, List<ItemStack> items, String id, Component note) {
      if (!items.isEmpty()) {
         int rows = (items.size() - 1) / 8 + 1;
         SimpleDisplay.Builder b = SimpleDisplay.builder(cat, TrulyEnoughItems.id(id))
            .size(144, rows * 18 + 24)
            .slot(TeiSlot.catalyst(63, 0, cat.workstations()));

         for (int i = 0; i < items.size(); i++) {
            b.slot(TeiSlot.input(i % 8 * 18, i / 8 * 18 + 24, List.of(items.get(i))).withNote(note));
         }

         r.addDisplay(new ExtraVanillaPlugin.NoMark(b, false));
      }
   }

   private static void special(TeiRegistry r, RegistryAccess access, List<Item> damageable) {
      List<SimpleDisplay> out = new ArrayList<>();
      out.add(
         craft(
            "map_cloning",
            List.of(List.of(new ItemStack(Items.FILLED_MAP)), List.of(new ItemStack(Items.MAP))),
            List.of(new ItemStack(Items.FILLED_MAP, 2)),
            true
         )
      );
      out.add(
         craft(
            "book_cloning",
            List.of(List.of(new ItemStack(Items.WRITTEN_BOOK)), List.of(new ItemStack(Items.WRITABLE_BOOK))),
            List.of(new ItemStack(Items.WRITTEN_BOOK, 2)),
            true
         )
      );

      for (Item tool : damageable) {
         out.add(craft("repair_item/" + path(tool), List.of(List.of(damaged(tool, 0.75)), List.of(damaged(tool, 0.75))), List.of(damaged(tool, 0.45)), true));
      }

      for (ItemStack armor : tag(access, ItemTags.DYEABLE)) {
         List<ItemStack> dyes = new ArrayList<>();
         List<ItemStack> res = new ArrayList<>();
         List<ItemStack> bases = new ArrayList<>();

         for (DyeColor c : DyeColor.values()) {
            DyeItem dye = DyeItem.byColor(c);
            bases.add(armor.copy());
            dyes.add(new ItemStack(dye));
            res.add(DyedItemColor.applyDyes(armor.copy(), List.of(dye)));
         }

         out.add(craft("armor_dye/" + path(armor.getItem()), List.of(bases, dyes), res, true));
      }

      for (int flight = 1; flight <= 3; flight++) {
         List<List<ItemStack>> in = new ArrayList<>();
         in.add(List.of(new ItemStack(Items.PAPER)));

         for (int i = 0; i < flight; i++) {
            in.add(List.of(new ItemStack(Items.GUNPOWDER)));
         }

         ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET, 3);
         rocket.set(DataComponents.FIREWORKS, new Fireworks(flight, List.of()));
         out.add(craft("firework_rocket/" + flight, in, List.of(rocket), true));
      }

      List<ItemStack> flowers = new ArrayList<>();
      List<ItemStack> stews = new ArrayList<>();

      for (SuspiciousEffectHolder h : SuspiciousEffectHolder.getAllEffectHolders()) {
         ItemStack flower = h instanceof ItemLike il ? new ItemStack(il) : ItemStack.EMPTY;
         if (!flower.isEmpty()) {
            ItemStack stew = new ItemStack(Items.SUSPICIOUS_STEW);
            stew.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, h.getSuspiciousEffects());
            flowers.add(flower);
            stews.add(stew);
         }
      }

      if (!flowers.isEmpty()) {
         out.add(
            craft(
               "suspicious_stew",
               List.of(List.of(new ItemStack(Items.BOWL)), List.of(new ItemStack(Items.RED_MUSHROOM)), List.of(new ItemStack(Items.BROWN_MUSHROOM)), flowers),
               stews,
               true
            )
         );
      }

      List<ItemStack> lingering = new ArrayList<>();
      List<ItemStack> tipped = new ArrayList<>();

      for (Holder<Potion> p : BuiltInRegistries.POTION.holders().toList()) {
         lingering.add(PotionContents.createItemStack(Items.LINGERING_POTION, p));
         ItemStack arrows = PotionContents.createItemStack(Items.TIPPED_ARROW, p);
         arrows.setCount(8);
         tipped.add(arrows);
      }

      List<List<ItemStack>> arrowGrid = new ArrayList<>();

      for (int i = 0; i < 9; i++) {
         arrowGrid.add(i == 4 ? lingering : List.of(new ItemStack(Items.ARROW)));
      }

      out.add(craft("tipped_arrow", arrowGrid, tipped, false));
      r.addDisplays(out);
   }

   private static SimpleDisplay craft(String id, List<List<ItemStack>> inputs, List<ItemStack> output, boolean shapeless) {
      SimpleDisplay.Builder b = SimpleDisplay.builder(VanillaPlugin.CRAFTING, TrulyEnoughItems.id("special/" + id));

      for (int i = 0; i < 9; i++) {
         b.slot(TeiSlot.input(i % 3 * 18, i / 3 * 18, i < inputs.size() ? inputs.get(i) : List.of()));
      }

      b.slot(TeiSlot.largeOutput(92, 14, output));
      b.decorate((g, font, x, y, mx, my, tick) -> TeiDraw.emptyArrow(g, x + 60, y + 18));
      if (shapeless) {
         b.decorate((g, font, x, y, mx, my, tick) -> TeiDraw.shapeless(g, x + 97, y));
         b.tooltip(97, 0, 16, 13, List.of(Component.translatable("tei.recipe.shapeless")));
      }

      return new ExtraVanillaPlugin.Info(b);
   }

   private record In(List<ItemStack> stacks, boolean kept, @Nullable Component note) {
   }

   private static ExtraVanillaPlugin.In in(List<ItemStack> stacks) {
      return new ExtraVanillaPlugin.In(stacks, false, null);
   }

   private static ExtraVanillaPlugin.In kept(List<ItemStack> stacks) {
      return new ExtraVanillaPlugin.In(stacks, true, null);
   }

   private static ExtraVanillaPlugin.In kept(List<ItemStack> stacks, Component note) {
      return new ExtraVanillaPlugin.In(stacks, true, note);
   }

   private static SimpleDisplay worldN(String id, List<ExtraVanillaPlugin.In> ins, List<List<ItemStack>> outs) {
      int total = ins.size() * 18 + (ins.size() - 1) * 21 + 32 + outs.size() * 18;
      int x = 0;
      SimpleDisplay.Builder b = SimpleDisplay.builder(WORLD, TrulyEnoughItems.id("world/" + id)).size(total, 18);

      List<Integer> plus = new ArrayList<>();

      for (int i = 0; i < ins.size(); i++) {
         ExtraVanillaPlugin.In in = ins.get(i);
         TeiSlot slot = in.kept ? TeiSlot.catalyst(x, 0, in.stacks) : TeiSlot.input(x, 0, in.stacks);
         if (in.note != null) {
            slot = slot.withNote(in.note);
         }

         b.slot(slot);
         x += 18;
         if (i < ins.size() - 1) {
            plus.add(x + 4);
            x += 21;
         }
      }

      int arrow = x + 4;
      x += 32;

      for (List<ItemStack> o : outs) {
         b.slot(TeiSlot.output(x, 0, o));
         x += 18;
      }

      b.decorate((g, font, dx, dy, mx, my, tick) -> {
         for (int px : plus) {
            TeiDraw.plus(g, dx + px, dy + 3);
         }

         TeiDraw.emptyArrow(g, dx + arrow, dy + 1);
      });
      return new ExtraVanillaPlugin.Info(b);
   }

   private static List<ItemStack> one(ItemLike item) {
      return List.of(new ItemStack(item));
   }

   private static List<ItemStack> fluid(Fluid f) {
      return List.of(FluidIngredients.stack(f));
   }

   private static void worldExtra(TeiRegistry r, RegistryAccess access) {
      List<SimpleDisplay> out = new ArrayList<>();
      List<ItemStack> water = fluid(Fluids.WATER);
      List<ItemStack> lava = fluid(Fluids.LAVA);

      for (DyeColor c : DyeColor.values()) {
         Item powder = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(c.getName() + "_concrete_powder"));
         Item concrete = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(c.getName() + "_concrete"));
         if (powder != Items.AIR && concrete != Items.AIR) {
            out.add(worldN("concrete/minecraft/" + c.getName(), List.of(in(one(powder)), kept(water)), List.of(one(concrete))));
         }
      }

      out.add(
         worldN(
            "shearing/minecraft/pumpkin",
            List.of(in(one(Items.PUMPKIN)), kept(List.of(damaged(Items.SHEARS, 0.0)))),
            List.of(List.of(new ItemStack(Items.PUMPKIN_SEEDS, 4)), one(Items.CARVED_PUMPKIN))
         )
      );
      out.add(worldN("fluid_spring/minecraft/water", List.of(kept(water), kept(water)), List.of(water)));
      out.add(worldN("fluid_interaction/minecraft/cobblestone", List.of(kept(water), kept(lava)), List.of(one(Items.COBBLESTONE))));
      out.add(worldN("fluid_interaction/minecraft/stone", List.of(kept(water), kept(lava)), List.of(one(Items.STONE))));
      out.add(worldN("fluid_interaction/minecraft/obsidian", List.of(in(lava), kept(water)), List.of(one(Items.OBSIDIAN))));
      out.add(
         worldN(
            "fluid_interaction/minecraft/basalt",
            List.of(
               kept(lava),
               kept(one(Items.SOUL_SOIL), Component.translatable("tei.world.basalt.soul_soil")),
               kept(one(Items.BLUE_ICE), Component.translatable("tei.world.basalt.blue_ice"))
            ),
            List.of(one(Items.BASALT))
         )
      );

      for (Fluid f : BuiltInRegistries.FLUID) {
         try {
            Item bucket = f.getBucket();
            if (f instanceof FlowingFluid && f.isSource(f.defaultFluidState()) && bucket != Items.AIR && !f.defaultFluidState().createLegacyBlock().isAir()) {
               ResourceLocation k = BuiltInRegistries.FLUID.getKey(f);
               out.add(worldN("bucket_filling/" + k.getNamespace() + "/" + k.getPath(), List.of(in(one(Items.BUCKET)), in(fluid(f))), List.of(one(bucket))));
            }
         } catch (Throwable ignored) {
         }
      }

      ItemStack waterBottle = PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER);
      out.add(worldN("unique/minecraft/water_bottle", List.of(in(one(Items.GLASS_BOTTLE)), kept(water)), List.of(List.of(waterBottle))));
      out.add(worldN("unique/minecraft/mud", List.of(in(one(Items.DIRT)), in(List.of(waterBottle))), List.of(one(Items.MUD))));

      for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.DYEABLE)) {
         Item item = h.value();
         List<ItemStack> dyed = new ArrayList<>();

         for (DyeColor c : DyeColor.values()) {
            ItemStack st = new ItemStack(item);
            st.set(DataComponents.DYED_COLOR, new DyedItemColor(c.getTextureDiffuseColor() & 16777215, true));
            dyed.add(st);
         }

         ResourceLocation k = BuiltInRegistries.ITEM.getKey(item);
         out.add(
            worldN(
               "cauldron_washing/" + k.getNamespace() + "/" + k.getPath(),
               List.of(in(dyed), kept(one(Items.CAULDRON)), in(water)),
               List.of(one(item))
            )
         );
      }

      for (Item i : BuiltInRegistries.ITEM) {
         if (i instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() instanceof net.minecraft.world.level.block.TallFlowerBlock) {
            ResourceLocation k = BuiltInRegistries.ITEM.getKey(i);
            out.add(worldN("flower_duping/" + k.getNamespace() + "/" + k.getPath(), List.of(kept(one(i)), in(one(Items.BONE_MEAL))), List.of(one(i))));
         }
      }

      r.addDisplays(out);
   }

   private static void anvilExtra(TeiRegistry r, RegistryAccess access, List<Item> damageable) {
      List<SimpleDisplay> out = new ArrayList<>();
      boolean anvilData = dev.lorp.tei.api.TeiMenus.replaced(ANVIL);
      for (Item tool : anvilData ? List.<Item>of() : damageable) {
         out.add(
            twoPlusOne(
               ANVIL,
               TrulyEnoughItems.id("anvil/combine/" + path(tool)),
               List.of(damaged(tool, 0.75)),
               List.of(damaged(tool, 0.75)),
               List.of(damaged(tool, 0.45))
            )
         );
      }

      boolean grindstoneData = dev.lorp.tei.api.TeiMenus.replaced(GRINDSTONE);
      if (!anvilData || !grindstoneData) {
         List<ExtraVanillaPlugin.AnvilBook> all = anvilBooks(access);
         for (Item item : BuiltInRegistries.ITEM) {
            ItemStack base = new ItemStack(item);
            if (!anvilEnchantable(item, base)) {
               continue;
            }

            List<ExtraVanillaPlugin.AnvilBook> books = accepted(base, all);
            if (books.isEmpty()) {
               continue;
            }

            List<ItemStack> results = books.stream().map(b -> {
               ItemStack res = base.copy();
               res.enchant(b.enchantment(), b.level());
               return res;
            }).toList();
            if (!anvilData) {
               out.add(
                  twoPlusOne(
                     ANVIL,
                     TrulyEnoughItems.id("anvil/enchant/" + path(item)),
                     List.of(base),
                     books.stream().map(ExtraVanillaPlugin.AnvilBook::stack).toList(),
                     results,
                     books.stream().map(b -> b.id().replace(':', '/')).toList()
                  )
               );
            }

            if (!grindstoneData) {
               out.add(grind(TrulyEnoughItems.id("grindstone/disenchant_item/" + path(item)), results, List.of(), List.of(base)));
            }
         }
      }

      r.addDisplays(out);
   }

   private static void craftingExtra(TeiRegistry r, RegistryAccess access) {
      List<SimpleDisplay> out = new ArrayList<>();

      for (DyeColor c : DyeColor.values()) {
         ItemStack star = new ItemStack(Items.FIREWORK_STAR);
         star.set(
            DataComponents.FIREWORK_EXPLOSION,
            new net.minecraft.world.item.component.FireworkExplosion(
               net.minecraft.world.item.component.FireworkExplosion.Shape.SMALL_BALL,
               it.unimi.dsi.fastutil.ints.IntList.of(c.getFireworkColor()),
               it.unimi.dsi.fastutil.ints.IntList.of(),
               false,
               false
            )
         );
         out.add(craft("firework_star/" + c.getName(), List.of(one(Items.GUNPOWDER), one(DyeItem.byColor(c))), List.of(star), true));
         ItemStack faded = star.copy();
         faded.set(
            DataComponents.FIREWORK_EXPLOSION,
            new net.minecraft.world.item.component.FireworkExplosion(
               net.minecraft.world.item.component.FireworkExplosion.Shape.SMALL_BALL,
               it.unimi.dsi.fastutil.ints.IntList.of(c.getFireworkColor()),
               it.unimi.dsi.fastutil.ints.IntList.of(DyeColor.WHITE.getFireworkColor()),
               false,
               false
            )
         );
         out.add(craft("firework_star_fade/" + c.getName(), List.of(List.of(star), one(DyeItem.byColor(DyeColor.WHITE))), List.of(faded), true));
         Block box = net.minecraft.world.level.block.ShulkerBoxBlock.getBlockByColor(c);
         out.add(craft("shulker_box_dyeing/" + c.getName(), List.of(one(Items.SHULKER_BOX), one(DyeItem.byColor(c))), one(box), true));
      }

      Holder<net.minecraft.world.level.block.entity.BannerPattern> pattern = access.registryOrThrow(Registries.BANNER_PATTERN)
         .holders()
         .findFirst()
         .orElse(null);
      if (pattern != null) {
         for (DyeColor c : DyeColor.values()) {
            Item bannerItem = net.minecraft.world.level.block.BannerBlock.byColor(c).asItem();
            DyeColor layer = c == DyeColor.WHITE ? DyeColor.BLACK : DyeColor.WHITE;
            net.minecraft.world.level.block.entity.BannerPatternLayers layers = new net.minecraft.world.level.block.entity.BannerPatternLayers.Builder()
               .add(pattern, layer)
               .build();
            ItemStack patterned = new ItemStack(bannerItem);
            patterned.set(DataComponents.BANNER_PATTERNS, layers);
            out.add(craft("banner_duplicate/" + c.getName(), List.of(List.of(patterned), one(bannerItem)), List.of(patterned.copy()), true));
            ItemStack shield = new ItemStack(Items.SHIELD);
            shield.set(DataComponents.BANNER_PATTERNS, layers);
            shield.set(DataComponents.BASE_COLOR, c);
            out.add(craft("shield_decoration/" + c.getName(), List.of(List.of(patterned), one(Items.SHIELD)), List.of(shield), true));
         }
      }

      r.addDisplays(out);
   }

   private static final class NoMark extends SimpleDisplay {
      private final boolean tree;

      NoMark(SimpleDisplay.Builder b, boolean tree) {
         super(b);
         this.tree = tree;
      }

      @Override
      public boolean catalystMark(TeiSlot slot) {
         return false;
      }

      @Override
      public boolean usableForRecipeTree() {
         return this.tree;
      }
   }

   private static final class Info extends SimpleDisplay {
      Info(SimpleDisplay.Builder b) {
         super(b);
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }
   }
}
