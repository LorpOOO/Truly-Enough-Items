package dev.lorp.tei.plugin.external;

import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.CategoryIcons;
import dev.lorp.tei.api.CategoryWorkstations;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.TeiAliases;
import dev.lorp.tei.client.TeiBenchmark;
import dev.lorp.tei.client.TooltipHandler;
import dev.lorp.tei.client.gui.DisplayRenderer;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.core.IndexTimings;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.BuiltinPlugins;
import dev.lorp.tei.platform.Platform;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.vanilla.VanillaPlugin;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Stream;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ITickTimer;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IIngredientConsumer;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawablesView;
import mezz.jei.api.gui.ingredient.IRecipeSlotRichTooltipCallback;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.IPlaceable;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.IDrawableWidget;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.gui.widgets.IScrollGridWidget;
import mezz.jei.api.gui.widgets.ITextWidget;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.helpers.IModIdHelper;
import mezz.jei.api.helpers.IPlatformFluidHelper;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.advanced.IRecipeManagerPlugin;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.IExtendableCraftingRecipeCategory;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IExtraIngredientRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IIngredientAliasRegistration;
import mezz.jei.api.registration.IModIngredientRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag.Default;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "resource", "BooleanMethodIsAlwaysInverted", "ConstantValue", "DataFlowIssue",
   "DeconstructionCanBeUsed", "deprecation", "IfCanBeSwitch", "IfStatementWithIdenticalBranches",
   "Java9CollectionFactory", "NullableProblems", "rawtypes", "removal",
   "SameReturnValue", "unchecked"
})
public final class CatalogPlugin extends SlicedBridge {
   private static List<IModPlugin> plugins;
   static final Map<net.minecraft.world.item.Item, java.util.function.Function<ItemStack, Object>> SUBTYPES = new java.util.concurrent.ConcurrentHashMap<>();

   static {
      dev.lorp.tei.core.RecipeIndex.subtypeKey = st -> {
         java.util.function.Function<ItemStack, Object> f = SUBTYPES.get(st.getItem());
         if (f == null) {
            return null;
         }

         try {
            return f.apply(st);
         } catch (Throwable t) {
            return null;
         }
      };
   }
   public static volatile Set<ResourceLocation> covered = Set.of();
   public static volatile Set<String> viewerPluginMods = Set.of();
   public static volatile Set<ResourceLocation> coveredRecipes = Set.of();
   static final Map<Object, IIngredientRenderer<?>> RENDERERS = new ConcurrentHashMap<>();
   static final Map<Object, IIngredientHelper<?>> HELPERS = new ConcurrentHashMap<>();
   private volatile List<TeiCategory> categories = List.of();
   private volatile List<TeiDisplay> displays = List.of();
   @Nullable
   private static volatile CatalogPlugin.Snapshot snapshot;
   static final Map<Object, List<Object>> modIngredients = new ConcurrentHashMap<>();
   private final List<ItemStack> extraStacks = new ArrayList<>();
   private volatile List<ItemStack> listCarriers = List.of();
   private static final Map<Object, ModIngredientStacks.Handler> MOD_HANDLERS = new ConcurrentHashMap<>();
   private final Map<ResourceLocation, IRecipeCategory<?>> cats = new LinkedHashMap<>();
   private final Map<ResourceLocation, RecipeType<?>> types = new LinkedHashMap<>();
   private final Map<ResourceLocation, List<Object>> recipes = new LinkedHashMap<>();
   private final Map<ResourceLocation, List<ItemStack>> catalysts = new LinkedHashMap<>();
   private final List<CatalogPlugin.Info> infos = new ArrayList<>();
   private final CatalogCraftingExtensions craftingExtensions = new CatalogCraftingExtensions();
   private final CatalogVanillaRecipes vanillaRecipes = new CatalogVanillaRecipes();
   private volatile List<TeiDisplay> vanillaDisplays = List.of();
   public static volatile Set<ResourceLocation> craftingExtensionRecipes = Set.of();
   public static volatile Set<String> infoTexts = Set.of();
   private static volatile Map<Object, ResourceLocation> recipeIdByValue = Map.of();
   private final List<IRecipeManagerPlugin> managerPlugins = new ArrayList<>();
   private final List<Entry<RecipeType<?>, ISimpleRecipeManagerPlugin<?>>> typedManagerPlugins = new ArrayList<>();
   private static final IFocusGroup EMPTY_FOCUS = CatalogProxy.of(IFocusGroup.class, Map.of("isEmpty", (p, a) -> true));

   public static Set<String> viewerPluginMods() {
      plugins();
      return viewerPluginMods;
   }

   @Nullable
   static CatalogPlugin.Snapshot snapshot() {
      return snapshot;
   }

   static List<IModPlugin> pluginList() {
      return plugins();
   }

   private static boolean listable(Object type) {
      return type != VanillaTypes.ITEM_STACK && type != Services.PLATFORM.jeiFluidType() && HELPERS.containsKey(type) && RENDERERS.containsKey(type);
   }

   private static boolean hiddenByTag(IIngredientHelper helper, Object ingredient) {
      try {
         return helper.isHiddenFromRecipeViewersByTags(ingredient);
      } catch (Throwable t) {
         return false;
      }
   }

   private void buildCarriers() {
      List<ItemStack> out = new ArrayList<>();

      for (Entry<Object, List<Object>> e : modIngredients.entrySet()) {
         if (listable(e.getKey())) {
            IIngredientHelper helper = HELPERS.get(e.getKey());

            for (Object ing : e.getValue()) {
               if (hiddenByTag(helper, ing)) {
                  continue;
               }

               Object shown = ing;

               try {
                  Object n = helper.normalizeIngredient(ing);
                  if (n != null) {
                     shown = n;
                  }
               } catch (Throwable ignored) {
               }

               ItemStack c = carrierOf(e.getKey(), shown, true);
               if (c != null) {
                  out.add(c);
               }
            }
         }
      }

      this.listCarriers = List.copyOf(out);
   }

   @Override
   public List<ItemStack> extraListStacks() {
      List<ItemStack> out = new ArrayList<>(this.extraStacks);
      out.addAll(this.listCarriers);
      return out;
   }

   @Nullable
   static ItemStack carrierOf(Object type, Object ingredient) {
      return carrierOf(type, ingredient, false);
   }

   @Nullable
   static ItemStack carrierOf(Object type, Object ingredient, boolean listEntry) {
      if (type != null && ingredient != null && listable(type)) {
         try {
            ModIngredientStacks.Handler handler = MOD_HANDLERS.computeIfAbsent(type, CatalogPlugin.CatalogIngredientHandler::new);
            String typeId = type instanceof IIngredientType<?> t ? t.getUid() : type.getClass().getName();
            return ModIngredientStacks.carrier(typeId, type, ingredient, handler, listEntry);
         } catch (Throwable var6) {
            return null;
         }
      } else {
         return null;
      }
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("catalog_bridge");
   }

   @Override
   public int priority() {
      return 500;
   }

   private static synchronized List<IModPlugin> plugins() {
      if (plugins != null) {
         return plugins;
      } else {
         List<IModPlugin> found = new ArrayList<>();
         Set<String> mods = new HashSet<>();
         Platform.PluginKind kind = Platform.PluginKind.JEI;

         for (Platform.PluginCandidate c : BuiltinPlugins.with(kind, Services.PLATFORM.plugins(kind))) {
            mods.add(c.modId());
            String cn = c.className();
            if (!cn.startsWith("dev.lorp.tei.compat.ae2.") || Services.PLATFORM.isModLoaded("ae2")) {
               try {
                  if (Class.forName(cn).getDeclaredConstructor().newInstance() instanceof IModPlugin p) {
                     found.add(p);
                  }
               } catch (Throwable var8) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] Could not load JEI plugin {}: {}", cn, var8.toString());
               }
            }
         }

         TrulyEnoughItems.LOGGER.info("[TEI] Found {} JEI plugin(s)", found.size());
         plugins = List.copyOf(found);
         viewerPluginMods = Set.copyOf(mods);
         return plugins;
      }
   }

   public static String infoKey(List<Component> text) {
      StringBuilder key = new StringBuilder();

      for (Component c : text) {
         key.append(c.getString()).append('|');
      }

      return key.toString();
   }

   @Override
   public void prepare(RegistryAccess access) {
      this.abortJob();
      List<IModPlugin> list = plugins();
      if (!list.isEmpty()) {
         clearIngredientState(false);
         CatalogRuntime.beginRegistration();
         boolean ok = false;

         try {
            this.regSteps = this.registerPlugins(list);
            ok = true;
         } finally {
            if (!ok) {
               CatalogRuntime.endRegistration();
            }
         }
      }
   }

   @Override
   protected void onStepsDone() {
      timedUnit("jei new DisplayJob", () -> this.job = new CatalogPlugin.DisplayJob());
   }

   @Override
   protected void release() {
      CatalogRuntime.endRegistration();
   }

   private void abortJob() {
      if (this.job != null || this.regSteps != null) {
         this.job = null;
         this.regSteps = null;
         CatalogRuntime.endRegistration();
      }
   }

   private static void clearIngredientState(boolean stacks) {
      RENDERERS.clear();
      HELPERS.clear();
      MOD_HANDLERS.clear();
      if (stacks) {
         ModIngredientStacks.clear();
      }
   }

   @Override
   public void releaseDisplays() {
      this.displays = List.of();
      snapshot = null;
   }

   @Override
   public void clear() {
      this.abortJob();
      clearIngredientState(true);
      this.categories = List.of();
      this.displays = List.of();
      this.listCarriers = List.of();
      snapshot = null;
      recipeIdByValue = Map.of();
      this.cats.clear();
      this.types.clear();
      this.recipes.clear();
      this.catalysts.clear();
      this.infos.clear();
      this.craftingExtensions.clear();
      this.vanillaRecipes.clear();
      this.extraStacks.clear();
      modIngredients.clear();
      this.managerPlugins.clear();
      this.typedManagerPlugins.clear();
      TeiAliases.clearSource("jei");
      CategoryWorkstations.set("jei", Map.of());
      CatalogHandlers.transfer = Map.of();
      CatalogHandlers.universal = List.of();
      CatalogHandlers.ghost = List.of();
      CatalogHandlers.containers = List.of();
      CatalogHandlers.global = List.of();
      CatalogHandlers.screens = List.of();
   }

   private ArrayDeque<Runnable> registerPlugins(List<IModPlugin> list) {
      ArrayDeque<Runnable> steps = new ArrayDeque<>();
      this.cats.clear();
      this.types.clear();
      this.recipes.clear();
      this.catalysts.clear();
      this.infos.clear();
      this.craftingExtensions.clear();
      this.vanillaRecipes.clear();
      this.managerPlugins.clear();
      this.typedManagerPlugins.clear();
      IJeiHelpers helpers = this.helpers();
      IIngredientManager ingredients = ingredientManager();
      SUBTYPES.clear();
      ISubtypeRegistration subtypes = CatalogProxy.of(ISubtypeRegistration.class, Map.of("getJeiHelpers", (px, a) -> helpers, "registerSubtypeInterpreter", (px, a) -> {
         if (a != null && a.length == 3 && a[1] instanceof net.minecraft.world.item.Item item) {
            Object interpreter = a[2];
            if (interpreter instanceof mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter<?> si) {
               SUBTYPES.put(item, st -> ((mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter<ItemStack>)si).getSubtypeData(st, mezz.jei.api.ingredients.subtypes.UidContext.Recipe));
            } else if (interpreter instanceof mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<?> li) {
               SUBTYPES.put(item, st -> ((mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<ItemStack>)li).apply(st, mezz.jei.api.ingredients.subtypes.UidContext.Recipe));
            }
         }

         return null;
      }));
      modIngredients.clear();
      this.extraStacks.clear();
      IModIngredientRegistration modIngredientReg = CatalogProxy.of(IModIngredientRegistration.class, Map.of("register", (px, a) -> {
         Object type = a[0];

         for (Object o : a) {
            if (o instanceof IIngredientRenderer<?> r) {
               RENDERERS.put(type, r);
            }

            if (o instanceof IIngredientHelper<?> hp) {
               HELPERS.put(type, hp);
            }
         }

         if (a.length > 1 && a[1] instanceof Collection<?> all) {
            modIngredients.computeIfAbsent(type, k -> new ArrayList<>()).addAll(all);
         }

         return null;
      }));
      IExtraIngredientRegistration extraReg = CatalogProxy.of(IExtraIngredientRegistration.class, Map.of("addExtraIngredients", (px, a) -> {
         if (a[0] == VanillaTypes.ITEM_STACK) {
            collectStacks(a[1], this.extraStacks);
         } else if (a[1] instanceof Collection<?> all) {
            modIngredients.computeIfAbsent(a[0], k -> new ArrayList<>()).addAll(all);
         }

         return null;
      }));
      IRecipeCategoryRegistration catReg = CatalogProxy.of(
         IRecipeCategoryRegistration.class, Map.of("getJeiHelpers", (px, a) -> helpers, "addRecipeCategories", (px, a) -> {
            for (Object o : (Object[])a[0]) {
               IRecipeCategory<?> c = (IRecipeCategory<?>)o;
               if (!c.getRecipeType().getUid().getNamespace().equals("ftbquests")) {
                  this.cats.put(c.getRecipeType().getUid(), c);
                  this.types.put(c.getRecipeType().getUid(), c.getRecipeType());
               }
            }

            return null;
         })
      );
      IExtendableCraftingRecipeCategory craftingReg = this.craftingExtensions.registration();
      mezz.jei.api.recipe.category.extensions.vanilla.smithing.IExtendableSmithingRecipeCategory smithingReg = this.vanillaRecipes.smithingRegistration();
      IVanillaCategoryExtensionRegistration vanilla = CatalogProxy.of(
         IVanillaCategoryExtensionRegistration.class, Map.of("getJeiHelpers", (px, a) -> helpers, "getCraftingCategory", (px, a) -> craftingReg, "getSmithingCategory", (px, a) -> smithingReg)
      );
      IRecipeRegistration recipeReg = CatalogProxy.of(
         IRecipeRegistration.class, Map.of("getJeiHelpers", (px, a) -> helpers, "getIngredientManager", (px, a) -> ingredients, "addRecipes", (px, a) -> {
            RecipeType<?> t = (RecipeType<?>)a[0];
            this.recipes.computeIfAbsent(t.getUid(), k -> new ArrayList<>()).addAll((List)a[1]);
            this.types.putIfAbsent(t.getUid(), t);
            return null;
         }, "addIngredientInfo", (px, a) -> {
            List<ItemStack> stacks = new ArrayList<>();
            collectStacks(a[0], stacks);
            List<Component> text = new ArrayList<>();

            for (Object o : (Object[])a[2]) {
               if (o instanceof Component c) {
                  text.add(c);
               }
            }

            if (!stacks.isEmpty() && !text.isEmpty()) {
               this.infos.add(new CatalogPlugin.Info(stacks, text));
            }

            return null;
         })
      );
      IRecipeCatalystRegistration catalystReg = CatalogProxy.of(
         IRecipeCatalystRegistration.class,
         Map.of(
            "getJeiHelpers",
            (px, a) -> helpers,
            "getIngredientManager",
            (px, a) -> ingredients,
            "addRecipeCatalysts",
            (px, a) -> this.addCatalysts(a),
            "addRecipeCatalyst",
            (px, a) -> this.addCatalysts(a)
         )
      );
      IAdvancedRegistration advanced = CatalogProxy.of(
         IAdvancedRegistration.class, Map.of("getJeiHelpers", (px, a) -> helpers, "addRecipeManagerPlugin", (px, a) -> {
            if (a[0] instanceof IRecipeManagerPlugin mp) {
               this.managerPlugins.add(mp);
            }

            return null;
         }, "addTypedRecipeManagerPlugin", (px, a) -> {
            if (a[0] instanceof RecipeType<?> t && a[1] instanceof ISimpleRecipeManagerPlugin<?> sp) {
               this.typedManagerPlugins.add(Map.entry(t, sp));
            }

            return null;
         })
      );

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerItemSubtypes", () -> p.registerItemSubtypes(subtypes)));
      }

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerIngredients", () -> p.registerIngredients(modIngredientReg)));
      }

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerExtraIngredients", () -> p.registerExtraIngredients(extraReg)));
      }

      steps.add(() -> timedUnit("jei buildCarriers", this::buildCarriers));

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerCategories", () -> p.registerCategories(catReg)));
      }

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerVanillaCategoryExtensions", () -> p.registerVanillaCategoryExtensions(vanilla)));
      }

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerRecipes", () -> p.registerRecipes(recipeReg)));
      }

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerRecipeCatalysts", () -> p.registerRecipeCatalysts(catalystReg)));
      }

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerAdvanced", () -> p.registerAdvanced(advanced)));
      }

      steps.add(() -> TeiAliases.clearSource("jei"));
      IIngredientAliasRegistration aliasReg = CatalogAliases.registration();

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerIngredientAliases", () -> p.registerIngredientAliases(aliasReg)));
      }

      CatalogHandlers.Collector handlers = new CatalogHandlers.Collector();
      IRecipeTransferRegistration transferReg = handlers.transferRegistration(helpers);
      IGuiHandlerRegistration guiReg = handlers.guiRegistration(helpers);

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerRecipeTransferHandlers", () -> p.registerRecipeTransferHandlers(transferReg)));
      }

      for (IModPlugin p : list) {
         steps.add(() -> run(p, "registerGuiHandlers", () -> p.registerGuiHandlers(guiReg)));
      }

      steps.add(() -> timedUnit("jei handlers publish", handlers::publish));
      return steps;
   }

   private static void run(IModPlugin p, String stage, Runnable r) {
      long s = System.nanoTime();

      try {
         r.run();
      } catch (Throwable var7) {
         TrulyEnoughItems.LOGGER.warn("[TEI] JEI plugin {} failed in {}: {}", safeUid(p), stage, var7.toString());
      }

      long d = System.nanoTime() - s;
      IndexTimings.PREPARE_NS.merge("jei stage: " + stage, d, Long::sum);
      IndexTimings.PREPARE_NS.merge("jei mod: " + safeUid(p), d, Long::sum);
      IndexTimings.unit("jei " + stage + " " + safeUid(p), d);
   }

   public static void timedUnit(String label, Runnable r) {
      long s = System.nanoTime();

      try {
         r.run();
      } finally {
         IndexTimings.unit(label, System.nanoTime() - s);
      }
   }

   private static String safeUid(IModPlugin p) {
      try {
         return String.valueOf(p.getPluginUid());
      } catch (Throwable var2) {
         return p.getClass().getName();
      }
   }

   private Object addCatalysts(Object[] a) {
      List<RecipeType<?>> targets = new ArrayList<>();
      List<ItemStack> stacks = new ArrayList<>();

      for (Object o : a) {
         if (o instanceof RecipeType<?> t) {
            targets.add(t);
         } else if (o instanceof RecipeType<?>[] arr) {
            targets.addAll(List.of(arr));
         } else if (o instanceof Consumer<?> c) {
            ((Consumer<IIngredientAcceptor<?>>)c).accept(CatalogLayout.acceptor(stacks));
         } else {
            collectStacks(o, stacks);
         }
      }

      for (RecipeType<?> t : targets) {
         this.catalysts.computeIfAbsent(t.getUid(), k -> new ArrayList<>()).addAll(stacks);
      }

      return null;
   }

   private static void collectStacks(Object o, List<ItemStack> out) {
      if (o instanceof ItemStack s) {
         if (!s.isEmpty()) {
            out.add(s.copyWithCount(1));
         }
      } else if (o instanceof ItemLike il) {
         out.add(new ItemStack(il));
      } else {
         TeiFluidStack b = CatalogFluids.asFluid(o);
         if (b != null) {
            ItemStack bx = b.isEmpty() ? ItemStack.EMPTY : FluidIngredients.stack(b.getFluid());
            if (!bx.isEmpty()) {
               out.add(bx);
            }
         } else if (o instanceof Object[] arr) {
            for (Object x : arr) {
               collectStacks(x, out);
            }
         } else if (o instanceof Collection) {
            for (Object x : (Collection)o) {
               collectStacks(x, out);
            }
         }
      }
   }

   private IJeiHelpers helpers() {
      IGuiHelper gui = guiHelper();
      IIngredientManager ingredients = ingredientManager();
      IModIdHelper modIds = CatalogProxy.of(
         IModIdHelper.class,
         Map.of(
            "getModNameForModId",
            (p, a) -> Services.PLATFORM.modName((String)a[0]).orElse((String)a[0]),
            "getFormattedModNameForModId",
            (p, a) -> "§9§o" + Services.PLATFORM.modName((String)a[0]).orElse((String)a[0]),
            "isDisplayingModNameEnabled",
            (p, a) -> false
         )
      );
      IPlatformFluidHelper<?> fluids = CatalogProxy.of(
         IPlatformFluidHelper.class,
         Map.of(
            "getFluidIngredientType",
            (p, a) -> Services.PLATFORM.jeiFluidType(),
            "create",
            (p, a) -> {
               long amount = Services.PLATFORM.fromJeiAmount(((Number)a[1]).longValue());
               return a.length > 2 && a[2] instanceof DataComponentPatch patch
                  ? Services.PLATFORM.toJeiFluid(new TeiFluidStack(holderOf(a[0]), amount, patch))
                  : Services.PLATFORM.toJeiFluid(new TeiFluidStack((Fluid)holderOf(a[0]).value(), amount));
            },
            "bucketVolume",
            (p, a) -> 1000L * Services.PLATFORM.jeiFluidUnit(),
            "getTemperature",
            (p, a) -> 300
         )
      );
      IFocusFactory focus = CatalogProxy.of(IFocusFactory.class, CatalogRuntime.focusFactoryHandlers());
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("getGuiHelper", (p, a) -> gui);
      h.put("getIngredientManager", (p, a) -> ingredients);
      h.put("getModIdHelper", (p, a) -> modIds);
      h.put("getPlatformFluidHelper", (p, a) -> fluids);
      h.put("getFocusFactory", (p, a) -> focus);
      h.put("getStackHelper", (p, a) -> CatalogStacks.STACK_HELPER);
      h.put("getRecipeType", (p, a) -> {
         RecipeType<?> t = this.types.get((ResourceLocation)a[0]);
         if (t != null && a.length > 1 && a[1] instanceof Class<?> cls && !cls.isAssignableFrom(t.getRecipeClass())) {
            t = null;
         }

         return Optional.ofNullable(t);
      });
      h.put("getAllRecipeTypes", (p, a) -> this.types.values().stream());
      h.put("getIngredientVisibility", (p, a) -> CatalogStacks.visibility());
      return CatalogProxy.of(IJeiHelpers.class, h);
   }

   private static Holder holderOf(Object fluid) {
      return (fluid instanceof Holder ? (Holder)fluid : ((Fluid)fluid).builtInRegistryHolder());
   }

   private static IIngredientManager ingredientManager() {
      return CatalogRuntime.ingredientManager();
   }

   private static IGuiHelper guiHelper() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("drawableBuilder", (p, a) -> new CatalogDrawables.Builder((ResourceLocation)a[0], (Integer)a[1], (Integer)a[2], (Integer)a[3], (Integer)a[4]));
      h.put("createDrawableSprite", (p, a) -> sprite(a));
      h.put("createScalableDrawableSprite", (p, a) -> sprite(a));
      h.put(
         "createAnimatedDrawable",
         (p, a) -> a[1] instanceof ITickTimer timer
               ? new CatalogDrawables.Animated((IDrawableStatic)a[0], timer, (IDrawableAnimated.StartDirection)a[2])
               : CatalogDrawables.animated((IDrawableStatic)a[0], (Integer)a[1], (IDrawableAnimated.StartDirection)a[2], (Boolean)a[3])
      );
      h.put("getSlotDrawable", (p, a) -> CatalogDrawables.widget(0, 0, 18, 18));
      h.put("getOutputSlot", (p, a) -> CatalogDrawables.widget(18, 0, 26, 26));
      h.put("getRecipeArrow", (p, a) -> CatalogDrawables.widget(44, 0, 24, 17));
      h.put("getRecipeArrowFilled", (p, a) -> CatalogDrawables.widget(44, 17, 24, 17));
      h.put(
         "createAnimatedRecipeArrow",
         (p, a) -> CatalogDrawables.animated(CatalogDrawables.widget(44, 17, 24, 17), (Integer)a[0], IDrawableAnimated.StartDirection.LEFT, false)
      );
      h.put("getRecipePlusSign", (p, a) -> CatalogDrawables.widget(82, 0, 13, 13));
      h.put("getRecipeFlameFilled", (p, a) -> CatalogDrawables.widget(68, 14, 14, 14));
      h.put("getRecipeFlameEmpty", (p, a) -> CatalogDrawables.widget(68, 0, 14, 14));
      h.put(
         "createAnimatedRecipeFlame",
         (p, a) -> CatalogDrawables.animated(CatalogDrawables.widget(68, 14, 14, 14), (Integer)a[0], IDrawableAnimated.StartDirection.TOP, true)
      );
      h.put("createBlankDrawable", (p, a) -> new CatalogDrawables.Blank((Integer)a[0], (Integer)a[1]));
      h.put("createDrawableIngredient", (p, a) -> {
         Object v = a[a.length - 1];
         if (v instanceof ITypedIngredient<?> t) {
            v = t.getIngredient();
         }

         if (v instanceof ItemStack s) {
            return new CatalogDrawables.Item(s);
         } else {
            TeiFluidStack patt0$temp = CatalogFluids.asFluid(v);
            if (patt0$temp != null) {
               return new CatalogDrawables.Item(FluidIngredients.stack(patt0$temp.getFluid()));
            } else {
               Object type = a.length > 1 ? a[0] : null;
               if (a[a.length - 1] instanceof ITypedIngredient<?> t) {
                  type = t.getType();
               }

               return new CatalogPlugin.IngredientDrawable(type, v);
            }
         }
      });
      h.put("createTickTimer", (p, a) -> new CatalogDrawables.Timer((Integer)a[0], (Integer)a[1], (Boolean)a[2]));
      h.put("getScrollBoxScrollbarExtraWidth", (p, a) -> 6);
      h.put("createCraftingGridHelper", (p, a) -> CatalogCraftingGrid.INSTANCE);
      return CatalogProxy.of(IGuiHelper.class, h);
   }

   private static Object sprite(Object[] a) {
      ResourceLocation id = null;
      int w = -1;
      int h = -1;

      for (Object o : a) {
         if (o instanceof ResourceLocation rl) {
            id = rl;
         }
      }

      if (a.length >= 3 && a[a.length - 1] instanceof Integer hh && a[a.length - 2] instanceof Integer ww) {
         w = ww;
         h = hh;
      }

      if (w < 0) {
         try {
            TextureAtlasSprite s = Minecraft.getInstance().getGuiSprites().getSprite(id);
            w = s.contents().width();
            h = s.contents().height();
         } catch (Throwable var9) {
            h = 16;
            w = 16;
         }
      }

      return new CatalogDrawables.Sprite(id, w, h);
   }

   private static TeiCategory teiCategory(ResourceLocation uid, IRecipeCategory<?> cat, List<ItemStack> ws, int order) {
      int w;
      int h;
      try {
         w = cat.getWidth();
         h = cat.getHeight();
      } catch (Throwable var14) {
         w = 150;
         h = 60;
      }

      ItemStack icon = iconOf(cat, ws);

      Component title;
      try {
         title = cat.getTitle();
      } catch (Throwable var13) {
         title = Component.literal(uid.toString());
      }

      TeiCategory tc = new TeiCategory(uid, title, icon, w, h, ws, order);

      try {
         IDrawable drawable = cat.getIcon();
         if (drawable != null && !(drawable instanceof CatalogDrawables.Item)) {
            int iw = drawable.getWidth();
            int ih = drawable.getHeight();
            CategoryIcons.register(uid, (g, x, y) -> drawable.draw(g, x + (16 - iw) / 2, y + (16 - ih) / 2));
         }
      } catch (Throwable ignored) {
      }

      return tc;
   }

   private static void fixDrainedOutputs(CatalogLayout layout) {
      for (CatalogLayout.Slot out : layout.slots) {
         if (out.role == RecipeIngredientRole.OUTPUT) {
            for (int i = 0; i < out.stacks.size(); i++) {
               ItemStack st = out.stacks.get(i);
               if (!st.isEmpty() && fedBack(layout, st)) {
                  ItemStack drained = dev.lorp.tei.platform.Services.PLATFORM.drainedContainer(st);
                  if (!drained.isEmpty() && !ItemStack.isSameItemSameComponents(drained, st)) {
                     drained.setCount(st.getCount());
                     out.stacks.set(i, dev.lorp.tei.core.StackPool.intern(drained));
                  }
               }
            }
         }
      }
   }

   private static boolean fedBack(CatalogLayout layout, ItemStack st) {
      for (CatalogLayout.Slot in : layout.slots) {
         if (in.role == RecipeIngredientRole.INPUT) {
            for (ItemStack o : in.stacks) {
               if (ItemStack.isSameItemSameComponents(o, st)) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static final Set<String> FAILED_EXTRAS = java.util.concurrent.ConcurrentHashMap.newKeySet();

   @Nullable
   static CatalogPlugin.CatalogDisplay buildDisplay(IRecipeCategory<Object> cat, Object recipe, TeiCategory tc, ResourceLocation uid, int index) {
      return buildDisplay(cat, recipe, tc, uid, index, null, ItemStack.EMPTY, false);
   }

   @Nullable
   private static CatalogPlugin.CatalogDisplay buildDisplay(
      IRecipeCategory<Object> cat, Object recipe, TeiCategory tc, ResourceLocation uid, int index, @Nullable ResourceLocation id, ItemStack looked, boolean uses
   ) {
      if (!cat.isHandled(recipe)) {
         return null;
      } else {
         boolean timed = TeiBenchmark.ENABLED;
         long t0 = timed ? System.nanoTime() : 0L;
         CatalogLayout layout = new CatalogLayout();
         IFocusGroup focus = looked.isEmpty()
            ? EMPTY_FOCUS
            : CatalogRuntime.focusGroup(
               List.of(
                  CatalogRuntime.focus(
                     uses ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT,
                     CatalogTransfer.typed(mezz.jei.api.constants.VanillaTypes.ITEM_STACK, looked)
                  )
               )
            );
         cat.setRecipe(layout.builder(), recipe, focus);
         if (!looked.isEmpty()) {
            layout.narrow(looked, uses);
         }

         if (uid.getNamespace().equals("create") && uid.getPath().equals("draining")) {
            fixDrainedOutputs(layout);
         }

         long t1 = timed ? System.nanoTime() : 0L;
         CatalogPlugin.CatalogDisplay d = new CatalogPlugin.CatalogDisplay(cat, recipe, tc, layout, id != null ? id : recipeId(cat, recipe, uid, index), tc.width(), tc.height());
         long t2 = timed ? System.nanoTime() : 0L;

         try {
            cat.createRecipeExtras(d.extrasBuilder(), recipe, focus);
         } catch (Throwable t) {
            if (FAILED_EXTRAS.add(cat.getClass().getName())) {
               TrulyEnoughItems.LOGGER.warn("[TEI] JEI category {} could not add its extra widgets (logged once)", uid, t);
            }
         }

         long t3 = timed ? System.nanoTime() : 0L;
         d.finish();
         if (timed) {
            long t4 = System.nanoTime();
            Map<String, Long> m = IndexTimings.PREPARE_NS;
            m.merge("jei build: setRecipe (mods)", t1 - t0, Long::sum);
            m.merge("jei build: new CatalogDisplay", t2 - t1, Long::sum);
            m.merge("jei build: createRecipeExtras", t3 - t2, Long::sum);
            m.merge("jei build: finish()", t4 - t3, Long::sum);
            m.merge("jei build cat: " + uid, t4 - t0, Long::sum);
         }

         return d;
      }
   }

   private List<Object> withManagerPluginRecipes(ResourceLocation uid, IRecipeCategory<Object> cat, List<Object> registered) {
      if (this.managerPlugins.isEmpty() && this.typedManagerPlugins.isEmpty()) {
         return registered;
      } else {
         List<Object> extra = new ArrayList<>();

         for (IRecipeManagerPlugin mp : this.managerPlugins) {
            try {
               List<Object> l = mp.getRecipes(cat);
               if (l != null) {
                  extra.addAll(l);
               }
            } catch (Throwable var11) {
               TrulyEnoughItems.LOGGER
                  .debug("[TEI] JEI recipe manager plugin {} failed for {}: {}", mp.getClass().getName(), uid, var11.toString());
            }
         }

         for (Entry<RecipeType<?>, ISimpleRecipeManagerPlugin<?>> e : this.typedManagerPlugins) {
            try {
               if (e.getKey().getUid().equals(uid)) {
                  List<?> l = e.getValue().getAllRecipes();
                  if (l != null) {
                     extra.addAll(l);
                  }
               }
            } catch (Throwable var10) {
               TrulyEnoughItems.LOGGER
                  .debug("[TEI] JEI typed recipe manager plugin {} failed for {}: {}", e.getValue().getClass().getName(), uid, var10.toString());
            }
         }

         if (extra.isEmpty()) {
            return registered;
         } else {
            Set<Object> same = Collections.newSetFromMap(new IdentityHashMap<>());
            Set<Object> equal = new HashSet<>();
            List<Object> merged = new ArrayList<>(registered.size() + extra.size());

            for (Object r : registered) {
               merged.add(r);
               same.add(r);
               addEqual(equal, r);
            }

            for (Object r : extra) {
               if (r != null && same.add(r) && addEqual(equal, r)) {
                  merged.add(r);
               }
            }

            if (merged.size() == registered.size()) {
               return registered;
            } else {
               this.recipes.put(uid, merged);
               return merged;
            }
         }
      }
   }

   private static boolean addEqual(Set<Object> set, Object r) {
      try {
         return set.add(r);
      } catch (Throwable var3) {
         return true;
      }
   }

   private static ItemStack iconOf(IRecipeCategory<?> cat, List<ItemStack> catalysts) {
      try {
         if (cat.getIcon() instanceof CatalogDrawables.Item item) {
            return item.stack.copyWithCount(1);
         }
      } catch (Throwable ignored) {
      }

      return catalysts.isEmpty() ? new ItemStack(Items.BOOK) : catalysts.getFirst();
   }

   private static ResourceLocation recipeId(IRecipeCategory<Object> cat, Object recipe, ResourceLocation uid, int index) {
      ResourceLocation base = baseRecipeId(cat, recipe, uid, index);
      if (recipe instanceof RecipeHolder<?> h && !uid.getNamespace().equals("minecraft") && base.equals(h.id())) {
         ResourceLocation type = BuiltInRegistries.RECIPE_TYPE.getKey(h.value().getType());
         if (type != null && type.getNamespace().equals("minecraft")) {
            return ResourceLocation.fromNamespaceAndPath(base.getNamespace(), base.getPath() + "/" + uid.getNamespace() + "/" + uid.getPath());
         }
      }

      return base;
   }

   private static ResourceLocation baseRecipeId(IRecipeCategory<Object> cat, Object recipe, ResourceLocation uid, int index) {
      try {
         ResourceLocation id = cat.getRegistryName(recipe);
         if (id != null) {
            return id;
         }
      } catch (Throwable ignored) {
      }

      if (recipe instanceof RecipeHolder<?> h) {
         return h.id();
      } else {
         ResourceLocation byValue = recipeIdByValue.get(recipe);
         return byValue != null ? byValue : TrulyEnoughItems.id("jei/" + uid.getNamespace() + "/" + uid.getPath() + "/" + index);
      }
   }

   public static void rebuildLiveViews() {
      WidgetDisplay.releaseLive();
   }

   public static void dropLiveViews() {
      CatalogPlugin.CatalogDisplay.dropViews();
      WidgetDisplay.dropLive();
   }

   @Nullable
   static CatalogTransfer.Source jeiSource(TeiDisplay d) {
      if (d instanceof CatalogPlugin.CatalogDisplay jd) {
         try {
            return new CatalogTransfer.Source(jd.recipe, jd.cat.getRecipeType().getUid(), jd.view());
         } catch (Throwable var3) {
            return null;
         }
      } else {
         return null;
      }
   }

   @Override
   public void register(TeiRegistry registry) {
      for (TeiCategory c : this.categories) {
         if (!dev.lorp.tei.api.TeiMenus.takesOver(c.id())) {
            registry.addCategory(c);
         }
      }

      registry.addDisplays(this.displays.stream().filter(d -> !dev.lorp.tei.api.TeiMenus.takesOver(d.category().id())).toList());
      registry.addDisplays(this.vanillaDisplays);
   }

   private final class DisplayJob implements SlicedBridge.SliceJob {
      private final List<TeiCategory> outCats = new ArrayList<>();
      private final List<TeiDisplay> out = new ArrayList<>();
      private final Set<ResourceLocation> cov = new HashSet<>();
      private final Map<ResourceLocation, TeiCategory> allCats = new LinkedHashMap<>();
      private final Map<Object, CatalogPlugin.CatalogDisplay> displayOf = new IdentityHashMap<>();
      @Nullable
      private final RecipeManager recipeManager;
      private final Iterator<Entry<ResourceLocation, IRecipeCategory<?>>> catIt;
      private int order = 300;
      @Nullable
      private IRecipeCategory<Object> cat;
      private ResourceLocation uid;
      private TeiCategory tc;
      private List<Object> list = List.of();
      private int index;
      private int built;
      @Nullable
      private List<RecipeHolder<CraftingRecipe>> extRecipes;
      private int extIndex;
      private final Set<ResourceLocation> extensionIds = new HashSet<>();

      DisplayJob() {
         Minecraft mc = Minecraft.getInstance();
         this.recipeManager = mc.level != null ? mc.level.getRecipeManager() : null;
         Map<Object, ResourceLocation> byValue = new IdentityHashMap<>();
         if (this.recipeManager != null) {
            try {
               for (RecipeHolder<?> h : this.recipeManager.getRecipes()) {
                  byValue.put(h.value(), h.id());
               }
            } catch (Throwable ignored) {
            }
         }

         CatalogPlugin.recipeIdByValue = byValue;
         this.catIt = new ArrayList<>(CatalogPlugin.this.cats.entrySet()).iterator();
      }

      @Override
      public boolean step(long deadlineNs) {
         long s = System.nanoTime();

         boolean var9;
         try {
            while (true) {
               long us = System.nanoTime();
               ResourceLocation before = this.uid;
               boolean end = this.unit();
               IndexTimings.unit("jei recipe in " + (this.cat != null ? this.uid : before), System.nanoTime() - us);
               if (end) {
                  break;
               }

               if (System.nanoTime() >= deadlineNs) {
                  return false;
               }
            }

            timedUnit("jei finish", this::finish);
            var9 = true;
         } finally {
            IndexTimings.PREPARE_NS.merge("jei: build displays", System.nanoTime() - s, Long::sum);
         }

         return var9;
      }

      private boolean unit() {
         if (this.cat == null) {
            if (this.catIt.hasNext()) {
               Entry<ResourceLocation, IRecipeCategory<?>> e = this.catIt.next();
               ResourceLocation id = e.getKey();
               if (id.toString().equals("modern_industrialization:multiblock_shapes")) {
                  return false;
               } else {
                  IRecipeCategory<Object> c = (IRecipeCategory<Object>)e.getValue();
                  List<Object> l = CatalogPlugin.this.withManagerPluginRecipes(id, c, CatalogPlugin.this.recipes.getOrDefault(id, List.of()));
                  List<ItemStack> ws = CatalogPlugin.this.catalysts.getOrDefault(id, List.of());
                  TeiCategory t = CatalogPlugin.teiCategory(id, c, ws, this.order++);
                  this.allCats.put(id, t);
                  if (l.isEmpty()) {
                     return false;
                  } else {
                     this.cat = c;
                     this.uid = id;
                     this.tc = t;
                     this.list = l;
                     this.index = 0;
                     this.built = 0;
                     return false;
                  }
               }
            } else if (CatalogPlugin.this.craftingExtensions.isEmpty()) {
               return true;
            } else if (this.extRecipes == null) {
               this.extRecipes = CatalogPlugin.this.craftingExtensions.recipes(this.recipeManager);
               return false;
            } else if (this.extIndex >= this.extRecipes.size()) {
               return true;
            } else {
               RecipeHolder<CraftingRecipe> holder = this.extRecipes.get(this.extIndex++);
               IRecipeCategory<Object> craftCat = (IRecipeCategory)CatalogPlugin.this.craftingExtensions;

               try {
                  CatalogPlugin.CatalogDisplay d = CatalogPlugin.buildDisplay(
                     craftCat, holder, VanillaPlugin.CRAFTING, CatalogPlugin.this.craftingExtensions.getRecipeType().getUid(), this.extIndex
                  );
                  if (d != null) {
                     this.out.add(d);
                     this.displayOf.putIfAbsent(holder, d);
                     this.extensionIds.add(holder.id());
                  }
               } catch (Throwable var7) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] JEI crafting extension failed on {}: {}", holder.id(), var7.toString());
               }

               return false;
            }
         } else if (this.index < this.list.size()) {
            Object recipe = this.list.get(this.index++);

            try {
               CatalogPlugin.CatalogDisplay d = CatalogPlugin.buildDisplay(this.cat, recipe, this.tc, this.uid, this.index);
               if (d != null) {
                  this.out.add(d);
                  this.displayOf.putIfAbsent(recipe, d);
                  this.built++;
               }
            } catch (Throwable var8) {
               if (this.built == 0 && this.index == 1) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] JEI category {} failed: {}", this.uid, var8.toString());
               }
            }

            return false;
         } else {
            if (this.built > 0) {
               this.outCats.add(this.tc);
               this.cov.add(this.uid);
            }

            this.cat = null;
            return false;
         }
      }

      private void finish() {
         CatalogPlugin.craftingExtensionRecipes = Set.copyOf(this.extensionIds);
         Map<ResourceLocation, List<ItemStack>> foreignCatalysts = new LinkedHashMap<>();
         CatalogPlugin.this.catalysts.forEach((k, v) -> {
            if (!CatalogPlugin.this.cats.containsKey(k)) {
               foreignCatalysts.put(k, v);
            }
         });
         CategoryWorkstations.set("jei", foreignCatalysts);
         Map<ResourceLocation, List<Object>> recipeCopy = new LinkedHashMap<>();
         CatalogPlugin.this.recipes.forEach((k, v) -> recipeCopy.put(k, Collections.unmodifiableList(new ArrayList<>(v))));
         Map<ResourceLocation, List<ItemStack>> catalystCopy = new LinkedHashMap<>();
         CatalogPlugin.this.catalysts.forEach((k, v) -> catalystCopy.put(k, Collections.unmodifiableList(new ArrayList<>(v))));
         CatalogPlugin.snapshot = new CatalogPlugin.Snapshot(
            new LinkedHashMap<>(CatalogPlugin.this.cats),
            new LinkedHashMap<>(CatalogPlugin.this.types),
            recipeCopy,
            catalystCopy,
            this.allCats,
            this.displayOf,
            CatalogPlugin.this.helpers()
         );
         if (!CatalogPlugin.this.infos.isEmpty()) {
            TeiCategory info = new TeiCategory(
               TrulyEnoughItems.id("information"), Component.translatable("tei.category.tei.information"), new ItemStack(Items.BOOK), 160, 60, List.of(), 299
            );
            this.outCats.add(info);
            ResourceLocation infoIcon = TrulyEnoughItems.id("textures/gui/widgets.png");
            CategoryIcons.register(info.id(), (g, x, y) -> g.blit(infoIcon, x, y, 48.0F, 72.0F, 16, 16, 256, 256));
            int i = 0;
            Map<String, CatalogPlugin.Info> merged = new LinkedHashMap<>();
            Map<String, List<ItemStack>> mergedStacks = new HashMap<>();
            Map<String, Set<ItemStack>> mergedSeen = new HashMap<>();

            for (CatalogPlugin.Info in : CatalogPlugin.this.infos) {
               String key = CatalogPlugin.infoKey(in.text());
               CatalogPlugin.Info first = merged.putIfAbsent(key, in);
               if (first != null) {
                  List<ItemStack> all = mergedStacks.get(key);
                  Set<ItemStack> seen = mergedSeen.get(key);
                  if (all == null) {
                     all = new ArrayList<>(first.stacks());
                     seen = new ObjectOpenCustomHashSet<>(ItemStackLinkedSet.TYPE_AND_TAG);
                     seen.addAll(first.stacks());
                     mergedStacks.put(key, all);
                     mergedSeen.put(key, seen);
                  }

                  for (ItemStack s : in.stacks()) {
                     if (seen.add(s)) {
                        all.add(s);
                     }
                  }
               }
            }

            for (Entry<String, List<ItemStack>> e : mergedStacks.entrySet()) {
               merged.put(e.getKey(), new CatalogPlugin.Info(e.getValue(), merged.get(e.getKey()).text()));
            }

            for (CatalogPlugin.Info in : merged.values()) {
               this.out.add(new CatalogPlugin.InfoDisplay(info, in, i++));
            }

            CatalogPlugin.infoTexts = Set.copyOf(merged.keySet());
         } else {
            CatalogPlugin.infoTexts = Set.of();
         }

         CatalogPlugin.covered = Set.copyOf(this.cov);
         Set<ResourceLocation> ids = new HashSet<>();

         for (TeiDisplay d : this.out) {
            if (d.id() != null) {
               ids.add(d.id());
            }
         }

         CatalogPlugin.this.vanillaDisplays = List.copyOf(
            CatalogPlugin.this.vanillaRecipes
               .displays(
                  this.recipeManager,
                  CatalogPlugin.this.cats.containsKey(RecipeTypes.GRINDSTONE.getUid())
                     ? List.of()
                     : CatalogPlugin.this.recipes.getOrDefault(RecipeTypes.GRINDSTONE.getUid(), List.of())
               )
         );
         CatalogPlugin.this.vanillaDisplays.forEach(d -> ids.add(d.id()));
         CatalogPlugin.coveredRecipes = Set.copyOf(ids);
         CatalogPlugin.this.categories = List.copyOf(this.outCats);
         CatalogPlugin.this.displays = List.copyOf(this.out);
         TrulyEnoughItems.LOGGER.info("[TEI] JEI plugins: {} categories, {} recipes", this.outCats.size(), this.out.size());
         if (Boolean.getBoolean("tei.debug")) {
            for (Entry<ResourceLocation, List<Object>> e : CatalogPlugin.this.recipes.entrySet()) {
               long distinct = e.getValue().stream().map(System::identityHashCode).distinct().count();
               TrulyEnoughItems.LOGGER
                  .info(
                     "[TEI-DEBUG] jei {} -> {} recipes ({} distinct), category={}",
                     e.getKey(), e.getValue().size(), distinct, CatalogPlugin.this.cats.containsKey(e.getKey())
                  );
            }
         }
      }
   }

   private record Info(List<ItemStack> stacks, List<Component> text) {
   }

   private static final class InfoDisplay implements TeiDisplay {
      private final TeiCategory category;
      private final ResourceLocation id;
      private final List<TeiSlot> slots;
      private final List<Component> text;
      private final int height;

      InfoDisplay(TeiCategory category, CatalogPlugin.Info info, int index) {
         this.category = category;
         this.id = TrulyEnoughItems.id("information/" + index);
         this.slots = List.of(TeiSlot.output(71, 0, info.stacks()));
         this.text = info.text();
         Font font = Minecraft.getInstance().font;
         int lines = 0;

         for (Component c : this.text) {
            lines += Math.max(1, font.split(c, 160).size());
         }

         this.height = 22 + lines * 10;
      }

      @Override
      public ResourceLocation id() {
         return this.id;
      }

      @Override
      public TeiCategory category() {
         return this.category;
      }

      @Override
      public List<TeiSlot> slots() {
         return this.slots;
      }

      @Override
      public int height() {
         return Math.min(this.height, 200);
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }

      @Override
      public void render(GuiGraphics g, Font font, int x, int y, int mx, int my, long tick) {
         int yy = y + 22;

         for (Component c : this.text) {
            for (FormattedCharSequence line : font.split(c, 160)) {
               g.drawString(font, line, x, yy, -12566464, false);
               yy += 10;
            }
         }
      }
   }

   private record IngredientDrawable(Object type, Object ingredient) implements IDrawable {
      @Override
      public int getWidth() {
         return 16;
      }

      @Override
      public int getHeight() {
         return 16;
      }

      @Override
      public void draw(GuiGraphics g, int x, int y) {
         IIngredientRenderer r = CatalogPlugin.RENDERERS.get(this.type);
         if (r != null) {
            g.pose().pushPose();
            g.pose().translate((float)x, (float)y, 0.0F);

            try {
               r.render(g, this.ingredient);
            } catch (Throwable ignored) {
            }

            g.pose().popPose();
         }
      }
   }

   private static final java.util.Map<String, int[]> AD_ASTRA_ART = java.util.Map.of(
      "AlloyingCategory", new int[]{-2, -4, 184, 117},
      "CompressingCategory", new int[]{-1, -4, 184, 111},
      "CryoFreezingCategory", new int[]{1, -4, 177, 103},
      "NasaWorkbenchCategory", new int[]{1, -4, 177, 147},
      "OxygenLoadingCategory", new int[]{2, -4, 177, 107},
      "RefiningCategory", new int[]{2, -4, 177, 107}
   );

   static int @org.jetbrains.annotations.Nullable [] artBounds(Object cat) {
      Class<?> c = cat.getClass();
      if (!c.getName().startsWith("earth.terrarium.adastra.")) {
         return null;
      }

      int[] a = AD_ASTRA_ART.get(c.getSimpleName());
      return a == null ? null : new int[]{a[0] - 3, a[1] - 3, a[2] + 6, a[3] + 6};
   }

   static final class CatalogDisplay implements TeiDisplay {
      private final IRecipeCategory<Object> cat;
      private final Object recipe;
      private final TeiCategory category;
      private CatalogLayout layout;
      private final ResourceLocation id;
      private final int width;
      private final int height;
      private static final int LIVE_VIEWS_LIMIT = 256;
      private static final int STICKS_OUT = 4;
      private static final int STEP_MARGIN = 7;
      private static final LinkedHashMap<CatalogPlugin.CatalogDisplay, Boolean> LIVE_VIEWS = new LinkedHashMap<>(64, 0.75F, true);
      private List<TeiSlot> all;
      private static mezz.jei.common.input.interaction.IInputInteraction held;
      private static ScreenRectangle heldArea;
      private List<TeiSlot> visible = Collections.emptyList();
      private List<Object[]> extras = Collections.emptyList();
      private volatile IRecipeSlotsView view;
      private boolean failed;
      private List<CatalogPlugin.CatalogDisplay.Grid> grids = Collections.emptyList();
      private List<IRecipeWidget> widgets = Collections.emptyList();
      private List<IJeiGuiEventListener> listeners = Collections.emptyList();
      private List<IJeiInputHandler> inputHandlers = Collections.emptyList();
      private long widgetTick = Long.MIN_VALUE;
      private long shownCycle = Long.MIN_VALUE;
      private static final CatalogLayout.Slot[] NO_SLOTS = new CatalogLayout.Slot[0];
      private CatalogLayout.Slot[] visibleSlots = NO_SLOTS;
      private Map<TeiSlot, CatalogLayout.Slot> gridSlotByTei = Collections.emptyMap();
      private List<TeiSlot> renderCache;
      private int[] renderKey;
      private Map<Object, CatalogLayout.Slot> slotOf = Collections.emptyMap();
      private List<CatalogPlugin.CatalogDisplay.TooltipArea> tooltipAreas = Collections.emptyList();
      private int lastMx = -10000;
      private int lastMy = -10000;

      CatalogDisplay(IRecipeCategory<Object> cat, Object recipe, TeiCategory category, CatalogLayout layout, ResourceLocation id, int width, int height) {
         this.cat = cat;
         this.recipe = recipe;
         this.category = category;
         this.layout = layout;
         this.id = id;
         this.width = width;
         this.height = height;

         List<TeiSlot> slots = new ArrayList<>(layout.slots.size());

         for (CatalogLayout.Slot s : layout.slots) {
            slots.add(teiSlot(s, s.x - 1, s.y - 1, s.standardBackground));
         }

         this.all = slots;
      }

      private static <T> List<T> grow(List<T> l) {
         return l instanceof ArrayList ? l : new ArrayList<>(l);
      }

      private static <K, V> Map<K, V> grow(Map<K, V> m) {
         return m instanceof IdentityHashMap ? m : new IdentityHashMap<>(m);
      }

      private static <T> List<T> trim(List<T> l) {
         if (l.isEmpty()) {
            return Collections.emptyList();
         } else {
            if (l instanceof ArrayList<T> a) {
               a.trimToSize();
            }

            return l;
         }
      }

      IRecipeSlotsView view() {
         IRecipeSlotsView v = this.view;
         CatalogPlugin.CatalogDisplay evict = null;
         synchronized (LIVE_VIEWS) {
            if (v == null) {
               v = this.view;
               if (v == null) {
                  v = this.slotsView();
                  this.view = v;
               }
            }

            LIVE_VIEWS.put(this, Boolean.TRUE);
            if (LIVE_VIEWS.size() > LIVE_VIEWS_LIMIT) {
               Iterator<CatalogPlugin.CatalogDisplay> it = LIVE_VIEWS.keySet().iterator();
               evict = it.next();
               it.remove();
            }
         }

         if (evict != null && evict != this) {
            evict.view = null;
         }

         return v;
      }

      static void dropViews() {
         synchronized (LIVE_VIEWS) {
            for (CatalogPlugin.CatalogDisplay d : LIVE_VIEWS.keySet()) {
               d.view = null;
            }

            LIVE_VIEWS.clear();
         }
      }

      private boolean showsVariant(ItemStack stack, boolean uses, boolean amongOthers) {
         for (TeiSlot s : this.all) {
            if (uses != (s.role() == TeiSlot.Role.OUTPUT)) {
               boolean match = false;
               boolean other = false;
               for (ItemStack st : s.stacks()) {
                  if (st.getItem() == stack.getItem()) {
                     if (dev.lorp.tei.core.RecipeIndex.sameVariant(stack, st)) {
                        match = true;
                     } else {
                        other = true;
                     }
                  }
               }

               if (match && (other || !amongOthers)) {
                  return true;
               }
            }
         }

         return false;
      }

      @Override
      public TeiDisplay forLookup(ItemStack stack, boolean uses) {
         if (stack.isEmpty() || !this.showsVariant(stack, uses, true)) {
            return this;
         }

         try {
            CatalogPlugin.CatalogDisplay d = buildDisplay(
               this.cat, this.recipe, this.category, this.cat.getRecipeType().getUid(), 0, this.id, stack.copyWithCount(1), uses
            );
            return d != null && d.showsVariant(stack, uses, false) ? d : this;
         } catch (Throwable e) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Could not narrow recipe {} to {}", this.id, stack, e);
            return this;
         }
      }

      @Override
      public net.minecraft.world.item.crafting.RecipeHolder<?> backingRecipe() {
         return this.recipe instanceof net.minecraft.world.item.crafting.RecipeHolder<?> h ? h : null;
      }

      boolean hasIngredient(Object ingredient, RecipeIngredientRole role) {
         for (CatalogLayout.Slot s : this.layout.slots) {
            if (s.role == role) {
               if (ingredient instanceof ItemStack st) {
                  for (ItemStack o : s.stacks) {
                     if (ItemStack.isSameItem(o, st)) {
                        return true;
                     }
                  }
               } else {
                  TeiFluidStack fs = CatalogFluids.asFluid(ingredient);
                  if (fs != null) {
                     for (TeiFluidStack ox : s.fluids) {
                        if (TeiFluidStack.isSameFluid(ox, fs)) {
                           return true;
                        }
                     }
                  } else {
                     for (Object[] oxx : s.others) {
                        if (ingredient.equals(oxx[1])) {
                           return true;
                        }

                        if (CatalogPlugin.HELPERS.get(oxx[0]) instanceof IIngredientHelper h) {
                           try {
                              if (h.getIngredientType().getIngredientClass().isInstance(ingredient)
                                 && Objects.equals(h.getUid(oxx[1], UidContext.Recipe), h.getUid(ingredient, UidContext.Recipe))) {
                                 return true;
                              }
                           } catch (Throwable ignored) {
                           }
                        }
                     }
                  }
               }
            }
         }

         return false;
      }

      private static TeiSlot teiSlot(CatalogLayout.Slot s, int x, int y, boolean back) {
         return teiSlot(s, x, y, back, false);
      }

      static List<ItemStack> carriers(CatalogLayout.Slot s) {
         List<ItemStack> c = s.carriers;
         if (c != null) {
            return c;
         } else {
            List<ItemStack> out = new ArrayList<>();

            for (Object[] o : s.others) {
               ItemStack st = CatalogPlugin.carrierOf(o[0], o[1]);
               if (st != null) {
                  out.add(st);
               }
            }

            c = out.isEmpty() ? List.of() : List.copyOf(out);
            s.carriers = c;
            return c;
         }
      }

      private static TeiSlot teiSlot(CatalogLayout.Slot s, int x, int y, boolean back, boolean forDrawing) {
         TeiSlot.Role role = switch (s.role) {
            case INPUT -> TeiSlot.Role.INPUT;
            case OUTPUT -> TeiSlot.Role.OUTPUT;
            default -> TeiSlot.Role.CATALYST;
         };
         List<ItemStack> base = s.stacks.isEmpty() && !s.others.isEmpty() ? carriers(s) : s.stacks;
         boolean modDrawn = s.stacks.isEmpty() && !s.others.isEmpty() && base.isEmpty();
         List<ItemStack> stacks = !forDrawing || s.customRenderer == null && s.fluids.isEmpty() && !modDrawn ? base : List.of();
         if (s.invisible) {
            x = TeiSlot.HIDDEN;
            y = TeiSlot.HIDDEN;
         }

         return new TeiSlot(x, y, stacks, role, false, 0, s.fluidNote, back);
      }

      @Nullable
      private CatalogLayout.Slot visibleSlot(TeiSlot slot) {
         for (int i = 0; i < this.visibleSlots.length; i++) {
            if (this.visible.get(i) == slot) {
               return this.visibleSlots[i];
            }
         }

         return null;
      }

      void finish() {
         Set<CatalogLayout.Slot> inGrid = Collections.newSetFromMap(new IdentityHashMap<>());

         for (CatalogPlugin.CatalogDisplay.Grid g : this.grids) {
            inGrid.addAll(g.slots);
         }

         List<CatalogLayout.Slot> drawn = new ArrayList<>(this.layout.slots.size());

         for (int i = 0; i < this.layout.slots.size(); i++) {
            CatalogLayout.Slot s = this.layout.slots.get(i);
            if (!s.invisible && !inGrid.contains(s) && s.customRenderer == null && !s.fluidRenderer) {
               TeiSlot t = teiSlot(s, s.x - 1, s.y - 1, s.standardBackground && !s.widgetOwned, true);
               boolean plainTooltip = s.tooltipCallbacks.isEmpty() && modSlotLine(this.recipe, s.name) == null;
               TeiSlot searched = plainTooltip && i < this.all.size() ? this.all.get(i) : null;
               (this.visible = grow(this.visible)).add(t.equals(searched) ? searched : t);
               drawn.add(s);
            }

            if (i < this.all.size()) {
               s.share(this.all.get(i).stacks());
            }

            trim(s.fluids);
            trim(s.others);
         }

         this.visibleSlots = drawn.isEmpty() ? NO_SLOTS : drawn.toArray(NO_SLOTS);
         this.visible = trim(this.visible);
         this.extras = trim(this.extras);
         this.grids = trim(this.grids);
         this.widgets = trim(this.widgets);
         this.listeners = trim(this.listeners);
         this.inputHandlers = trim(this.inputHandlers);
         this.tooltipAreas = trim(this.tooltipAreas);
         trim(this.layout.slots);
      }

      private void drawWidgets(GuiGraphics g, double rx, double ry) {
         if (!this.widgets.isEmpty() || !this.listeners.isEmpty() || !this.inputHandlers.isEmpty()) {
            ClientLevel level = Minecraft.getInstance().level;
            long now = level != null ? level.getGameTime() : System.currentTimeMillis() / 50L;
            boolean tick = now != this.widgetTick;
            this.widgetTick = now;
            long cycle = dev.lorp.tei.client.CycleClock.seconds();
            if (cycle != this.shownCycle) {
               this.shownCycle = cycle;
               List<IRecipeSlotDrawable> drawables = new ArrayList<>(this.layout.slots.size());

               for (CatalogLayout.Slot s : this.layout.slots) {
                  drawables.add((IRecipeSlotDrawable)this.slotDrawable(s));
               }

               try {
                  this.cat.onDisplayedIngredientsUpdate(this.recipe, drawables, CatalogPlugin.EMPTY_FOCUS);
               } catch (Throwable var20) {
                  TrulyEnoughItems.LOGGER.debug("[TEI] {} onDisplayedIngredientsUpdate failed: {}", this.category.id(), var20.toString());
               }
            }

            for (IRecipeWidget w : this.widgets) {
               if (tick) {
                  w.tick();
               }

               ScreenPosition pos = w.getPosition();
               g.pose().pushPose();
               g.pose().translate((float)pos.x(), (float)pos.y(), 0.0F);
               int saved = DisplayRenderer.poseScissor;
               DisplayRenderer.poseScissor = 0;

               try {
                  w.drawWidget(g, rx - (double)pos.x(), ry - (double)pos.y());
               } finally {
                  DisplayRenderer.poseScissor = saved;
               }

               g.pose().popPose();
            }

            for (IJeiGuiEventListener l : this.listeners) {
               if (inside(l.getArea(), rx, ry)) {
                  l.mouseMoved(rx - l.getArea().left(), ry - l.getArea().top());
               }
            }

            for (IJeiInputHandler h : this.inputHandlers) {
               if (inside(h.getArea(), rx, ry)) {
                  h.handleMouseMoved(rx - h.getArea().left(), ry - h.getArea().top());
               }
            }
         }
      }

      private static boolean inside(@Nullable ScreenRectangle r, double x, double y) {
         return r != null && x >= (double)r.left() && x < (double)r.right() && y >= (double)r.top() && y < (double)r.bottom();
      }

      private boolean overIngredient(double rx, double ry) {
         if (this.widgetSlotAt(rx, ry) != null) {
            return true;
         }

         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.invisible && !s.widgetOwned && !(s.stacks.isEmpty() && s.fluids.isEmpty() && s.others.isEmpty())
               && rx >= s.x && rx < s.x + this.slotW(s) && ry >= s.y && ry < s.y + this.slotH(s)) {
               return true;
            }
         }

         return false;
      }

      @Override
      public boolean mouseClicked(double rx, double ry, int button) {
         if (this.overIngredient(rx, ry)) {
            return false;
         }

         held = null;

         try {
            if (this.beginHeld(rx, ry, button)) {
               return true;
            }

            for (IJeiGuiEventListener l : this.listeners) {
               if (inside(l.getArea(), rx, ry) && l.mouseClicked(rx - l.getArea().left(), ry - l.getArea().top(), button)) {
                  return true;
               }
            }

            if (!this.inputHandlers.isEmpty()) {
               Key key = Type.MOUSE.getOrCreate(button);
               IJeiUserInput input = CatalogProxy.of(
                  IJeiUserInput.class,
                  Map.of(
                     "getKey",
                     (p, a) -> key,
                     "getMouseX",
                     (p, a) -> rx,
                     "getMouseY",
                     (p, a) -> ry,
                     "getModifiers",
                     (p, a) -> 0,
                     "isSimulate",
                     (p, a) -> false,
                     "is",
                     (p, a) -> false,
                     "isMouse",
                     (p, a) -> true
                  )
               );

               for (IJeiInputHandler h : this.inputHandlers) {
                  if (!(h instanceof mezz.jei.common.input.IInputTarget)
                     && inside(h.getArea(), rx, ry)
                     && h.handleInput(rx - h.getArea().left(), ry - h.getArea().top(), input)) {
                     return true;
                  }
               }
            }

            int page = CreateAssemblyPages.page(this.recipe);
            if (this.cat.handleInput(this.recipe, rx, ry, Type.MOUSE.getOrCreate(button))) {
               this.pageChanged(page);
               return true;
            }
         } catch (Throwable var10) {
            TrulyEnoughItems.LOGGER.debug("[TEI] JEI widget input failed in {}: {}", this.category.id(), var10.toString());
         }

         return false;
      }

      private boolean beginHeld(double rx, double ry, int button) {
         for (IRecipeWidget w : this.widgets) {
            if (w instanceof mezz.jei.common.input.IInputTarget target && w instanceof IJeiInputHandler h && inside(h.getArea(), rx, ry)) {
               ScreenRectangle area = h.getArea();
               java.util.Optional<mezz.jei.common.input.interaction.IInputInteraction> begun = target.beginInput(
                  Minecraft.getInstance().screen,
                  input(button, rx - area.left(), ry - area.top(), mezz.jei.common.input.InputPhase.PRESS),
                  CatalogProxy.of(mezz.jei.common.input.IInternalKeyMappings.class, Map.of())
               );
               if (begun.isPresent()) {
                  held = begun.get();
                  heldArea = area;
                  return true;
               }
            }
         }

         return false;
      }

      private static mezz.jei.common.input.UserInput input(int button, double x, double y, mezz.jei.common.input.InputPhase phase) {
         return new mezz.jei.common.input.UserInput(Type.MOUSE.getOrCreate(button), x, y, 0, phase);
      }

      private void pageChanged(int before) {
         if (before >= 0 && CreateAssemblyPages.page(this.recipe) != before) {
            CatalogPlugin.CatalogDisplay d = buildDisplay(
               this.cat, this.recipe, this.category, this.cat.getRecipeType().getUid(), 0, this.id, ItemStack.EMPTY, false
            );
            if (d != null) {
               this.layout = d.layout;
               this.all = d.all;
               this.visible = d.visible;
               this.visibleSlots = d.visibleSlots;
               this.gridSlotByTei = d.gridSlotByTei;
               this.slotOf = d.slotOf;
               this.extras = d.extras;
               this.grids = d.grids;
               this.widgets = d.widgets;
               this.listeners = d.listeners;
               this.inputHandlers = d.inputHandlers;
               this.tooltipAreas = d.tooltipAreas;
               this.renderCache = null;
               this.renderKey = null;
               this.view = null;
               this.shownCycle = Long.MIN_VALUE;
            }
         }
      }

      @Override
      public void mouseDragged(double rx, double ry, int button, double dx, double dy) {
         if (held != null) {
            try {
               held.drag(rx - heldArea.left(), ry - heldArea.top(), Type.MOUSE.getOrCreate(button), dx, dy);
            } catch (Throwable t) {
               held = null;
            }

            return;
         }

         try {
            for (IJeiGuiEventListener l : this.listeners) {
               if (inside(l.getArea(), rx, ry) && l.mouseDragged(rx - l.getArea().left(), ry - l.getArea().top(), button, dx, dy)) {
                  return;
               }
            }

            Key key = Type.MOUSE.getOrCreate(button);

            for (IJeiInputHandler h : this.inputHandlers) {
               if (inside(h.getArea(), rx, ry) && h.handleMouseDragged(rx - h.getArea().left(), ry - h.getArea().top(), key, dx, dy)) {
                  return;
               }
            }
         } catch (Throwable ignored) {
         }
      }

      @Override
      public void mouseReleased(double rx, double ry, int button) {
         if (held != null) {
            mezz.jei.common.input.interaction.IInputInteraction done = held;
            held = null;
            if (rx >= 0.0 && ry >= 0.0 && rx < this.width && ry < this.height) {
               done.complete(input(button, rx - heldArea.left(), ry - heldArea.top(), mezz.jei.common.input.InputPhase.RELEASE));
            } else {
               done.cancel();
            }

            return;
         }

         for (IJeiGuiEventListener l : this.listeners) {
            if (inside(l.getArea(), rx, ry) && l.mouseReleased(rx - l.getArea().left(), ry - l.getArea().top(), button)) {
               return;
            }
         }
      }

      @Override
      public boolean mouseScrolled(double rx, double ry, double delta) {
         int page = CreateAssemblyPages.page(this.recipe);
         if (page >= 0) {
            CreateAssemblyPages.scroll(this.recipe, delta);
            this.pageChanged(page);
            return true;
         }

         try {
            for (IJeiGuiEventListener l : this.listeners) {
               if (inside(l.getArea(), rx, ry) && l.mouseScrolled(rx - l.getArea().left(), ry - l.getArea().top(), 0.0, delta)) {
                  return true;
               }
            }

            for (IJeiInputHandler h : this.inputHandlers) {
               if (inside(h.getArea(), rx, ry) && h.handleMouseScrolled(rx - h.getArea().left(), ry - h.getArea().top(), 0.0, delta)) {
                  return true;
               }
            }
         } catch (Throwable ignored) {
         }

         for (CatalogPlugin.CatalogDisplay.Grid g : this.grids) {
            if (rx >= (double)g.x && rx < (double)(g.x + g.width()) && ry >= (double)g.y && ry < (double)(g.y + g.height()) && g.totalRows() > g.rows) {
               g.scroll = Mth.clamp(g.scroll - (int)Math.signum(delta), 0, g.totalRows() - g.rows);
               return true;
            }
         }

         return false;
      }

      IRecipeExtrasBuilder extrasBuilder() {
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("addDrawable", (p, a) -> {
            int[] pos = a.length >= 3 ? new int[]{(Integer)a[1], (Integer)a[2]} : new int[]{0, 0};
            (this.extras = grow(this.extras)).add(new Object[]{a[0], pos});
            return a.length >= 3 ? null : placeable(pos);
         });
         h.put("addRecipeArrow", (p, a) -> this.addExtra(CatalogDrawables.widget(44, 0, 24, 17), a));
         h.put("getRecipeSlots", (p, a) -> CatalogProxy.of(IRecipeSlotDrawablesView.class, Map.of("getSlots", (pp, aa) -> {
               List<Object> list = new ArrayList<>();

               for (CatalogLayout.Slot s : this.layout.slots) {
                  if (aa == null || aa.length != 1 || aa[0] == s.role) {
                     list.add(this.slotDrawable(s));
                  }
               }

               return list;
            })));
         h.put("addScrollGridWidget", (p, a) -> {
            List<CatalogLayout.Slot> gs = new ArrayList<>();

            for (Object o : (List)a[0]) {
               CatalogLayout.Slot s = this.slotOf.get(o);
               if (s != null) {
                  gs.add(s);
               }
            }

            CatalogPlugin.CatalogDisplay.Grid g = new CatalogPlugin.CatalogDisplay.Grid(gs, (Integer)a[1], (Integer)a[2]);
            (this.grids = grow(this.grids)).add(g);
            return CatalogProxy.of(IScrollGridWidget.class, Map.of("setPosition", (pp, aa) -> {
               int[] pos = CatalogLayout.place(aa, g.width(), g.height());
               g.x = pos[0];
               g.y = pos[1];
               return pp;
            }, "getWidth", (pp, aa) -> g.width(), "getHeight", (pp, aa) -> g.height()));
         });
         h.put("addRecipePlusSign", (p, a) -> this.addExtra(CatalogDrawables.widget(82, 0, 13, 13), a));
         h.put(
            "addAnimatedRecipeArrow",
            (p, a) -> this.addExtra(
                  CatalogDrawables.animated(CatalogDrawables.widget(44, 17, 24, 17), (Integer)a[0], IDrawableAnimated.StartDirection.LEFT, false), dropFirst(a)
               )
         );
         h.put(
            "addAnimatedRecipeFlame",
            (p, a) -> this.addExtra(
                  CatalogDrawables.animated(CatalogDrawables.widget(68, 14, 14, 14), (Integer)a[0], IDrawableAnimated.StartDirection.TOP, true), dropFirst(a)
               )
         );
         h.put("addText", (p, a) -> {
            List<FormattedText> lines = new ArrayList<>();
            Object patt0$temp = a[0];
            if (patt0$temp instanceof List) {
               for (Object o : (List)patt0$temp) {
                  lines.add((FormattedText)o);
               }
            } else {
               lines.add((FormattedText)a[0]);
            }

            boolean legacy = a.length == 5;
            patt0$temp = new CatalogPlugin.CatalogDisplay.TextExtra(lines, (Integer)a[legacy ? 3 : 1], (Integer)a[legacy ? 4 : 2]);
            int[] pos = legacy ? new int[]{(Integer)a[1], (Integer)a[2]} : new int[]{0, 0};
            (this.extras = grow(this.extras)).add(new Object[]{patt0$temp, pos});
            return this.textWidget((CatalogPlugin.CatalogDisplay.TextExtra)patt0$temp, pos);
         });
         h.put("addDrawableWidget", (p, a) -> this.drawableWidget((IDrawable)a[0]));
         h.put("addRecipeArrowWidget", (p, a) -> this.drawableWidget(CatalogDrawables.widget(44, 0, 24, 17)));
         h.put("addRecipePlusSignWidget", (p, a) -> this.drawableWidget(CatalogDrawables.widget(82, 0, 13, 13)));
         h.put(
            "addAnimatedRecipeArrowWidget",
            (p, a) -> this.drawableWidget(
                  CatalogDrawables.animated(CatalogDrawables.widget(44, 17, 24, 17), (Integer)a[0], IDrawableAnimated.StartDirection.LEFT, false)
               )
         );
         h.put(
            "addAnimatedRecipeFlameWidget",
            (p, a) -> this.drawableWidget(CatalogDrawables.animated(CatalogDrawables.widget(68, 14, 14, 14), (Integer)a[0], IDrawableAnimated.StartDirection.TOP, true))
         );
         h.put(
            "addTooltipArea",
            (p, a) -> {
               CatalogPlugin.CatalogDisplay.TooltipArea area = new CatalogPlugin.CatalogDisplay.TooltipArea(
                  (Integer)a[0], (Integer)a[1], (Integer)a[2], (Integer)a[3]
               );
               (this.tooltipAreas = grow(this.tooltipAreas)).add(area);
               return this.areaWidget(area);
            }
         );
         h.put("addWidget", (p, a) -> {
            (this.widgets = grow(this.widgets)).add((IRecipeWidget)a[0]);
            return null;
         });
         h.put("addSlottedWidget", (p, a) -> {
            (this.widgets = grow(this.widgets)).add((IRecipeWidget)a[0]);
            if (a.length > 1) {
               Object patt0$temp = a[1];
               if (patt0$temp instanceof List) {
                  for (Object o : (List)patt0$temp) {
                     CatalogLayout.Slot s = this.slotOf.get(o);
                     if (s != null) {
                        s.widgetOwned = true;
                     }
                  }
               }
            }

            return null;
         });
         h.put("addGuiEventListener", (p, a) -> {
            (this.listeners = grow(this.listeners)).add((IJeiGuiEventListener)a[0]);
            return null;
         });
         h.put("addInputHandler", (p, a) -> {
            (this.inputHandlers = grow(this.inputHandlers)).add((IJeiInputHandler)a[0]);
            return null;
         });
         return CatalogProxy.of(IRecipeExtrasBuilder.class, h);
      }

      private static void addTooltipLines(List<Component> out, Object arg) {
         if (arg instanceof Component c) {
            out.add(c);
         } else if (arg instanceof FormattedText ft) {
            out.add(Component.literal(ft.getString()));
         } else if (arg instanceof Collection) {
            for (Object o : (Collection)arg) {
               addTooltipLines(out, o);
            }
         }
      }

      private Object textWidget(CatalogPlugin.CatalogDisplay.TextExtra t, int[] pos) {
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("setColor", (p, a) -> {
            t.color = (Integer)a[0];
            return p;
         });
         h.put("setShadow", (p, a) -> {
            t.shadow = (Boolean)a[0];
            return p;
         });
         h.put("setLineSpacing", (p, a) -> {
            t.spacing = (Integer)a[0];
            return p;
         });
         h.put("setFont", (p, a) -> p);
         h.put("setTextAlignment", (p, a) -> {
            if (a[0] instanceof HorizontalAlignment x) {
               t.ha = x;
            }

            if (a[0] instanceof VerticalAlignment v) {
               t.va = v;
            }

            return p;
         });
         h.put("setPosition", (p, a) -> {
            int[] np = CatalogLayout.place(a, t.w, t.h);
            pos[0] = np[0];
            pos[1] = np[1];
            return p;
         });
         h.put("getWidth", (p, a) -> t.w);
         h.put("getHeight", (p, a) -> t.h);
         h.put("setTooltip", (p, a) -> {
            CatalogPlugin.CatalogDisplay.TooltipArea area = new CatalogPlugin.CatalogDisplay.TooltipArea(pos[0], pos[1], t.w, t.h);
            addTooltipLines(area.lines(), a[0]);
            (this.tooltipAreas = grow(this.tooltipAreas)).add(area);
            return p;
         });
         return CatalogProxy.of(ITextWidget.class, h);
      }

      private Object drawableWidget(IDrawable d) {
         int[] pos = new int[]{0, 0};
         (this.extras = grow(this.extras)).add(new Object[]{d, pos});
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("setPosition", (p, a) -> {
            int[] np = CatalogLayout.place(a, d.getWidth(), d.getHeight());
            pos[0] = np[0];
            pos[1] = np[1];
            return p;
         });
         h.put("getWidth", (p, a) -> d.getWidth());
         h.put("getHeight", (p, a) -> d.getHeight());
         h.put("setTooltip", (p, a) -> {
            CatalogPlugin.CatalogDisplay.TooltipArea area = new CatalogPlugin.CatalogDisplay.TooltipArea(pos[0], pos[1], d.getWidth(), d.getHeight());
            addTooltipLines(area.lines(), a[0]);
            (this.tooltipAreas = grow(this.tooltipAreas)).add(area);
            return p;
         });
         return CatalogProxy.of(IDrawableWidget.class, h);
      }

      private Object areaWidget(CatalogPlugin.CatalogDisplay.TooltipArea area) {
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("setPosition", (p, a) -> p);
         h.put("getWidth", (p, a) -> area.w());
         h.put("getHeight", (p, a) -> area.h());
         h.put("setTooltip", (p, a) -> {
            addTooltipLines(area.lines(), a[0]);
            return p;
         });
         return CatalogProxy.of(IDrawableWidget.class, h);
      }

      private static Object[] dropFirst(Object[] a) {
         Object[] r = new Object[Math.max(0, a.length - 1)];
         System.arraycopy(a, 1, r, 0, r.length);
         return r;
      }

      private Object addExtra(IDrawable d, Object[] posArgs) {
         int[] pos = posArgs.length >= 2 ? new int[]{(Integer)posArgs[0], (Integer)posArgs[1]} : new int[]{0, 0};
         (this.extras = grow(this.extras)).add(new Object[]{d, pos});
         return posArgs.length >= 2 ? null : placeable(pos);
      }

      private Object slotDrawable(CatalogLayout.Slot s) {
         for (Entry<Object, CatalogLayout.Slot> e : this.slotOf.entrySet()) {
            if (e.getValue() == s) {
               return e.getKey();
            }
         }

         IRecipeSlotView view = slotView(s);
         int[] at = new int[]{s.x, s.y};
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("getAllIngredients", (p, a) -> view.getAllIngredients());
         h.put("getDisplayedIngredients", (p, a) -> view.getDisplayedIngredients());
         h.put("isEmpty", (p, a) -> view.isEmpty());
         h.put("drawHighlight", (p, a) -> {
            TeiDraw.slotHighlight((GuiGraphics)a[0], at[0], at[1], slotW(s), slotH(s), (Integer)a[1]);
            return null;
         });
         h.put("getDisplayedIngredient", (p, a) -> {
            Optional<ITypedIngredient<?>> shown = view.getDisplayedIngredient();
            if (a != null && a.length != 0) {
               Object type = a[0];
               return shown.filter(t -> t.getType().equals(type)).map(ITypedIngredient::getIngredient);
            } else {
               return shown;
            }
         });
         h.put("getAllIngredientsList", (p, a) -> view.getAllIngredients().toList());
         h.put("getTagKey", (p, a) -> Optional.empty());
         h.put("getRole", (p, a) -> s.role);
         h.put("getSlotName", (p, a) -> Optional.ofNullable(s.name));
         h.put("getRect", (p, a) -> new Rect2i(at[0], at[1], this.slotW(s), this.slotH(s)));
         h.put("getAreaIncludingBackground", (p, a) -> new Rect2i(at[0] - 1, at[1] - 1, this.slotW(s) + 2, this.slotH(s) + 2));
         h.put(
            "isMouseOver",
            (p, a) -> (Double)a[0] >= (double)at[0]
                  && (Double)a[0] < (double)(at[0] + this.slotW(s))
                  && (Double)a[1] >= (double)at[1]
                  && (Double)a[1] < (double)(at[1] + this.slotH(s))
         );
         h.put("setPosition", (p, a) -> {
            at[0] = (Integer)a[0];
            at[1] = (Integer)a[1];
            return null;
         });
         h.put("draw", (p, a) -> {
            GuiGraphics g = (GuiGraphics)a[0];
            if (s.customRenderer != null) {
               renderCustom(g, s, at[0], at[1]);
            } else if (!s.fluids.isEmpty()) {
               CatalogFluids.draw(g, s, at[0], at[1]);
            } else if (s.stacks.isEmpty() && !s.others.isEmpty()) {
               renderOther(g, s, at[0], at[1]);
            } else {
               displayed(s).ifPresent(st -> {
                  g.renderItem(st, at[0], at[1]);
                  g.renderItemDecorations(Minecraft.getInstance().font, st, at[0], at[1]);
               });
            }

            return null;
         });
         h.put("drawHoverOverlays", (p, a) -> {
            TeiDraw.slotHighlight((GuiGraphics)a[0], at[0], at[1], this.slotW(s), this.slotH(s));
            return null;
         });
         h.put(
            "getTooltip",
            (p, a) -> {
               List<Component> lines = s.stacks.isEmpty() && !s.others.isEmpty()
                  ? (s.customRenderer != null ? customTooltip(s) : otherTooltip(s))
                  : !s.fluids.isEmpty()
                  ? CatalogFluids.tooltip(s)
                  : displayed(s).map(st -> Screen.getTooltipFromItem(Minecraft.getInstance(), st)).orElse(List.of());
               if (a != null && a.length == 1 && a[0] instanceof ITooltipBuilder tb) {
                  tb.addAll(lines);
                  return null;
               } else {
                  return lines;
               }
            }
         );
         h.put("drawTooltip", (p, a) -> null);
         h.put("clearDisplayOverrides", (p, a) -> null);
         h.put("createDisplayOverrides", (p, a) -> CatalogProxy.of(IIngredientConsumer.class, Map.of()));
         h.put("addTooltipCallback", (p, a) -> null);
         Object d = CatalogProxy.of(IRecipeSlotDrawable.class, h);
         (this.slotOf = grow(this.slotOf)).put(d, s);
         return d;
      }

      private static IPlaceable<?> placeable(int[] pos) {
         return CatalogProxy.of(IPlaceable.class, Map.of("setPosition", (p, a) -> {
            if (a.length == 2 && a[0] instanceof Integer x && a[1] instanceof Integer y) {
               pos[0] = x;
               pos[1] = y;
            }

            return p;
         }));
      }

      private IRecipeSlotsView slotsView() {
         List<IRecipeSlotView> views = new ArrayList<>();

         for (CatalogLayout.Slot s : this.layout.slots) {
            views.add(slotView(s));
         }

         return CatalogProxy.of(IRecipeSlotsView.class, Map.of("getSlotViews", (p, a) -> views));
      }

      private static int slotW(CatalogLayout.Slot s) {
         return s.customRenderer != null ? customSize(s)[0] : (s.fluidRenderer ? s.look.fluidW() : 16);
      }

      private static int slotH(CatalogLayout.Slot s) {
         return s.customRenderer != null ? customSize(s)[1] : (s.fluidRenderer ? s.look.fluidH() : 16);
      }

      private static IRecipeSlotView slotView(CatalogLayout.Slot s) {
         CatalogPlugin.CatalogDisplay.TypedCache cache = new CatalogPlugin.CatalogDisplay.TypedCache(s);
         return CatalogProxy.of(
            IRecipeSlotView.class,
            Map.of(
               "getAllIngredients",
               (p, a) -> cache.all().stream(),
               "getAllIngredientsList",
               (p, a) -> cache.all(),
               "getDisplayedIngredient",
               (p, a) -> cache.displayed(),
               "getDisplayedIngredients",
               (p, a) -> cache.displayed().stream(),
               "getRole",
               (p, a) -> s.role,
               "getSlotName",
               (p, a) -> Optional.ofNullable(s.name),
               "drawHighlight",
               (p, a) -> {
                  if (!s.invisible) {
                     TeiDraw.slotHighlight((GuiGraphics)a[0], s.x, s.y, slotW(s), slotH(s), (Integer)a[1]);
                  }

                  return null;
               }
            )
         );
      }

      private static Optional<ItemStack> displayed(CatalogLayout.Slot s) {
         if (s.stacks.isEmpty()) {
            return Optional.empty();
         } else {
            long tick = dev.lorp.tei.client.CycleClock.tick();
            return Optional.of(s.stacks.get((int)(tick / 20L % (long)s.stacks.size())));
         }
      }

      private static ITypedIngredient<?> typed(ItemStack stack) {
         return CatalogProxy.of(
            ITypedIngredient.class, Map.of("getType", (p, a) -> VanillaTypes.ITEM_STACK, "getIngredient", (p, a) -> stack, "normalize", (p, a) -> p)
         );
      }

      @Nullable
      @Override
      public ResourceLocation id() {
         return this.id;
      }

      @Override
      public TeiCategory category() {
         return this.category;
      }

      @Override
      public List<TeiSlot> slots() {
         return this.all;
      }

      @Override
      public boolean catalystMark(TeiSlot slot) {
         CatalogLayout.Slot s = this.visibleSlot(slot);
         if (s == null) {
            s = this.gridSlotByTei.get(slot);
         }

         return s != null ? s.role == mezz.jei.api.recipe.RecipeIngredientRole.CATALYST : TeiDisplay.super.catalystMark(slot);
      }

      @Override
      public boolean drawsSlotItself(TeiSlot slot) {
         CatalogLayout.Slot s = this.visibleSlot(slot);
         return s != null && s.widgetOwned;
      }

      @Override
      public List<TeiSlot> renderSlots() {
         if (this.grids.isEmpty()) {
            return this.visible;
         } else {
            int[] key = this.renderKey;
            if (this.renderCache != null && key != null && key.length == this.grids.size() * 3) {
               boolean same = true;

               for (int gi = 0; gi < this.grids.size(); gi++) {
                  CatalogPlugin.CatalogDisplay.Grid g = this.grids.get(gi);
                  if (key[gi * 3] != g.scroll || key[gi * 3 + 1] != g.x || key[gi * 3 + 2] != g.y) {
                     same = false;
                     break;
                  }
               }

               if (same) {
                  return this.renderCache;
               }
            }

            Map<TeiSlot, CatalogLayout.Slot> frame = new IdentityHashMap<>();
            List<TeiSlot> out = new ArrayList<>(this.visible);

            for (CatalogPlugin.CatalogDisplay.Grid g : this.grids) {
               int first = g.scroll * g.cols;

               for (int i = first; i < g.slots.size() && i < first + g.rows * g.cols; i++) {
                  int k = i - first;
                  TeiSlot t = teiSlot(g.slots.get(i), g.x + k % g.cols * 18, g.y + k / g.cols * 18, true, true);
                  frame.put(t, g.slots.get(i));
                  out.add(t);
               }
            }

            this.gridSlotByTei = frame;
            key = new int[this.grids.size() * 3];

            for (int gi = 0; gi < this.grids.size(); gi++) {
               CatalogPlugin.CatalogDisplay.Grid g = this.grids.get(gi);
               key[gi * 3] = g.scroll;
               key[gi * 3 + 1] = g.x;
               key[gi * 3 + 2] = g.y;
            }

            this.renderKey = key;
            this.renderCache = out;
            return out;
         }
      }

      @Override
      public int width() {
         return this.width;
      }

      @Override
      public int overflowRight() {
         return 8;
      }

      @Override
      public int[] bounds() {
         int[] art = artBounds(this.cat);
         return this.aroundSlots(art != null ? art : new int[]{0, 0, this.width, this.height});
      }

      private int[] aroundSlots(int[] b) {
         int left = b[0];
         int right = b[0] + b[2];

         for (CatalogLayout.Slot s : this.visibleSlots) {
            if (s.x < b[0] - STICKS_OUT) {
               left = Math.min(left, s.x - STEP_MARGIN);
            }

            if (s.x + 16 > b[0] + b[2] + STICKS_OUT) {
               right = Math.max(right, s.x + 16 + STEP_MARGIN);
            }
         }

         return left == b[0] && right == b[0] + b[2] ? b : new int[]{left, b[1], right - left, b[3]};
      }

      @Override
      public int height() {
         return this.height;
      }

      @Override
      public void renderBackground(GuiGraphics g, int x, int y) {
         if (!this.failed) {
            try {
               IDrawable bg = this.cat.getBackground();
               if (bg != null) {
                  bg.draw(g, x, y);
               }
            } catch (Throwable ignored) {
            }

            for (CatalogLayout.Slot s : this.layout.slots) {
               if (!s.invisible && !s.widgetOwned) {
                  if (s.outputBackground) {
                     TeiDraw.slot(g, x + s.x - 5, y + s.y - 5, 26);
                  }

                  if (s.standardBackground && s.fluidRenderer && s.customRenderer == null) {
                     TeiDraw.slot(g, x + s.x - 1, y + s.y - 1, 18);
                  }

                  if (s.background != null) {
                     s.background.draw(g, x + s.x + s.bgX, y + s.y + s.bgY);
                  }
               }
            }
         }
      }

      private void renderEmptyFluidSlots(GuiGraphics g) {
         for (CatalogLayout.Slot s : this.layout.slots) {
            if (s.emptyFluid() && s.background == null) {
               int w = s.fluidRenderer ? s.look.fluidW() : 16;
               int h = s.fluidRenderer ? s.look.fluidH() : 16;
               TeiDraw.fluidDroplet(g, s.x, s.y, w, h);
            }
         }
      }

      @Override
      public void render(GuiGraphics g, Font font, int x, int y, int mx, int my, long tick) {
         this.lastMx = mx;
         this.lastMy = my;
         if (!this.failed) {
            g.pose().pushPose();
            g.pose().translate((float)x, (float)y, 0.0F);

            try {
               this.renderEmptyFluidSlots(g);

               for (Object[] e : this.extras) {
                  int[] pos = (int[])e[1];
                  ((IDrawable)e[0]).draw(g, pos[0], pos[1]);
               }

               if (this.layout.shapeless && this.cat.getRecipeType().getUid().equals(ResourceLocation.withDefaultNamespace("crafting"))) {
                  int sx = this.layout.shapelessX >= 0 ? this.layout.shapelessX : this.width - 19;
                  int sy = Math.max(this.layout.shapelessY, 0);
                  TeiDraw.shapeless(g, sx, sy);
               }

               for (CatalogPlugin.CatalogDisplay.Grid gr : this.grids) {
                  if (gr.totalRows() > gr.rows) {
                     int bx = gr.x + gr.cols * 18 + 1;
                     int track = gr.height();
                     int thumb = Math.max(6, track * gr.rows / gr.totalRows());
                     int ty = gr.y + (track - thumb) * gr.scroll / Math.max(1, gr.totalRows() - gr.rows);
                     g.fill(bx, gr.y, bx + 4, gr.y + track, -13158601);
                     g.fill(bx, ty, bx + 4, ty + thumb, -3750202);
                  }
               }

               this.cat.draw(this.recipe, this.view(), g, (mx - x), (my - y));
               this.drawWidgets(g, (mx - x), (my - y));
            } catch (Throwable var18) {
               this.failed = true;
               TrulyEnoughItems.LOGGER.warn("[TEI] JEI category {} failed to draw: {}", this.category.id(), var18.toString());
            } finally {
               g.pose().popPose();
            }
         }
      }

      @Nullable
      private static Object displayedAny(CatalogLayout.Slot s) {
         if (!s.others.isEmpty()) {
            return displayedOther(s)[1];
         } else if (!s.fluids.isEmpty()) {
            return Services.PLATFORM.toJeiFluid(CatalogFluids.displayed(s));
         } else if (!s.stacks.isEmpty()) {
            long tick = dev.lorp.tei.client.CycleClock.tick();
            return s.stacks.get((int)(tick / 20L % (long)s.stacks.size()));
         } else {
            return null;
         }
      }

      @Nullable
      private CatalogLayout.Slot widgetSlotAt(double rx, double ry) {
         for (IRecipeWidget w : this.widgets) {
            if (w instanceof mezz.jei.api.gui.widgets.ISlottedRecipeWidget sw) {
               try {
                  ScreenPosition pos = w.getPosition();
                  CatalogLayout.Slot s = sw.getSlotUnderMouse(rx - pos.x(), ry - pos.y()).map(u -> this.slotOf.get(u.slot())).orElse(null);
                  if (s != null) {
                     return s;
                  }
               } catch (Throwable ignored) {
               }
            }
         }

         return null;
      }

      private List<Component> widgetSlotTooltip(CatalogLayout.Slot s) {
         List<Component> lines = new ArrayList<>(
            s.customRenderer != null
               ? customTooltip(s)
               : !s.fluids.isEmpty()
               ? CatalogFluids.tooltip(s)
               : s.stacks.isEmpty() && !s.others.isEmpty()
               ? otherTooltip(s)
               : displayed(s).map(st -> Screen.getTooltipFromItem(Minecraft.getInstance(), st)).orElse(List.of())
         );
         if (!lines.isEmpty()) {
            lines.addAll(this.callbackLines(s));
         }

         return lines;
      }

      @Nullable
      private static ItemStack drawnStack(CatalogLayout.Slot s) {
         if (!s.others.isEmpty()) {
            List<ItemStack> carriers = carriers(s);
            if (carriers.size() == s.others.size()) {
               return carriers.get((int)(dev.lorp.tei.client.CycleClock.tick() / 20L % (long)carriers.size()));
            }

            Object[] o = displayedOther(s);
            return CatalogPlugin.carrierOf(o[0], o[1]);
         } else if (!s.fluids.isEmpty()) {
            return FluidIngredients.stack(CatalogFluids.displayed(s).getFluid());
         } else {
            return displayedAny(s) instanceof ItemStack st ? st : null;
         }
      }

      @Override
      public long ingredientAmount(TeiSlot slot, ItemStack shown) {
         String key = ModIngredientStacks.keyOf(shown);
         if (key != null) {
            for (int i = 0; i < this.all.size() && i < this.layout.slots.size(); i++) {
               CatalogLayout.Slot s = this.layout.slots.get(i);
               if (!s.others.isEmpty() && this.all.get(i).equals(slot)) {
                  List<ItemStack> carriers = carriers(s);
                  for (int j = 0; j < carriers.size() && carriers.size() == s.others.size(); j++) {
                     if (key.equals(ModIngredientStacks.keyOf(carriers.get(j)))) {
                        return ModIngredientStacks.amountOf(s.others.get(j)[1]);
                     }
                  }
               }
            }
         }

         return 0L;
      }

      private static int[] customSize(CatalogLayout.Slot s) {
         try {
            IIngredientRenderer r = (IIngredientRenderer)s.customRenderer;
            return new int[]{r.getWidth(), r.getHeight()};
         } catch (Throwable var2) {
            return new int[]{16, 16};
         }
      }

      private static final Set<String> FAILED_RENDERERS = ConcurrentHashMap.newKeySet();

      private static void renderCustom(GuiGraphics g, CatalogLayout.Slot s, int x, int y) {
         Object v = displayedAny(s);
         if (v != null) {
            boolean drawn = true;
            g.pose().pushPose();
            g.pose().translate((float)x, (float)y, v instanceof ItemStack ? 0.0F : ModIngredientStacks.DEPTH);

            try {
               ((IIngredientRenderer)s.customRenderer).render(g, v);
            } catch (Throwable e) {
               drawn = false;
               if (FAILED_RENDERERS.add(s.customRenderer.getClass().getName())) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] JEI ingredient renderer {} failed (logged once)", s.customRenderer.getClass().getName(), e);
               }
            }

            g.pose().popPose();
            if (!drawn && s.others.isEmpty() && !s.fluids.isEmpty()) {
               CatalogFluids.draw(g, s, x, y);
            }

            if (!s.stacks.isEmpty() && v instanceof ItemStack) {
               g.pose().pushPose();
               g.pose().translate(0.0F, 0.0F, 450.0F);
               int[] size = customSize(s);
               if (dev.lorp.tei.client.TagTooltip.find(s.stacks) != null) {
                  dev.lorp.tei.client.gui.TeiDraw.tex(g, dev.lorp.tei.client.gui.TeiDraw.WIDGETS, x, y + size[1] - 4, 0, 252, 4, 4);
               } else if (s.role != RecipeIngredientRole.OUTPUT && dev.lorp.tei.client.SlotVariety.several(s.stacks)) {
                  dev.lorp.tei.client.gui.TeiDraw.tex(g, dev.lorp.tei.client.gui.TeiDraw.WIDGETS, x, y, 8, 252, 4, 4);
               }

               g.pose().popPose();
            }
         }
      }

      private static List<Component> customTooltip(CatalogLayout.Slot s) {
         Object v = displayedAny(s);
         if (v == null) {
            return List.of();
         } else {
            List<Component> lines = new ArrayList<>();

            try {
               IIngredientRenderer r = (IIngredientRenderer)s.customRenderer;
               Default flag = Minecraft.getInstance().options.advancedItemTooltips ? Default.ADVANCED : Default.NORMAL;
               r.getTooltip(tooltipCollector(lines), v, flag);
               if (lines.isEmpty()) {
                  lines.addAll(r.getTooltip(v, flag));
               }
            } catch (Throwable ignored) {
            }

            addModName(lines, s.others.isEmpty() ? null : displayedOther(s)[0], v);
            return lines;
         }
      }

      private static void addModName(List<Component> lines, @Nullable Object type, Object v) {
         String ns = null;

         try {
            if (v instanceof ItemStack st) {
               ns = BuiltInRegistries.ITEM.getKey(st.getItem()).getNamespace();
            } else {
               TeiFluidStack var7 = CatalogFluids.asFluid(v);
               if (var7 != null) {
                  ns = BuiltInRegistries.FLUID.getKey(var7.getFluid()).getNamespace();
               } else if (type != null && CatalogPlugin.HELPERS.get(type) instanceof IIngredientHelper h) {
                  ns = h.getResourceLocation(v).getNamespace();
               }
            }
         } catch (Throwable ignored) {
         }

         if (ns != null) {
            String name = TooltipHandler.modName(ns);

            for (Component l : lines) {
               if (l.getString().equals(name)) {
                  return;
               }
            }

            lines.add(Component.literal(name).withStyle(ChatFormatting.BLUE));
         }
      }

      private static Object[] displayedOther(CatalogLayout.Slot s) {
         long tick = dev.lorp.tei.client.CycleClock.tick();
         return s.others.get((int)(tick / 20L % (long)s.others.size()));
      }

      private static void renderOther(GuiGraphics g, CatalogLayout.Slot s, int x, int y) {
         Object[] o = displayedOther(s);
         IIngredientRenderer r = CatalogPlugin.RENDERERS.get(o[0]);
         if (r != null) {
            g.pose().pushPose();
            g.pose().translate((float)x, (float)y, ModIngredientStacks.DEPTH);

            try {
               r.render(g, o[1]);
            } catch (Throwable ignored) {
            }

            g.pose().popPose();
         }
      }

      private static List<Component> otherTooltip(CatalogLayout.Slot s) {
         Object[] o = displayedOther(s);
         IIngredientRenderer r = CatalogPlugin.RENDERERS.get(o[0]);
         if (r == null) {
            return List.of();
         } else {
            List<Component> lines = new ArrayList<>();

            try {
               Default flag = Minecraft.getInstance().options.advancedItemTooltips ? Default.ADVANCED : Default.NORMAL;
               r.getTooltip(tooltipCollector(lines), o[1], flag);
               if (lines.isEmpty()) {
                  lines.addAll(r.getTooltip(o[1], flag));
               }
            } catch (Throwable ignored) {
            }

            addModName(lines, o[0], o[1]);
            return lines;
         }
      }

      private List<Component> callbackLines(CatalogLayout.Slot s) {
         List<Component> lines = new ArrayList<>();
         if (s.tooltipCallbacks.isEmpty()) {
            return lines;
         }

         ITooltipBuilder tb = tooltipCollector(lines);
         IRecipeSlotView v = slotView(s);
         for (Object cb : s.tooltipCallbacks) {
            try {
               if (cb instanceof IRecipeSlotRichTooltipCallback rich) {
                  rich.onRichTooltip(v, tb);
               } else if (cb instanceof mezz.jei.api.gui.ingredient.IRecipeSlotTooltipCallback legacy) {
                  legacy.onTooltip(v, lines);
               }
            } catch (Throwable ignored) {
            }
         }

         return lines;
      }

      private Map<CatalogLayout.Slot, Boolean> fluidKept = Collections.emptyMap();

      private boolean fluidNotConsumed(CatalogLayout.Slot s) {
         return (this.fluidKept = grow(this.fluidKept)).computeIfAbsent(s, k -> {
            for (Component c : this.callbackLines(k)) {
               if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
                  String key = t.getKey().toLowerCase(java.util.Locale.ROOT);
                  if (key.endsWith("notconsumed") || key.endsWith("not_consumed")) {
                     return true;
                  }
               }
            }

            return false;
         });
      }

      @Override
      public List<Component> slotTooltip(TeiSlot slot) {
         CatalogLayout.Slot s = this.visibleSlot(slot);
         if (s == null) {
            s = this.gridSlotByTei.get(slot);
         }

         Component modLine = s == null ? null : modSlotLine(this.recipe, s.name);
         if (modLine != null && s.tooltipCallbacks.isEmpty()) {
            return List.of(modLine);
         } else if (s != null && !s.tooltipCallbacks.isEmpty()) {
            List<Component> lines = this.callbackLines(s);
            if (modLine != null) {
               lines.add(modLine);
            }

            return lines;
         } else {
            return List.of();
         }
      }

      @Nullable
      private static java.lang.reflect.Method agriChance;

      @Nullable
      private static Component modSlotLine(Object recipe, @Nullable String slotName) {
         if ("output_seed".equals(slotName) && recipe != null && recipe.getClass().getName().equals("com.agricraft.agricraft.api.codecs.AgriMutation")) {
            try {
               java.lang.reflect.Method m = agriChance;
               if (m == null || m.getDeclaringClass() != recipe.getClass()) {
                  m = recipe.getClass().getMethod("chance");
                  agriChance = m;
               }

               double chance = (Double)m.invoke(recipe);
               double pct = chance <= 1.0 ? chance * 100.0 : chance;
               String text = pct == Math.rint(pct) ? String.valueOf((long)pct) : String.format(java.util.Locale.ROOT, "%.1f", pct);
               return Component.translatable("tei.agricraft.mutation_chance", text + "%").withStyle(ChatFormatting.GOLD);
            } catch (Throwable ignored) {
            }
         }

         return null;
      }

      static ITooltipBuilder tooltipCollector(List<Component> lines) {
         return CatalogProxy.of(ITooltipBuilder.class, Map.of("add", (p, a) -> {
            if (a[0] instanceof Component c) {
               lines.add(c);
            } else if (a[0] instanceof FormattedText ft) {
               lines.add(Component.literal(ft.getString()));
            }

            return null;
         }, "addAll", (p, a) -> {
            for (Object o : (Collection)a[0]) {
               if (o instanceof Component c) {
                  lines.add(c);
               } else if (o instanceof FormattedText ft) {
                  lines.add(Component.literal(ft.getString()));
               }
            }

            return null;
         }));
      }

      private void highlightLargeSlots(GuiGraphics g, int x, int y) {
         int rx = this.lastMx - x;
         int ry = this.lastMy - y;
         if (rx < -8 || ry < -8 || rx > this.width + 8 || ry > this.height + 8) {
            return;
         }

         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.invisible && !s.widgetOwned && (s.customRenderer != null || s.fluidRenderer)) {
               int[] size = s.customRenderer != null ? customSize(s) : new int[]{s.look.fluidW(), s.look.fluidH()};
               if (rx >= s.x && rx < s.x + size[0] && ry >= s.y && ry < s.y + size[1]) {
                  TeiDraw.slotHighlight(g, x + s.x, y + s.y, size[0], size[1]);
               }
            }
         }
      }

      @Override
      public void renderOverlay(GuiGraphics g, Font font, int x, int y) {
         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.invisible && !s.widgetOwned) {
               if (s.customRenderer != null) {
                  renderCustom(g, s, x + s.x, y + s.y);
               } else if (!s.fluids.isEmpty()) {
                  CatalogFluids.draw(g, s, x + s.x, y + s.y);
                  if (s.role == RecipeIngredientRole.INPUT && this.fluidNotConsumed(s)) {
                     int fw = s.fluidRenderer ? s.look.fluidW() : 16;
                     g.pose().pushPose();
                     g.pose().translate(0.0F, 0.0F, 250.0F);
                     TeiDraw.tex(g, TeiDraw.WIDGETS, x + s.x + fw - 4, y + s.y, 12, 252, 4, 4);
                     g.pose().popPose();
                  }
               } else if (s.stacks.isEmpty() && !s.others.isEmpty() && carriers(s).isEmpty()) {
                  renderOther(g, s, x + s.x, y + s.y);
               }
            }
         }

         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 200.0F);

         for (CatalogLayout.Slot sx : this.layout.slots) {
            if (!sx.invisible && !sx.widgetOwned && sx.look.overlay() != null) {
               sx.look.overlay().draw(g, x + sx.x + sx.look.overlayX(), y + sx.y + sx.look.overlayY());
            }
         }

         g.pose().popPose();
         this.highlightLargeSlots(g, x, y);
      }

      @Override
      public Optional<TooltipComponent> tooltipImage(int relX, int relY) {
         for (CatalogPlugin.CatalogDisplay.TooltipArea ar : this.tooltipAreas) {
            if (!ar.lines().isEmpty() && relX >= ar.x() && relX < ar.x() + ar.w() && relY >= ar.y() && relY < ar.y() + ar.h()) {
               return Optional.empty();
            }
         }

         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.invisible && s.customRenderer != null) {
               int[] size = customSize(s);
               if (relX >= s.x && relX < s.x + size[0] && relY >= s.y && relY < s.y + size[1]) {
                  return !s.stacks.isEmpty()
                        && (dev.lorp.tei.client.TagTooltip.find(s.stacks) != null || dev.lorp.tei.client.SlotVariety.several(s.stacks))
                     ? Optional.of(new dev.lorp.tei.client.TagTooltip(s.stacks))
                     : Optional.empty();
               }
            }
         }

         for (CatalogLayout.Slot sx : this.layout.slots) {
            if (!sx.invisible && !sx.fluids.isEmpty()) {
               int w = sx.fluidRenderer ? sx.look.fluidW() : 16;
               int h = sx.fluidRenderer ? sx.look.fluidH() : 16;
               if (relX >= sx.x && relX < sx.x + w && relY >= sx.y && relY < sx.y + h) {
                  return CatalogFluids.image(sx);
               }
            }
         }

         return Optional.empty();
      }

      @Nullable
      @Override
      public List<TeiFluidStack> fluidsAt(int relX, int relY) {
         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.invisible && !s.fluids.isEmpty() && s.customRenderer == null) {
               int w = s.fluidRenderer ? s.look.fluidW() : 16;
               int h = s.fluidRenderer ? s.look.fluidH() : 16;
               if (relX >= s.x && relX < s.x + w && relY >= s.y && relY < s.y + h) {
                  return s.fluids;
               }
            }
         }

         return null;
      }

      @Nullable
      @Override
      public TeiSlot fluidSlotAt(int relX, int relY) {
         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.invisible && !s.fluids.isEmpty() && s.customRenderer == null) {
               int w = s.fluidRenderer ? s.look.fluidW() : 16;
               int h = s.fluidRenderer ? s.look.fluidH() : 16;
               if (relX >= s.x && relX < s.x + w && relY >= s.y && relY < s.y + h) {
                  return teiSlot(s, s.x - 1, s.y - 1, false, false);
               }
            }
         }

         return null;
      }

      @Override
      public List<List<TeiFluidStack>> fluidInputs() {
         List<List<TeiFluidStack>> out = new ArrayList<>();

         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.fluids.isEmpty() && s.role != RecipeIngredientRole.OUTPUT) {
               out.add(s.fluids);
            }
         }

         return out;
      }

      @Nullable
      @Override
      public TeiDisplay.DrawnItem drawnItemAt(int relX, int relY) {
         for (CatalogPlugin.CatalogDisplay.TooltipArea ar : this.tooltipAreas) {
            if (!ar.lines().isEmpty() && relX >= ar.x() && relX < ar.x() + ar.w() && relY >= ar.y() && relY < ar.y() + ar.h()) {
               return null;
            }
         }

         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.invisible && s.customRenderer != null) {
               int[] size = customSize(s);
               if (relX >= s.x && relX < s.x + size[0] && relY >= s.y && relY < s.y + size[1]) {
                  ItemStack st = drawnStack(s);
                  return st != null && !st.isEmpty() ? new TeiDisplay.DrawnItem(teiSlot(s, s.x - 1, s.y - 1, false, false), st) : null;
               }
            }
         }

         CatalogLayout.Slot owned = this.widgetSlotAt(relX, relY);
         if (owned != null) {
            ItemStack st = drawnStack(owned);
            if (st != null && !st.isEmpty()) {
               return new TeiDisplay.DrawnItem(teiSlot(owned, owned.x - 1, owned.y - 1, false, false), st);
            }
         }

         return null;
      }

      @Override
      public List<Component> tooltip(int relX, int relY) {
         List<Component> lines = new ArrayList<>();

         for (CatalogPlugin.CatalogDisplay.TooltipArea ar : this.tooltipAreas) {
            if (!ar.lines().isEmpty() && relX >= ar.x() && relX < ar.x() + ar.w() && relY >= ar.y() && relY < ar.y() + ar.h()) {
               return new ArrayList<>(ar.lines());
            }
         }

         for (CatalogLayout.Slot s : this.layout.slots) {
            if (!s.invisible && s.customRenderer != null) {
               int[] size = customSize(s);
               if (relX >= s.x && relX < s.x + size[0] && relY >= s.y && relY < s.y + size[1]) {
                  return customTooltip(s);
               }
            }
         }

         for (CatalogLayout.Slot sx : this.layout.slots) {
            if (!sx.invisible && !sx.fluids.isEmpty()) {
               int w = sx.fluidRenderer ? sx.look.fluidW() : 16;
               int h = sx.fluidRenderer ? sx.look.fluidH() : 16;
               if (relX >= sx.x && relX < sx.x + w && relY >= sx.y && relY < sx.y + h) {
                  List<Component> fluidLines = new ArrayList<>(CatalogFluids.tooltip(sx));
                  fluidLines.addAll(this.callbackLines(sx));
                  return fluidLines;
               }
            }
         }

         for (CatalogLayout.Slot sxx : this.layout.slots) {
            if (!sxx.invisible
               && sxx.stacks.isEmpty()
               && !sxx.others.isEmpty()
               && carriers(sxx).isEmpty()
               && relX >= sxx.x
               && relX < sxx.x + 16
               && relY >= sxx.y
               && relY < sxx.y + 16) {
               return otherTooltip(sxx);
            }
         }

         CatalogLayout.Slot owned = this.widgetSlotAt(relX, relY);
         if (owned != null) {
            List<Component> ownedLines = this.widgetSlotTooltip(owned);
            if (!ownedLines.isEmpty()) {
               return ownedLines;
            }
         }

         try {
            ITooltipBuilder tb = CatalogProxy.of(ITooltipBuilder.class, Map.of("add", (p, a) -> {
               if (a[0] instanceof Component c) {
                  lines.add(c);
               } else if (a[0] instanceof FormattedText ft) {
                  lines.add(Component.literal(ft.getString()));
               }

               return null;
            }, "addAll", (p, a) -> {
               for (Object o : (Collection)a[0]) {
                  if (o instanceof Component c) {
                     lines.add(c);
                  } else if (o instanceof FormattedText ft) {
                     lines.add(Component.literal(ft.getString()));
                  }
               }

               return null;
            }));

            for (IRecipeWidget w : this.widgets) {
               ScreenPosition pos = w.getPosition();
               w.getTooltip(tb, (relX - pos.x()), (relY - pos.y()));
            }

            if (!lines.isEmpty()) {
               return lines;
            }

            this.cat.getTooltip(tb, this.recipe, this.view(), relX, relY);
            if (lines.isEmpty()) {
               lines.addAll(this.cat.getTooltipStrings(this.recipe, this.view(), relX, relY));
            }
         } catch (Throwable ignored) {
         }

         return lines;
      }

      private static final class Grid {
         final List<CatalogLayout.Slot> slots;
         final int cols;
         final int rows;
         int x;
         int y;
         int scroll;

         Grid(List<CatalogLayout.Slot> slots, int cols, int rows) {
            this.slots = slots;
            this.cols = Math.max(1, cols);
            this.rows = Math.max(1, rows);
         }

         int totalRows() {
            return (this.slots.size() + this.cols - 1) / this.cols;
         }

         int width() {
            return this.cols * 18 + (this.totalRows() > this.rows ? 6 : 0);
         }

         int height() {
            return this.rows * 18;
         }
      }

      static final class TextExtra implements IDrawable {
         final List<FormattedText> lines;
         final int w;
         final int h;
         int color = -16777216;
         int spacing = 2;
         boolean shadow;
         HorizontalAlignment ha = HorizontalAlignment.LEFT;
         VerticalAlignment va = VerticalAlignment.TOP;

         TextExtra(List<FormattedText> lines, int w, int h) {
            this.lines = lines;
            this.w = w;
            this.h = h;
         }

         @Override
         public int getWidth() {
            return this.w;
         }

         @Override
         public int getHeight() {
            return this.h;
         }

         @Override
         public void draw(GuiGraphics g, int x, int y) {
            Font font = Minecraft.getInstance().font;
            List<FormattedCharSequence> split = new ArrayList<>();

            for (FormattedText t : this.lines) {
               split.addAll(font.split(t, Math.max(1, this.w)));
            }

            int lineH = 9 + this.spacing;
            int total = split.size() * lineH - this.spacing;

            int ty = switch (this.va) {
               case TOP -> y;
               case CENTER -> y + (this.h - total) / 2;
               case BOTTOM -> y + this.h - total;
            };

            for (FormattedCharSequence line : split) {
               if (ty + 9 > y + this.h + 1) {
                  break;
               }

               int lw = font.width(line);

               int tx = switch (this.ha) {
                  case LEFT -> x;
                  case CENTER -> x + (this.w - lw) / 2;
                  case RIGHT -> x + this.w - lw;
               };
               g.drawString(font, line, tx, ty, this.color, this.shadow);
               ty += lineH;
            }
         }
      }

      record TooltipArea(int x, int y, int w, int h, List<Component> lines) {
         TooltipArea(int x, int y, int w, int h) {
            this(x, y, w, h, new ArrayList<>());
         }
      }

      private static final class TypedCache {
         private final CatalogLayout.Slot s;
         private List<Object> itemSrc = List.of();
         private List<Object> fluidSrc = List.of();
         private List<ITypedIngredient<?>> items = List.of();
         private List<ITypedIngredient<?>> fluids = List.of();
         private List<ITypedIngredient<?>> others = List.of();

         TypedCache(CatalogLayout.Slot s) {
            this.s = s;
         }

         private static boolean same(List<?> cached, List<?> now) {
            if (cached.size() != now.size()) {
               return false;
            } else {
               for (int i = 0; i < now.size(); i++) {
                  if (cached.get(i) != now.get(i)) {
                     return false;
                  }
               }

               return true;
            }
         }

         List<ITypedIngredient<?>> items() {
            if (!same(this.itemSrc, this.s.stacks)) {
               List<ITypedIngredient<?>> out = new ArrayList<>(this.s.stacks.size());

               for (ItemStack st : this.s.stacks) {
                  if (!ModIngredientStacks.isCarrier(st)) {
                     out.add(CatalogPlugin.CatalogDisplay.typed(st));
                  }
               }

               this.itemSrc = new ArrayList<>(this.s.stacks);
               this.items = out;
            }

            return this.items;
         }

         List<ITypedIngredient<?>> fluids() {
            if (!same(this.fluidSrc, this.s.fluids)) {
               List<ITypedIngredient<?>> out = new ArrayList<>(this.s.fluids.size());

               for (TeiFluidStack f : this.s.fluids) {
                  out.add(CatalogFluids.typed(f));
               }

               this.fluidSrc = new ArrayList<>(this.s.fluids);
               this.fluids = out;
            }

            return this.fluids;
         }

         List<ITypedIngredient<?>> all() {
            List<ITypedIngredient<?>> i = this.items();
            List<ITypedIngredient<?>> f = this.fluids();
            List<ITypedIngredient<?>> o = this.others();
            if (f.isEmpty() && o.isEmpty()) {
               return i;
            } else if (i.isEmpty() && o.isEmpty()) {
               return f;
            } else if (i.isEmpty() && f.isEmpty()) {
               return o;
            } else {
               return Stream.of(i, f, o).<ITypedIngredient<?>>flatMap(List::stream).toList();
            }
         }

         List<ITypedIngredient<?>> others() {
            if (this.others.size() != this.s.others.size()) {
               List<ITypedIngredient<?>> out = new ArrayList<>(this.s.others.size());

               for (Object[] o : this.s.others) {
                  out.add(CatalogTransfer.typed((IIngredientType)o[0], o[1]));
               }

               this.others = out;
            }

            return this.others;
         }

         Optional<ITypedIngredient<?>> displayed() {
            List<ITypedIngredient<?>> l = this.items();
            if (l.isEmpty()) {
               l = this.fluids();
            }

            if (l.isEmpty()) {
               l = this.others();
            }

            if (l.isEmpty()) {
               return Optional.empty();
            } else {
               long tick = dev.lorp.tei.client.CycleClock.tick();
               return Optional.of(l.get((int)(tick / 20L % (long)l.size())));
            }
         }
      }
   }

   private record CatalogIngredientHandler(Object type) implements ModIngredientStacks.Handler {
      @Override
      public void render(GuiGraphics g, Object ingredient) {
         IIngredientRenderer r = CatalogPlugin.RENDERERS.get(this.type);
         if (r != null) {
            Object shown = ingredient;

            try {
               Object n = ((IIngredientHelper<Object>)CatalogPlugin.HELPERS.get(this.type)).normalizeIngredient(ingredient);
               if (n != null) {
                  shown = n;
               }
            } catch (Throwable ignored) {
            }

            r.render(g, shown);
         }
      }

      @Override
      public List<Component> tooltip(Object ingredient) {
         IIngredientRenderer r = CatalogPlugin.RENDERERS.get(this.type);
         List<Component> lines = new ArrayList<>();
         if (r == null) {
            return lines;
         } else {
            Default flag = Minecraft.getInstance().options.advancedItemTooltips ? Default.ADVANCED : Default.NORMAL;

            try {
               r.getTooltip(CatalogPlugin.CatalogDisplay.tooltipCollector(lines), ingredient, flag);
            } catch (Throwable ignored) {
            }

            if (lines.isEmpty()) {
               try {
                  lines.addAll(r.getTooltip(ingredient, flag));
               } catch (Throwable ignored) {
               }
            }

            return lines;
         }
      }

      @Nullable
      private IIngredientHelper helper() {
         return CatalogPlugin.HELPERS.get(this.type);
      }

      @Override
      public String name(Object ingredient) {
         IIngredientHelper h = this.helper();
         return h == null ? String.valueOf(ingredient) : h.getDisplayName(ingredient);
      }

      @Override
      public String namespace(Object ingredient) {
         IIngredientHelper h = this.helper();
         return h == null ? "" : h.getDisplayModId(ingredient);
      }

      @Override
      public String uid(Object ingredient) {
         IIngredientHelper h = this.helper();
         if (h == null) {
            return String.valueOf(ingredient);
         } else {
            Object uid;
            try {
               uid = h.getUid(ingredient, UidContext.Ingredient);
            } catch (Throwable var4) {
               uid = h.getResourceLocation(ingredient);
            }

            return String.valueOf(uid);
         }
      }
   }

   record Snapshot(
      Map<ResourceLocation, IRecipeCategory<?>> cats,
      Map<ResourceLocation, RecipeType<?>> types,
      Map<ResourceLocation, List<Object>> recipes,
      Map<ResourceLocation, List<ItemStack>> catalysts,
      Map<ResourceLocation, TeiCategory> teiCats,
      Map<Object, CatalogPlugin.CatalogDisplay> displayOf,
      IJeiHelpers helpers
   ) {
   }
}
