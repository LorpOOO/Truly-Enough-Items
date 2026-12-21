package dev.lorp.tei.plugin.external;

import dev.emi.emi.VanillaPlugin;
import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.EmiExclusionArea;
import dev.emi.emi.api.EmiInitRegistry;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.EmiScreenBoundsProvider;
import dev.emi.emi.api.EmiStackProvider;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.EmiRecipeDecorator;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiRegistryAdapter;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.registry.EmiRecipeFiller;
import dev.emi.emi.registry.EmiComparisonDefaults;
import dev.emi.emi.registry.EmiIngredientSerializers;
import dev.emi.emi.registry.EmiRecipes;
import dev.emi.emi.registry.EmiTags;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.CategoryIcons;
import dev.lorp.tei.api.CategoryWorkstations;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.client.ExclusionAreas;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.HiddenStacks;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.TeiAliases;
import dev.lorp.tei.core.IndexTimings;
import dev.lorp.tei.core.PluginManager;
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.platform.BuiltinPlugins;
import dev.lorp.tei.platform.Platform;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.external.CatalogPlugin;
import dev.lorp.tei.plugin.vanilla.ExtraVanillaPlugin;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

public final class WidgetPlugin extends SlicedBridge {
   private static final ResourceLocation INFO_ID = TrulyEnoughItems.id("information");
   private static final Set<ResourceLocation> VANILLA_TYPES = Set.of(
      ResourceLocation.withDefaultNamespace("crafting"),
      ResourceLocation.withDefaultNamespace("smelting"),
      ResourceLocation.withDefaultNamespace("blasting"),
      ResourceLocation.withDefaultNamespace("smoking"),
      ResourceLocation.withDefaultNamespace("campfire_cooking"),
      ResourceLocation.withDefaultNamespace("stonecutting"),
      ResourceLocation.withDefaultNamespace("smithing")
   );
   private static final Set<String> SKIPPED_CATEGORIES = Set.of(
      "emi:tag", "emi:ingredient", "emi:resolution", "modern_industrialization:multiblock_shapes", "tei:trade_loot"
   );
   private static List<WidgetPlugin.Container> plugins;
   public static volatile Set<ResourceLocation> covered = Set.of();
   public static volatile Set<String> emiMods = Set.of();
   public static volatile Set<ResourceLocation> coveredRecipes = Set.of();
   private volatile List<TeiCategory> categories = List.of();
   private volatile List<TeiDisplay> displays = List.of();
   private final Map<ResourceLocation, EmiRecipeCategory> emiCategories = new LinkedHashMap<>();
   private final Map<EmiRecipeCategory, List<EmiIngredient>> workstations = new LinkedHashMap<>();
   private final ArrayList<EmiRecipe> recipes = new ArrayList<>();
   private final Map<EmiRecipe, String> owner = new IdentityHashMap<>();
   private final List<Predicate<EmiRecipe>> removals = new ArrayList<>();
   private final List<Entry<String, Consumer<Consumer<EmiRecipe>>>> deferred = new ArrayList<>();
   private final List<EmiRecipeDecorator> decorators = new ArrayList<>();
   private final Map<Object, Comparison> comparisons = new HashMap<>();
   private final Map<MenuType<?>, List<EmiRecipeHandler<?>>> handlers = new HashMap<>();
   private final List<Entry<Class<?>, EmiDragDropHandler<?>>> dragDrop = new ArrayList<>();
   private final List<Predicate<EmiStack>> disabled = new ArrayList<>();
   private final Map<Predicate<EmiStack>, EmiStack> disabledExact = new IdentityHashMap<>();
   private final List<Predicate<EmiStack>> removedFromIndex = new ArrayList<>();
   private String currentMod = "unknown";
   private final List<EmiStack> addedStacks = new ArrayList<>();
   private final List<Entry<Class<?>, EmiStackProvider<?>>> providers = new ArrayList<>();
   public static volatile List<Entry<Class<?>, EmiStackProvider<?>>> stackProviders = List.of();
   private TeiCategory infoCategory;

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("widget_bridge");
   }

   @Override
   public int priority() {
      return 600;
   }

   private static synchronized List<WidgetPlugin.Container> plugins() {
      if (plugins != null) {
         return plugins;
      } else {
         List<WidgetPlugin.Container> found = new ArrayList<>();
         Set<String> mods = new HashSet<>();
         if (!Services.PLATFORM.isModLoaded("emi")) {
            Platform.PluginKind kind = Platform.PluginKind.EMI;

            for (Platform.PluginCandidate c : BuiltinPlugins.with(kind, Services.PLATFORM.plugins(kind))) {
               String name = c.className();
               if (!name.startsWith("dev.emi.emi.")) {
                  String modId = c.modId();

                  try {
                     Class<?> cls = Class.forName(name);
                     if (!EmiPlugin.class.isAssignableFrom(cls)) {
                        TrulyEnoughItems.LOGGER.warn("[TEI] EmiEntrypoint {} does not implement EmiPlugin", name);
                     } else {
                        found.add(new WidgetPlugin.Container((EmiPlugin)cls.getConstructor().newInstance(), modId));
                        mods.add(modId);
                     }
                  } catch (Throwable var8) {
                     TrulyEnoughItems.LOGGER.warn("[TEI] Could not load EMI plugin {}: {}", name, var8.toString());
                  }
               }
            }
         }

         TrulyEnoughItems.LOGGER.info("[TEI] Found {} EMI plugin(s): {}", found.size(), found.stream().map(cx -> cx.plugin().getClass().getName()).toList());
         plugins = List.copyOf(found);
         return plugins;
      }
   }

   @Override
   public void prepare(RegistryAccess access) {
      List<WidgetPlugin.Container> list = plugins();
      this.job = null;
      this.regSteps = null;
      this.emiCategories.clear();
      this.workstations.clear();
      this.recipes.clear();
      this.owner.clear();
      this.removals.clear();
      this.deferred.clear();
      this.decorators.clear();
      this.comparisons.clear();
      this.handlers.clear();
      this.dragDrop.clear();
      this.disabled.clear();
      this.disabledExact.clear();
      this.removedFromIndex.clear();
      this.addedStacks.clear();
      this.providers.clear();
      ExclusionAreas.clearSource("emi");
      TeiAliases.clearSource("emi");
      VanillaPlugin.init();
      EmiComparisonDefaults.comparisons = Map.of();
      ArrayDeque<Runnable> steps = new ArrayDeque<>();
      EmiInitRegistry init = new WidgetPlugin.InitRegistry();

      for (WidgetPlugin.Container c : list) {
         steps.add(() -> this.run(c, "initialize", () -> c.plugin().initialize(init)));
      }

      EmiRegistry[] reg = new EmiRegistry[1];
      steps.add(() -> reg[0] = new WidgetPlugin.Registry());

      for (WidgetPlugin.Container c : list) {
         steps.add(() -> this.run(c, "register", () -> c.plugin().register(reg[0])));
      }

      steps.add(() -> CatalogPlugin.timedUnit("emi afterRegister", this::afterRegister));
      this.regSteps = steps;
   }

   private void afterRegister() {
      List<Predicate<EmiStack>> indexFilters = new ArrayList<>();
      Map<Object, List<EmiStack>> exactByKey = new HashMap<>();

      for (Predicate<EmiStack> p : this.disabled) {
         EmiStack exact = this.disabledExact.get(p);
         Object key = null;
         if (exact != null) {
            try {
               key = exact.getKey();
            } catch (Throwable var13) {
            }
         }

         if (key != null) {
            exactByKey.computeIfAbsent(key, k -> new ArrayList<>()).add(exact);
         } else {
            indexFilters.add(p);
         }
      }

      indexFilters.addAll(this.removedFromIndex);
      HiddenStacks.setPluginFilters(indexFilters.isEmpty() && exactByKey.isEmpty() ? List.of() : List.of(stack -> {
         EmiStack es = indexStack(stack);
         if (es == null) {
            return false;
         } else {
            if (!exactByKey.isEmpty()) {
               try {
                  List<EmiStack> same = exactByKey.get(es.getKey());
                  if (same != null) {
                     for (EmiStack ex : same) {
                        try {
                           if (es.equals(ex)) {
                              return true;
                           }
                        } catch (Throwable var7x) {
                        }
                     }
                  }
               } catch (Throwable var8x) {
               }
            }

            for (Predicate<EmiStack> p : indexFilters) {
               try {
                  if (p.test(es)) {
                     return true;
                  }
               } catch (Throwable var6x) {
               }
            }

            return false;
         }
      }));

      for (Entry<String, Consumer<Consumer<EmiRecipe>>> d : this.deferred) {
         this.currentMod = d.getKey();

         try {
            d.getValue().accept(this::addRecipe);
         } catch (Throwable var12) {
            TrulyEnoughItems.LOGGER.warn("[TEI] EMI deferred recipes failed: {}", var12.toString());
         }
      }

      this.currentMod = "emi_data";

      for (EmiRecipe r : WidgetDataLoaders.additions()) {
         this.addRecipe(r);
      }

      List<Predicate<EmiRecipe>> filters = new ArrayList<>(this.removals);
      filters.addAll(WidgetDataLoaders.filters());
      EmiComparisonDefaults.comparisons = Map.copyOf(this.comparisons);
      EmiRecipeFiller.handlers = Map.copyOf(this.handlers);
      WidgetGhost.handlers = List.copyOf(this.dragDrop);
      stackProviders = List.copyOf(this.providers);
      this.buildDisplays(filters);
      if (filters.isEmpty()) {
         RecipeIndex.removalFilter = null;
      } else {
         Map<ResourceLocation, EmiRecipeCategory> byTei = new HashMap<>();
         Map<ResourceLocation, EmiRecipeCategory> vanilla = vanillaCategories();

         for (Entry<ResourceLocation, TeiCategory> e : this.builtInCategories().entrySet()) {
            EmiRecipeCategory ec = vanilla.get(e.getKey());
            if (ec != null) {
               byTei.put(e.getValue().id(), ec);
            }
         }

         for (EmiRecipeCategory ec : this.emiCategories.values()) {
            byTei.putIfAbsent(ec.getId(), ec);
         }

         RecipeIndex.removalFilter = WidgetDisplayRemovals.of(filters, byTei);
      }
   }

   private static Map<ResourceLocation, EmiRecipeCategory> vanillaCategories() {
      Map<ResourceLocation, EmiRecipeCategory> out = new HashMap<>();

      for (EmiRecipeCategory c : new EmiRecipeCategory[]{
         VanillaEmiRecipeCategories.CRAFTING,
         VanillaEmiRecipeCategories.SMELTING,
         VanillaEmiRecipeCategories.BLASTING,
         VanillaEmiRecipeCategories.SMOKING,
         VanillaEmiRecipeCategories.CAMPFIRE_COOKING,
         VanillaEmiRecipeCategories.STONECUTTING,
         VanillaEmiRecipeCategories.SMITHING,
         VanillaEmiRecipeCategories.FUEL,
         VanillaEmiRecipeCategories.COMPOSTING,
         VanillaEmiRecipeCategories.BREWING,
         VanillaEmiRecipeCategories.ANVIL_REPAIRING,
         VanillaEmiRecipeCategories.GRINDING,
         VanillaEmiRecipeCategories.WORLD_INTERACTION,
         VanillaEmiRecipeCategories.INFO
      }) {
         if (c != null && c.getId() != null) {
            out.put(c.getId(), c);
         }
      }

      return out;
   }

   @Nullable
   public static EmiRecipe emiRecipeOf(@Nullable TeiDisplay d) {
      return WidgetDisplay.emiRecipeOf(d);
   }

   public static EmiStack indexStack(ItemStack stack) {
      Fluid fluid = FluidIngredients.fluidOf(stack);
      if (fluid != null) {
         return EmiStack.of(fluid);
      } else {
         return ModIngredientStacks.isCarrier(stack) ? null : EmiStack.of(stack);
      }
   }

   @Nullable
   public static ItemStack providedStack(Screen screen, int x, int y) {
      for (Entry<Class<?>, EmiStackProvider<?>> e : stackProviders) {
         if (e.getKey().isInstance(screen)) {
            try {
               EmiStackInteraction interaction = ((EmiStackProvider<Screen>)e.getValue()).getStackAt(screen, x, y);
               if (interaction != null && !interaction.isEmpty()) {
                  for (EmiStack s : interaction.getStack().getEmiStacks()) {
                     ItemStack out = listStack(s);
                     if (out != null) {
                        return out;
                     }
                  }
               }
            } catch (Throwable var9) {
            }
         }
      }

      return null;
   }

   @Nullable
   private static ItemStack listStack(EmiStack s) {
      if (s != null && !s.isEmpty()) {
         if (s.getKey() instanceof Fluid f) {
            return FluidIngredients.stack(f);
         } else {
            ItemStack is = s.getItemStack();
            return is.isEmpty() ? null : is.copyWithCount(1);
         }
      } else {
         return null;
      }
   }

   @Override
   public List<ItemStack> extraListStacks() {
      List<ItemStack> out = new ArrayList<>();

      for (EmiStack s : this.addedStacks) {
         try {
            ItemStack is = listStack(s);
            if (is != null) {
               out.add(is);
            }
         } catch (Throwable var5) {
         }
      }

      return out;
   }

   private void run(WidgetPlugin.Container c, String stage, Runnable r) {
      this.currentMod = c.modId();
      long t = System.nanoTime();

      try {
         r.run();
      } catch (Throwable var5) {
         TrulyEnoughItems.LOGGER
            .warn("[TEI] EMI plugin {} ({}) failed in {}: {}", new Object[]{c.plugin().getClass().getName(), c.modId(), stage, var5.toString()});
      }

      IndexTimings.unit("emi " + stage + " " + c.modId(), System.nanoTime() - t);
   }

   private void addRecipe(EmiRecipe recipe) {
      if (recipe != null) {
         this.recipes.add(recipe);
         this.owner.put(recipe, this.currentMod);
      }
   }

   private void buildDisplays(List<Predicate<EmiRecipe>> filters) {
      Minecraft mc = Minecraft.getInstance();
      RecipeManager rm = mc.level != null ? mc.level.getRecipeManager() : null;
      Set<ResourceLocation> jeiCovered = CatalogPlugin.covered;
      Set<ResourceLocation> jeiRecipes = CatalogPlugin.coveredRecipes;
      Set<String> viewerPluginMods = CatalogPlugin.viewerPluginMods();
      Map<ResourceLocation, TeiCategory> builtIn = this.builtInCategories();
      Map<ResourceLocation, ResourceLocation> idMap = new HashMap<>();

      for (Entry<ResourceLocation, TeiCategory> e : builtIn.entrySet()) {
         idMap.put(e.getKey(), e.getValue().id());
      }

      Map<ResourceLocation, Boolean> jeiPrefixed = new HashMap<>();
      Map<EmiRecipeCategory, List<EmiRecipe>> byCat = new LinkedHashMap<>();
      Map<String, EmiInfoRecipe> infoByText = new LinkedHashMap<>();
      Map<String, WidgetPlugin.InfoMerge> infoMerges = new HashMap<>();
      int skippedDupes = 0;
      Map<String, int[]> stats = new TreeMap<>();

      for (EmiRecipe r : this.recipes) {
         int[] st = stats.computeIfAbsent(this.owner.getOrDefault(r, "?"), k -> new int[6]);
         st[0]++;

         EmiRecipeCategory cat;
         ResourceLocation rid;
         try {
            cat = r.getCategory();
            rid = r.getId();
         } catch (Throwable var24) {
            continue;
         }

         if (cat != null && cat.getId() != null && !SKIPPED_CATEGORIES.contains(cat.getId().toString()) && !filtered(r, filters)) {
            ResourceLocation teiCat = idMap.getOrDefault(cat.getId(), cat.getId());
            if (jeiCovered.contains(teiCat) || jeiPrefixed.computeIfAbsent(teiCat, c -> {
               ResourceLocation alt = ResourceLocation.tryBuild(c.getNamespace(), "jei/" + c.getPath());
               return alt != null && jeiCovered.contains(alt);
            })) {
               st[1]++;
               skippedDupes++;
            } else {
               if (rid != null) {
                  if (jeiRecipes.contains(rid)) {
                     st[2]++;
                     skippedDupes++;
                     continue;
                  }

                  if (rm != null) {
                     RecipeHolder<?> h = (RecipeHolder<?>)rm.byKey(rid).orElse(null);
                     ResourceLocation type = h == null ? null : BuiltInRegistries.RECIPE_TYPE.getKey(h.value().getType());
                     boolean teiShows = type != null
                        && VANILLA_TYPES.contains(type)
                        && (
                           !(h.value() instanceof CraftingRecipe cr)
                              || mc.level == null
                              || dev.lorp.tei.plugin.vanilla.VanillaPlugin.showsCrafting(cr, mc.level.registryAccess())
                        );
                     if (teiShows) {
                        st[3]++;
                        skippedDupes++;
                        continue;
                     }
                  }
               } else if (r.getClass() == EmiInfoRecipe.class) {
                  if (CatalogPlugin.infoTexts.contains(CatalogPlugin.infoKey(((EmiInfoRecipe)r).tei$text()))) {
                     st[4]++;
                     skippedDupes++;
                     continue;
                  }
               } else if (viewerPluginMods.contains(this.owner.getOrDefault(r, ""))) {
                  st[4]++;
                  skippedDupes++;
                  continue;
               }

               if (r.getClass() != EmiInfoRecipe.class) {
                  byCat.computeIfAbsent(cat, k -> new ArrayList<>()).add(r);
               } else {
                  EmiInfoRecipe info = (EmiInfoRecipe)r;
                  StringBuilder key = new StringBuilder();

                  for (Component c : info.tei$text()) {
                     key.append(c.getString()).append('|');
                  }

                  String k = key.toString();
                  EmiInfoRecipe first = infoByText.putIfAbsent(k, info);
                  if (first != null) {
                     infoMerges.computeIfAbsent(k, kk -> new WidgetPlugin.InfoMerge(first.tei$stacks())).addAll(info.tei$stacks());
                  }
               }
            }
         }
      }

      stats.forEach(
         (mod, s) -> TrulyEnoughItems.LOGGER
               .info(
                  "[TEI] EMI recipes from {}: {} registered, {} kept, skipped: {} JEI category, {} JEI recipe id, {} vanilla type, {} id-less+JEI mod",
                  new Object[]{mod, s[0], s[0] - s[1] - s[2] - s[3] - s[4], s[1], s[2], s[3], s[4]}
               )
      );
      for (Entry<String, WidgetPlugin.InfoMerge> e : infoMerges.entrySet()) {
         EmiInfoRecipe first = infoByText.get(e.getKey());
         infoByText.put(e.getKey(), new EmiInfoRecipe(e.getValue().stacks, first.tei$text(), first.getId()));
      }

      if (!infoByText.isEmpty() && VanillaEmiRecipeCategories.INFO != null) {
         byCat.computeIfAbsent(VanillaEmiRecipeCategories.INFO, k -> new ArrayList<>()).addAll(infoByText.values());
      }

      this.job = new WidgetPlugin.DisplayJob(byCat, builtIn, skippedDupes);
   }

   @Override
   public void releaseDisplays() {
      this.displays = List.of();
   }

   @Override
   public void clear() {
      this.job = null;
      this.regSteps = null;
      this.categories = List.of();
      this.displays = List.of();
      this.emiCategories.clear();
      this.workstations.clear();
      this.recipes.clear();
      this.owner.clear();
      this.removals.clear();
      this.deferred.clear();
      this.decorators.clear();
      this.addedStacks.clear();
      EmiRecipes.recipeIds = new IdentityHashMap<>();
      EmiRecipes.manager = new EmiRecipes.Manager(List.of(), Map.of(), List.of());
      EmiRecipes.categoryIds = Map.of();
      RecipeIndex.removalFilter = null;
      TeiAliases.clearSource("emi");
      CategoryWorkstations.set("emi", Map.of());
   }

   private static boolean filtered(EmiRecipe r, List<Predicate<EmiRecipe>> filters) {
      for (Predicate<EmiRecipe> p : filters) {
         try {
            if (p.test(r)) {
               return true;
            }
         } catch (Throwable var5) {
         }
      }

      return false;
   }

   private Map<ResourceLocation, TeiCategory> builtInCategories() {
      Map<ResourceLocation, TeiCategory> map = new HashMap<>();
      map.put(VanillaEmiRecipeCategories.CRAFTING.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.CRAFTING);
      map.put(VanillaEmiRecipeCategories.SMELTING.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.SMELTING);
      map.put(VanillaEmiRecipeCategories.BLASTING.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.BLASTING);
      map.put(VanillaEmiRecipeCategories.SMOKING.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.SMOKING);
      map.put(VanillaEmiRecipeCategories.CAMPFIRE_COOKING.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.CAMPFIRE);
      map.put(VanillaEmiRecipeCategories.STONECUTTING.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.STONECUTTING);
      map.put(VanillaEmiRecipeCategories.SMITHING.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.SMITHING);
      map.put(VanillaEmiRecipeCategories.FUEL.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.FUEL);
      map.put(VanillaEmiRecipeCategories.COMPOSTING.getId(), dev.lorp.tei.plugin.vanilla.VanillaPlugin.COMPOSTING);
      map.put(VanillaEmiRecipeCategories.BREWING.getId(), ExtraVanillaPlugin.BREWING);
      map.put(VanillaEmiRecipeCategories.ANVIL_REPAIRING.getId(), ExtraVanillaPlugin.ANVIL);
      map.put(VanillaEmiRecipeCategories.GRINDING.getId(), ExtraVanillaPlugin.GRINDSTONE);
      map.put(VanillaEmiRecipeCategories.WORLD_INTERACTION.getId(), ExtraVanillaPlugin.WORLD);
      map.put(VanillaEmiRecipeCategories.INFO.getId(), this.infoCategory());
      return map;
   }

   private TeiCategory infoCategory() {
      TeiCategory found = null;

      {
         ITeiPlugin p = ExternalViewerPlugin.catalog();
         if (p != null) {
            final List<TeiCategory> cats = new ArrayList<>();

            try {
               p.register(new TeiRegistry() {
                  @Override
                  public RecipeManager recipeManager() {
                     Minecraft mc = Minecraft.getInstance();
                     return mc.level != null ? mc.level.getRecipeManager() : null;
                  }

                  @Override
                  public RegistryAccess registryAccess() {
                     Minecraft mc = Minecraft.getInstance();
                     return mc.level != null ? mc.level.registryAccess() : null;
                  }

                  @Override
                  public void addCategory(TeiCategory category) {
                     cats.add(category);
                  }

                  @Override
                  public void addDisplay(TeiDisplay display) {
                  }
               });
            } catch (Throwable var7) {
            }

            for (TeiCategory c : cats) {
               if (c.id().equals(INFO_ID)) {
                  found = c;
               }
            }
         }
      }

      if (found != null) {
         this.infoCategory = found;
         return found;
      } else {
         if (this.infoCategory == null) {
            this.infoCategory = new TeiCategory(
               INFO_ID, Component.translatable("tei.category.tei.information"), new ItemStack(Items.BOOK), 160, 60, List.of(), 299
            );
         }

         ResourceLocation infoIcon = TrulyEnoughItems.id("textures/gui/widgets.png");
         CategoryIcons.register(INFO_ID, (g, x, y) -> g.blit(infoIcon, x, y, 48.0F, 72.0F, 16, 16, 256, 256));
         return this.infoCategory;
      }
   }

   private TeiCategory newCategory(EmiRecipeCategory ec, List<EmiRecipe> list, int order) {
      ResourceLocation id = ec.getId();
      int w = 0;
      int h = 0;

      for (EmiRecipe r : list) {
         try {
            w = Math.max(w, r.getDisplayWidth());
            h = Math.max(h, r.getDisplayHeight());
         } catch (Throwable var13) {
         }
      }

      if (w <= 0) {
         w = 150;
      }

      if (h <= 0) {
         h = 60;
      }

      List<ItemStack> ws = new ArrayList<>();

      for (EmiIngredient ing : this.workstations.getOrDefault(ec, List.of())) {
         try {
            for (EmiStack s : ing.getEmiStacks()) {
               ItemStack is = s.getItemStack();
               if (!is.isEmpty() && ws.stream().noneMatch(o -> dev.lorp.tei.core.StackIdentity.same(o, is))) {
                  ws.add(is.copyWithCount(1));
               }
            }
         } catch (Throwable var14) {
         }
      }

      ItemStack icon;
      label55: {
         icon = ItemStack.EMPTY;
         if (ec.icon instanceof EmiStack es && !es.getItemStack().isEmpty()) {
            icon = es.getItemStack().copyWithCount(1);
            break label55;
         }

         CategoryIcons.register(id, (g, x, y) -> ec.render(g, x, y, 0.0F));
      }

      if (icon.isEmpty()) {
         icon = ws.isEmpty() ? new ItemStack(Items.BOOK) : ws.getFirst();
      }

      return new TeiCategory(id, title(ec), icon, w, h, ws, order);
   }

   private static Component title(EmiRecipeCategory ec) {
      Component name;
      try {
         name = ec.getName();
      } catch (Throwable var8) {
         name = null;
      }

      if (name == null || name.getContents() instanceof TranslatableContents tc && !I18n.exists(tc.getKey())) {
         ResourceLocation id = ec.getId();
         StringBuilder sb = new StringBuilder();

         for (String w : id.getPath().replace('/', ' ').replace('_', ' ').split(" ")) {
            if (!w.isEmpty()) {
               if (!sb.isEmpty()) {
                  sb.append(' ');
               }

               sb.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
            }
         }

         return Component.literal(sb.toString());
      } else {
         return name;
      }
   }

   @Override
   public void register(TeiRegistry registry) {
      for (TeiCategory c : this.categories) {
         registry.addCategory(c);
      }

      registry.addDisplays(this.displays);
   }

   private static record Container(EmiPlugin plugin, String modId) {
   }

   private final class DisplayJob implements SlicedBridge.SliceJob {
      private final Iterator<Entry<EmiRecipeCategory, List<EmiRecipe>>> catIt;
      private final Map<ResourceLocation, TeiCategory> builtIn;
      private final int skippedDupes;
      private final List<EmiRecipe> all = new ArrayList<>();
      private final List<TeiCategory> outCats = new ArrayList<>();
      private final List<TeiDisplay> out = new ArrayList<>();
      private final Set<ResourceLocation> cov = new HashSet<>();
      private final Map<EmiRecipe, ResourceLocation> teiIds = new IdentityHashMap<>();
      private final Map<ResourceLocation, ResourceLocation> catIds = new HashMap<>();
      private final Set<String> shownMods = new HashSet<>();
      private final Map<CopyKey, ResourceLocation> seen = new HashMap<>();
      private int copies;
      private int order = 400;
      @Nullable
      private List<EmiRecipe> list;
      private ResourceLocation eid;
      private TeiCategory tc;
      private boolean own;
      private int index;
      private int built;

      DisplayJob(Map<EmiRecipeCategory, List<EmiRecipe>> byCat, Map<ResourceLocation, TeiCategory> builtIn, int skippedDupes) {
         this.catIt = byCat.entrySet().iterator();
         this.builtIn = builtIn;
         this.skippedDupes = skippedDupes;
         byCat.values().forEach(this.all::addAll);
      }

      @Override
      public boolean step(long deadlineNs) {
         long s = System.nanoTime();

         boolean var9;
         try {
            while (true) {
               long us = System.nanoTime();
               boolean end = this.unit();
               IndexTimings.unit("emi display unit", System.nanoTime() - us);
               if (end) {
                  break;
               }

               if (System.nanoTime() >= deadlineNs) {
                  return false;
               }
            }

            CatalogPlugin.timedUnit("emi finish", this::finish);
            var9 = true;
         } finally {
            IndexTimings.PREPARE_NS.merge("emi: build displays", System.nanoTime() - s, Long::sum);
         }

         return var9;
      }

      private boolean unit() {
         if (this.list == null) {
            if (!this.catIt.hasNext()) {
               return true;
            } else {
               Entry<EmiRecipeCategory, List<EmiRecipe>> e = this.catIt.next();
               EmiRecipeCategory ec = e.getKey();
               this.eid = ec.getId();
               this.tc = this.builtIn.get(this.eid);
               this.own = this.tc == null;
               if (this.own) {
                  this.tc = WidgetPlugin.this.newCategory(ec, e.getValue(), this.order++);
               }

               this.catIds.put(this.eid, this.tc.id());
               this.list = e.getValue();
               this.index = 0;
               this.built = 0;
               return false;
            }
         } else if (this.index < this.list.size()) {
            EmiRecipe r = this.list.get(this.index++);
            ResourceLocation rid = r.getId();
            ResourceLocation id = rid != null ? rid : TrulyEnoughItems.id("emi/" + this.eid.getNamespace() + "/" + this.eid.getPath() + "/" + this.index);

            try {
               WidgetDisplay d = new WidgetDisplay(r, this.tc, id, WidgetPlugin.this.decorators);
               CopyKey key = copyKey(r, d);
               ResourceLocation kept = key == null ? null : this.seen.putIfAbsent(key, id);
               if (kept != null) {
                  this.teiIds.put(r, kept);
                  this.copies++;
                  return false;
               }

               this.out.add(d);
               this.teiIds.put(r, id);
               this.shownMods.add(WidgetPlugin.this.owner.getOrDefault(r, ""));
               this.built++;
            } catch (Throwable var5) {
               if (this.built == 0) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] EMI category {} failed: {}", this.eid, var5.toString());
               }
            }

            return false;
         } else {
            if (this.built > 0) {
               if (!this.outCats.contains(this.tc)) {
                  this.outCats.add(this.tc);
               }

               if (this.own) {
                  this.cov.add(this.tc.id());
               }
            }

            this.list = null;
            return false;
         }
      }

      @Nullable
      private static CopyKey copyKey(EmiRecipe r, WidgetDisplay d) {
         net.minecraft.world.item.crafting.RecipeHolder<?> backing;
         try {
            backing = r.getBackingRecipe();
         } catch (Throwable t) {
            return null;
         }

         if (backing == null) {
            return null;
         }

         int h = backing.id().hashCode() * 31 + d.category().id().hashCode();
         for (dev.lorp.tei.api.TeiSlot slot : d.slots()) {
            h = ((h * 31 + slot.role().ordinal()) * 31 + slot.x()) * 31 + slot.y();
            for (ItemStack st : slot.stacks()) {
               h = ((h * 31 + System.identityHashCode(st.getItem())) * 31 + st.getCount()) * 31 + dev.lorp.tei.core.StackIdentity.hash(st);
            }
         }

         return new CopyKey(backing.id(), d.category().id(), d, h);
      }

      private static final class CopyKey {
         final ResourceLocation backing;
         final ResourceLocation category;
         final WidgetDisplay display;
         final int hash;

         CopyKey(ResourceLocation backing, ResourceLocation category, WidgetDisplay display, int hash) {
            this.backing = backing;
            this.category = category;
            this.display = display;
            this.hash = hash;
         }

         @Override
         public int hashCode() {
            return this.hash;
         }

         @Override
         public boolean equals(Object o) {
            if (this == o) {
               return true;
            } else if (o instanceof CopyKey k && k.hash == this.hash && k.backing.equals(this.backing) && k.category.equals(this.category)) {
               List<dev.lorp.tei.api.TeiSlot> a = this.display.slots();
               List<dev.lorp.tei.api.TeiSlot> b = k.display.slots();
               if (a.size() != b.size()) {
                  return false;
               } else {
                  for (int i = 0; i < a.size(); i++) {
                     dev.lorp.tei.api.TeiSlot sa = a.get(i);
                     dev.lorp.tei.api.TeiSlot sb = b.get(i);
                     if (sa.role() != sb.role() || sa.x() != sb.x() || sa.y() != sb.y()) {
                        return false;
                     }

                     List<ItemStack> la = sa.stacks();
                     List<ItemStack> lb = sb.stacks();
                     if (la.size() != lb.size()) {
                        return false;
                     }

                     for (int j = 0; j < la.size(); j++) {
                        ItemStack x = la.get(j);
                        ItemStack y = lb.get(j);
                        if (x.getItem() != y.getItem() || x.getCount() != y.getCount() || dev.lorp.tei.core.StackIdentity.hash(x) != dev.lorp.tei.core.StackIdentity.hash(y)) {
                           return false;
                        }
                     }
                  }

                  return true;
               }
            } else {
               return false;
            }
         }
      }

      private void finish() {
         Set<ResourceLocation> ids = new HashSet<>();

         for (TeiDisplay d : this.out) {
            if (d.id() != null) {
               ids.add(d.id());
            }
         }

         WidgetPlugin.covered = Set.copyOf(this.cov);
         WidgetPlugin.emiMods = Set.copyOf(this.shownMods);
         WidgetPlugin.coveredRecipes = Set.copyOf(ids);
         EmiRecipes.categoryIds = Map.copyOf(this.catIds);
         EmiRecipes.recipeIds = this.teiIds;
         Map<EmiRecipeCategory, List<EmiIngredient>> ws = new LinkedHashMap<>();
         WidgetPlugin.this.workstations.forEach((k, v) -> ws.put(k, List.copyOf(v)));
         EmiRecipes.manager = new EmiRecipes.Manager(new ArrayList<>(WidgetPlugin.this.emiCategories.values()), ws, this.all);
         WidgetPlugin.this.categories = List.copyOf(this.outCats);
         WidgetPlugin.this.displays = List.copyOf(this.out);
         // Every recipe EMI plugins registered, the ones skipped as shown elsewhere too (Create's 11,000 JEI-covered
         // recipes on Fallen Eden): only sorting them needed the list. The kept ones live on in their displays and in
         // EmiRecipes.manager; the next prepare registers all of them again.
         WidgetPlugin.this.recipes.clear();
         WidgetPlugin.this.recipes.trimToSize();
         WidgetPlugin.this.owner.clear();
         Map<ResourceLocation, List<ItemStack>> foreign = new LinkedHashMap<>();
         WidgetPlugin.this.workstations.forEach((ec, ings) -> {
            TeiCategory c = ec == null ? null : this.builtIn.get(ec.getId());
            if (c != null) {
               List<ItemStack> l = foreign.computeIfAbsent(c.id(), k -> new ArrayList<>());

               for (EmiIngredient ing : ings) {
                  try {
                     for (EmiStack s : ing.getEmiStacks()) {
                        ItemStack is = s.getItemStack();
                        if (!is.isEmpty()) {
                           l.add(is.copyWithCount(1));
                        }
                     }
                  } catch (Throwable var11) {
                  }
               }
            }
         });
         CategoryWorkstations.set("emi", foreign);
         TrulyEnoughItems.LOGGER
            .info(
               "[TEI] EMI plugins: {} categories, {} recipes ({} skipped as shown elsewhere, {} duplicate copies of one recipe)",
               new Object[]{this.outCats.size(), this.out.size(), this.skippedDupes, this.copies}
            );
      }
   }

   private static final class InfoMerge {
      final List<EmiIngredient> stacks;
      private final Map<WidgetPlugin.InfoMerge.Bucket, List<EmiIngredient>> buckets = new HashMap<>();

      InfoMerge(List<EmiIngredient> initial) {
         this.stacks = new ArrayList<>(initial);

         for (EmiIngredient s : initial) {
            this.buckets.computeIfAbsent(bucket(s), b -> new ArrayList<>()).add(s);
         }
      }

      void addAll(List<EmiIngredient> more) {
         for (EmiIngredient s : more) {
            List<EmiIngredient> same = this.buckets.computeIfAbsent(bucket(s), b -> new ArrayList<>());
            boolean found = false;

            for (EmiIngredient o : same) {
               if (EmiIngredient.areEqual(o, s)) {
                  found = true;
                  break;
               }
            }

            if (!found) {
               this.stacks.add(s);
               same.add(s);
            }
         }
      }

      private static WidgetPlugin.InfoMerge.Bucket bucket(EmiIngredient s) {
         List<EmiStack> es = s.getEmiStacks();
         return new WidgetPlugin.InfoMerge.Bucket(es.size(), es.isEmpty() ? null : es.get(0).getKey());
      }

      private static record Bucket(int size, @Nullable Object firstKey) {
      }
   }

   private final class InitRegistry implements EmiInitRegistry {
      @Override
      public <T extends EmiIngredient> void addIngredientSerializer(Class<T> clazz, EmiIngredientSerializer<T> serializer) {
         EmiIngredientSerializers.register(clazz, serializer);
      }

      @Override
      public void disableStack(EmiStack stack) {
         Predicate<EmiStack> p = s -> s.equals(stack);
         WidgetPlugin.this.disabled.add(p);
         if (stack != null) {
            WidgetPlugin.this.disabledExact.put(p, stack);
         }
      }

      @Override
      public void disableStacks(Predicate<EmiStack> predicate) {
         WidgetPlugin.this.disabled.add(predicate);
      }

      @Override
      public void addRegistryAdapter(EmiRegistryAdapter<?> adapter) {
         EmiTags.addAdapter(adapter);
      }
   }

   private final class Registry implements EmiRegistry {
      @Override
      public <T extends Screen> void addScreenBoundsProvider(Class<T> clazz, EmiScreenBoundsProvider<T> provider) {
         if (clazz != null && provider != null) {
            ExclusionAreas.addBounds("emi", clazz, s -> {
               Bounds b = provider.getBounds((T)s);
               return b == null ? null : new ExclusionAreas.Rect(b.x(), b.y(), b.width(), b.height());
            });
         }
      }

      @Override
      public void addGenericScreenBoundsProvider(EmiScreenBoundsProvider<Screen> provider) {
         if (provider != null) {
            ExclusionAreas.addBounds("emi", null, s -> {
               Bounds b = provider.getBounds(s);
               return b == null ? null : new ExclusionAreas.Rect(b.x(), b.y(), b.width(), b.height());
            });
         }
      }

      @Override
      public boolean isStackDisabled(EmiIngredient stack) {
         for (EmiStack s : stack.getEmiStacks()) {
            for (Predicate<EmiStack> p : WidgetPlugin.this.disabled) {
               try {
                  if (p.test(s)) {
                     return true;
                  }
               } catch (Throwable var7) {
               }
            }
         }

         return false;
      }

      @Override
      public RecipeManager getRecipeManager() {
         Minecraft mc = Minecraft.getInstance();
         return mc.level != null ? mc.level.getRecipeManager() : null;
      }

      @Override
      public void addCategory(EmiRecipeCategory category) {
         if (category != null && category.getId() != null) {
            WidgetPlugin.this.emiCategories.putIfAbsent(category.getId(), category);
         }
      }

      @Override
      public void addWorkstation(EmiRecipeCategory category, EmiIngredient workstation) {
         if (category != null && workstation != null) {
            WidgetPlugin.this.workstations.computeIfAbsent(category, k -> new ArrayList<>()).add(workstation);
         }
      }

      @Override
      public void addRecipe(EmiRecipe recipe) {
         WidgetPlugin.this.addRecipe(recipe);
      }

      @Override
      public void removeRecipes(Predicate<EmiRecipe> predicate) {
         WidgetPlugin.this.removals.add(predicate);
      }

      @Override
      public void addDeferredRecipes(Consumer<Consumer<EmiRecipe>> consumer) {
         WidgetPlugin.this.deferred.add(Map.entry(WidgetPlugin.this.currentMod, consumer));
      }

      @Override
      public void addEmiStack(EmiStack stack) {
         if (stack != null && !stack.isEmpty()) {
            WidgetPlugin.this.addedStacks.add(stack);
         }
      }

      @Override
      public void addEmiStackAfter(EmiStack stack, Predicate<EmiStack> predicate) {
         if (stack != null && !stack.isEmpty()) {
            WidgetPlugin.this.addedStacks.add(stack);
         }
      }

      @Override
      public void removeEmiStacks(Predicate<EmiStack> predicate) {
         if (predicate != null) {
            WidgetPlugin.this.removedFromIndex.add(predicate);
         }
      }

      @Override
      public <T extends EmiIngredient> void addIngredientSerializer(Class<T> clazz, EmiIngredientSerializer<T> serializer) {
         EmiIngredientSerializers.register(clazz, serializer);
      }

      @Override
      public <T extends Screen> void addExclusionArea(Class<T> clazz, EmiExclusionArea<T> area) {
         if (clazz != null && area != null) {
            ExclusionAreas.add(
               "emi", clazz, true, (s, out) -> area.addExclusionArea((T)s, b -> out.add(new ExclusionAreas.Rect(b.x(), b.y(), b.width(), b.height())))
            );
         }
      }

      @Override
      public void addGenericExclusionArea(EmiExclusionArea<Screen> area) {
         if (area != null) {
            ExclusionAreas.add(
               "emi", null, false, (s, out) -> area.addExclusionArea(s, b -> out.add(new ExclusionAreas.Rect(b.x(), b.y(), b.width(), b.height())))
            );
         }
      }

      @Override
      public <T extends Screen> void addDragDropHandler(Class<T> clazz, EmiDragDropHandler<T> handler) {
         if (clazz != null && handler != null) {
            WidgetPlugin.this.dragDrop.add(Map.entry(clazz, handler));
         }
      }

      @Override
      public void addGenericDragDropHandler(EmiDragDropHandler<Screen> handler) {
         if (handler != null) {
            WidgetPlugin.this.dragDrop.add(Map.entry(Screen.class, handler));
         }
      }

      @Override
      public <T extends Screen> void addStackProvider(Class<T> clazz, EmiStackProvider<T> provider) {
         if (clazz != null && provider != null) {
            WidgetPlugin.this.providers.add(Map.entry(clazz, provider));
         }
      }

      @Override
      public void addGenericStackProvider(EmiStackProvider<Screen> provider) {
         if (provider != null) {
            WidgetPlugin.this.providers.add(Map.entry(Screen.class, provider));
         }
      }

      @Override
      public void setDefaultComparison(Object key, Function<Comparison, Comparison> comparison) {
         if (key != null && comparison != null) {
            try {
               WidgetPlugin.this.comparisons.put(key, comparison.apply(WidgetPlugin.this.comparisons.getOrDefault(key, Comparison.DEFAULT_COMPARISON)));
               EmiComparisonDefaults.comparisons = Map.copyOf(WidgetPlugin.this.comparisons);
            } catch (Throwable var4) {
            }
         }
      }

      @Override
      public void addAlias(EmiIngredient stack, Component text) {
         if (stack != null && text != null) {
            String key = text.getContents() instanceof TranslatableContents tc ? tc.getKey() : text.getString();
            TeiAliases.add("emi", () -> stack.getEmiStacks().stream().map(EmiStack::getItemStack).filter(s -> !s.isEmpty()).toList(), List.of(key));
         }
      }

      @Override
      public <T extends AbstractContainerMenu> void addRecipeHandler(MenuType<T> type, EmiRecipeHandler<T> handler) {
         if (type != null && handler != null) {
            WidgetPlugin.this.handlers.computeIfAbsent(type, k -> new ArrayList<>()).add(handler);
         }
      }

      @Override
      public void addRecipeDecorator(EmiRecipeDecorator decorator) {
         if (decorator != null) {
            WidgetPlugin.this.decorators.add(decorator);
         }
      }
   }
}
