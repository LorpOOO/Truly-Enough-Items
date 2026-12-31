package dev.lorp.tei.plugin.external;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.HiddenStacks;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.core.RecipeVisibility;
import dev.lorp.tei.fluid.TeiFluidStack;
import dev.lorp.tei.platform.Services;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.stream.Stream;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeCatalystLookup;
import mezz.jei.api.recipe.IRecipeCategoriesLookup;
import mezz.jei.api.recipe.IRecipeLookup;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IBookmarkOverlay;
import mezz.jei.api.runtime.IIngredientFilter;
import mezz.jei.api.runtime.IIngredientListOverlay;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiGuiRuntime;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({
   "BooleanMethodIsAlwaysInverted", "ConstantValue", "DataFlowIssue", "IfStatementWithIdenticalBranches",
   "MathClampMigration", "NullableProblems", "rawtypes", "removal",
   "unchecked"
})
public final class CatalogRuntime {
   @Nullable
   private static IJeiRuntime runtime;
   @Nullable
   private static CatalogPlugin.Snapshot snap;
   private static RecipeIndex index = RecipeIndex.EMPTY;
   private static boolean showMissed;
   private static final Set<Object> hiddenRecipes = Collections.newSetFromMap(new IdentityHashMap<>());
   private static final Map<ResourceLocation, List<Object>> addedRecipes = new LinkedHashMap<>();
   private static final Map<Object, CatalogPlugin.CatalogDisplay> addedDisplays = new IdentityHashMap<>();
   private static int addedCount;
   private static boolean registering;
   private static final List<ItemStack> registrationRemoved = new ArrayList<>();

   private CatalogRuntime() {
   }

   @Nullable
   public static IJeiRuntime get() {
      return runtime;
   }

   @Nullable
   private static CatalogPlugin.Snapshot emptied(@Nullable CatalogPlugin.Snapshot old) {
      return old == null
         ? null
         : new CatalogPlugin.Snapshot(
            Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(),
            old.helpers()
         );
   }

   public static void onIndexSwap() {
      if (!IndexManager.isItemsOnly()) {
         RecipeIndex now = IndexManager.get();
         if (runtime != null) {
            IJeiRuntime old = runtime;
            runtime = null;

            for (IModPlugin p : CatalogPlugin.pluginList()) {
               call(p, "onRuntimeUnavailable", p::onRuntimeUnavailable);
            }

            TrulyEnoughItems.LOGGER.debug("[TEI] JEI runtime {} unavailable", old);
         }

         hiddenRecipes.clear();
         addedRecipes.clear();
         addedDisplays.clear();
         addedCount = 0;
         index = now;
         if (now == RecipeIndex.EMPTY) {
            snap = emptied(snap);
            registrationRemoved.clear();
            RecipeVisibility.clearSession();
            HiddenStacks.clearRuntime();
         } else {
            snap = CatalogPlugin.snapshot();
            if (snap != null && !CatalogPlugin.pluginList().isEmpty()) {
               HiddenStacks.clearRuntime();
               HiddenStacks.setRuntimeRemoved(registrationRemoved, true);
               IJeiRuntime rt = create();
               runtime = rt;

               for (IModPlugin p : CatalogPlugin.pluginList()) {
                  call(p, "onRuntimeAvailable", () -> p.onRuntimeAvailable(rt));
               }
            }
         }
      } else if (index != RecipeIndex.EMPTY && !index.displays().isEmpty()) {
         if (runtime != null) {
            runtime = null;

            for (IModPlugin p : CatalogPlugin.pluginList()) {
               call(p, "onRuntimeUnavailable", p::onRuntimeUnavailable);
            }
         }

         hiddenRecipes.clear();
         addedRecipes.clear();
         addedDisplays.clear();
         addedCount = 0;
         index = IndexManager.get();
         snap = emptied(snap);
      }
   }

   static void beginRegistration() {
      registering = true;
      registrationRemoved.clear();
   }

   static void endRegistration() {
      registering = false;
   }

   static void setRemoved(List<ItemStack> stacks, boolean removed) {
      if (registering) {
         if (removed) {
            registrationRemoved.addAll(stacks);
         } else {
            registrationRemoved.removeIf(s -> stacks.stream().anyMatch(o -> ItemStack.isSameItemSameComponents(o, s)));
         }
      }

      HiddenStacks.setRuntimeRemoved(stacks, removed);
   }

   private static void call(IModPlugin p, String stage, Runnable r) {
      try {
         r.run();
      } catch (Throwable var7) {
         String uid;
         try {
            uid = String.valueOf(p.getPluginUid());
         } catch (Throwable var6) {
            uid = p.getClass().getName();
         }

         TrulyEnoughItems.LOGGER.warn("[TEI] JEI plugin {} failed in {}: {}", uid, stage, var7.toString());
      }
   }

   public static void callStatic(String owner, String method) {
      if (runtime != null) {
         try {
            Method m = Class.forName(owner).getMethod(method);
            m.invoke(null);
            IndexManager.get().search().refreshNames();
         } catch (Throwable var5) {
            Throwable var10000;
            label19: {
               if (var5 instanceof InvocationTargetException ite && ite.getCause() != null) {
                  var10000 = ite.getCause();
                  break label19;
               }

               var10000 = var5;
            }

            Throwable c = var10000;
            TrulyEnoughItems.LOGGER.warn("[TEI] {}.{} failed: {}", owner, method, c.toString());
         }
      }
   }

   private static IJeiRuntime create() {
      IRecipeManager recipes = recipeManager();
      IIngredientManager ingredients = ingredientManager();
      IIngredientFilter filter = ingredientFilter();
      IIngredientListOverlay overlay = listOverlay();
      IBookmarkOverlay bookmarks = bookmarkOverlay();
      IRecipesGui gui = recipesGui();
      Map<String, CatalogProxy.Handler> g = CatalogProxy.handlers();
      g.put("getRecipesGui", (p, a) -> gui);
      g.put("getIngredientFilter", (p, a) -> filter);
      g.put("getIngredientListOverlay", (p, a) -> overlay);
      g.put("getBookmarkOverlay", (p, a) -> bookmarks);
      IJeiGuiRuntime guiRuntime = CatalogProxy.of(IJeiGuiRuntime.class, g);
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("getRecipeManager", (p, a) -> recipes);
      h.put("getGuiRuntime", (p, a) -> guiRuntime);
      h.put("getJeiHelpers", (p, a) -> snap.helpers());
      h.put("getIngredientManager", (p, a) -> ingredients);
      return CatalogProxy.of(IJeiRuntime.class, h);
   }

   private static ResourceLocation uid(Object type) {
      return ((RecipeType)type).getUid();
   }

   @Nullable
   private static CatalogPlugin.CatalogDisplay displayOf(Object recipe) {
      CatalogPlugin.CatalogDisplay d = snap.displayOf().get(recipe);
      return d != null ? d : addedDisplays.get(recipe);
   }

   private static List<Object> recipesOf(ResourceLocation uid) {
      List<Object> out = new ArrayList<>(snap.recipes().getOrDefault(uid, List.of()));
      out.addAll(addedRecipes.getOrDefault(uid, List.of()));
      return out;
   }

   private static boolean isHidden(ResourceLocation uid, Object recipe) {
      if (!RecipeVisibility.isCategoryHidden(uid) && !hiddenRecipes.contains(recipe)) {
         CatalogPlugin.CatalogDisplay d = displayOf(recipe);
         return d != null && !index.isVisible(d);
      } else {
         return true;
      }
   }

   private static boolean matches(ResourceLocation uid, Object recipe, List<IFocus<?>> focuses) {
      if (focuses.isEmpty()) {
         return true;
      } else {
         for (IFocus<?> f : focuses) {
            Object v = f.getTypedValue().getIngredient();
            if (f.getRole() != RecipeIngredientRole.CATALYST) {
               CatalogPlugin.CatalogDisplay d = displayOf(recipe);
               if (d != null && d.hasIngredient(v, f.getRole())) {
                  return true;
               }
            } else if (v instanceof ItemStack st) {
               for (ItemStack c : snap.catalysts().getOrDefault(uid, List.of())) {
                  if (ItemStack.isSameItem(c, st)) {
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }

   private static List<IFocus<?>> focusList(Object arg) {
      List<IFocus<?>> out = new ArrayList<>();
      if (arg instanceof Collection) {
         for (Object o : (Collection)arg) {
            if (o instanceof IFocus<?> f) {
               out.add(f);
            }
         }
      } else if (arg instanceof IFocus<?> f) {
         out.add(f);
      } else if (arg instanceof IFocusGroup g) {
         out.addAll(g.getAllFocuses());
      }

      return out;
   }

   private static IRecipeManager recipeManager() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("createRecipeLookup", (p, a) -> recipeLookup(uid(a[0])));
      h.put("createRecipeCategoryLookup", (p, a) -> categoryLookup());
      h.put("createRecipeCatalystLookup", (p, a) -> catalystLookup(uid(a[0])));
      h.put("getRecipeCategory", (p, a) -> snap.cats().get(uid(a[0])));
      h.put("getRecipeType", (p, a) -> {
         RecipeType<?> t = snap.types().get((ResourceLocation)a[0]);
         if (t != null && a.length > 1 && a[1] instanceof Class<?> cls && !cls.isAssignableFrom(t.getRecipeClass())) {
            t = null;
         }

         return Optional.ofNullable(t);
      });
      h.put("hideRecipes", (p, a) -> {
         setHidden((Collection<?>)a[1], true);
         return null;
      });
      h.put("unhideRecipes", (p, a) -> {
         setHidden((Collection<?>)a[1], false);
         return null;
      });
      h.put("addRecipes", (p, a) -> {
         addRecipes(uid(a[0]), (List<?>)a[1]);
         return null;
      });
      h.put("hideRecipeCategory", (p, a) -> {
         RecipeVisibility.setCategoryHidden(uid(a[0]), true);
         return null;
      });
      h.put("unhideRecipeCategory", (p, a) -> {
         RecipeVisibility.setCategoryHidden(uid(a[0]), false);
         return null;
      });
      return CatalogProxy.of(IRecipeManager.class, h);
   }

   private static void setHidden(Collection<?> recipes, boolean hide) {
      List<TeiDisplay> displays = new ArrayList<>();

      for (Object r : recipes) {
         if (r != null) {
            if (hide) {
               hiddenRecipes.add(r);
            } else {
               hiddenRecipes.remove(r);
            }

            CatalogPlugin.CatalogDisplay d = displayOf(r);
            if (d != null) {
               displays.add(d);
            }
         }
      }

      if (hide) {
         index.hideDisplays(displays);
      } else {
         index.unhideDisplays(displays);
      }
   }

   private static void addRecipes(ResourceLocation uid, List<?> recipes) {
      IRecipeCategory<Object> cat = (IRecipeCategory<Object>)snap.cats().get(uid);
      TeiCategory tc = snap.teiCats().get(uid);
      if (cat != null && tc != null) {
         int base = snap.recipes().getOrDefault(uid, List.of()).size() + 100000;
         List<TeiDisplay> built = new ArrayList<>();
         List<Object> list = addedRecipes.computeIfAbsent(uid, k -> new ArrayList<>());

         for (Object r : recipes) {
            if (r != null) {
               list.add(r);

               try {
                  CatalogPlugin.CatalogDisplay d = CatalogPlugin.buildDisplay(cat, r, tc, uid, base + ++addedCount);
                  if (d != null) {
                     addedDisplays.putIfAbsent(r, d);
                     built.add(d);
                  }
               } catch (Throwable var10) {
                  TrulyEnoughItems.LOGGER.warn("[TEI] JEI category {} failed on a recipe added at runtime: {}", uid, var10.toString());
               }
            }
         }

         index.addDisplays(built);
      } else {
         TrulyEnoughItems.LOGGER.warn("[TEI] JEI plugin added recipes at runtime to unknown category {}", uid);
      }
   }

   private static IRecipeLookup<?> recipeLookup(ResourceLocation uid) {
      boolean[] includeHidden = new boolean[]{false};
      List<IFocus<?>> focuses = new ArrayList<>();
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("includeHidden", (p, a) -> {
         includeHidden[0] = true;
         return p;
      });
      h.put("limitFocus", (p, a) -> {
         focuses.addAll(focusList(a[0]));
         return p;
      });
      h.put("get", (p, a) -> {
         List<Object> out = new ArrayList<>();

         for (Object r : recipesOf(uid)) {
            if ((includeHidden[0] || !isHidden(uid, r)) && matches(uid, r, focuses)) {
               out.add(r);
            }
         }

         return out.stream();
      });
      return CatalogProxy.of(IRecipeLookup.class, h);
   }

   private static IRecipeCategoriesLookup categoryLookup() {
      boolean[] includeHidden = new boolean[]{false};
      List<IFocus<?>> focuses = new ArrayList<>();
      Set<ResourceLocation> limit = new HashSet<>();
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("includeHidden", (p, a) -> {
         includeHidden[0] = true;
         return p;
      });
      h.put("limitFocus", (p, a) -> {
         focuses.addAll(focusList(a[0]));
         return p;
      });
      h.put("limitTypes", (p, a) -> {
         for (Object t : (Collection)a[0]) {
            limit.add(uid(t));
         }

         return p;
      });
      h.put("get", (p, a) -> {
         List<IRecipeCategory<?>> out = new ArrayList<>();

         for (Entry<ResourceLocation, IRecipeCategory<?>> e : snap.cats().entrySet()) {
            ResourceLocation uid = e.getKey();
            if ((limit.isEmpty() || limit.contains(uid)) && (includeHidden[0] || !RecipeVisibility.isCategoryHidden(uid))) {
               boolean any = false;

               for (Object r : recipesOf(uid)) {
                  if ((includeHidden[0] || !isHidden(uid, r)) && matches(uid, r, focuses)) {
                     any = true;
                     break;
                  }
               }

               if (any) {
                  out.add(e.getValue());
               }
            }
         }

         return out.stream();
      });
      return CatalogProxy.of(IRecipeCategoriesLookup.class, h);
   }

   private static IRecipeCatalystLookup catalystLookup(ResourceLocation uid) {
      List<ItemStack> stacks = snap.catalysts().getOrDefault(uid, List.of());
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("includeHidden", (p, a) -> p);
      h.put("get", (p, a) -> {
         if (a.length == 0) {
            return stacks.stream().map(s -> CatalogTransfer.typed(VanillaTypes.ITEM_STACK, s));
         } else {
            return a[0] == VanillaTypes.ITEM_STACK ? stacks.stream() : Stream.empty();
         }
      });
      return CatalogProxy.of(IRecipeCatalystLookup.class, h);
   }

   private static List<ItemStack> listSource() {
      RecipeIndex now = IndexManager.get();
      List<ItemStack> all = now.itemList();
      if (!all.isEmpty()) {
         return all;
      } else {
         List<ItemStack> out = new ArrayList<>();

         for (Item item : BuiltInRegistries.ITEM) {
            if (item != Items.AIR) {
               out.add(new ItemStack(item));
            }
         }

         out.addAll(FluidIngredients.listStacks());
         return out;
      }
   }

   private static List<ItemStack> listedItems() {
      List<ItemStack> all = listSource();
      List<ItemStack> out = new ArrayList<>(all.size());

      for (ItemStack s : all) {
         if (!HiddenStacks.isDisabled(s) && !ModIngredientStacks.isCarrier(s)) {
            out.add(s);
         }
      }

      return out;
   }

   private static List<TeiFluidStack> listedFluids() {
      List<TeiFluidStack> out = new ArrayList<>();

      for (ItemStack s : listSource()) {
         Fluid fluid = FluidIngredients.fluidOf(s);
         if (fluid != null && !HiddenStacks.isDisabled(s)) {
            out.add(new TeiFluidStack(fluid, 1000L));
         }
      }

      return out;
   }

   private static Collection<?> ingredientsOf(Object type) {
      if (type == VanillaTypes.ITEM_STACK) {
         return listedItems();
      } else if (type == Services.PLATFORM.jeiFluidType()) {
         return listedFluids().stream().map(Services.PLATFORM::toJeiFluid).toList();
      } else {
         List<Object> mod = CatalogPlugin.modIngredients.get(type);
         if (mod == null) {
            return List.of();
         } else {
            List<Object> out = new ArrayList<>(mod.size());

            for (Object v : mod) {
               ItemStack c = CatalogPlugin.carrierOf(type, v);
               if (c == null || !HiddenStacks.isDisabled(c)) {
                  out.add(v);
               }
            }

            return out;
         }
      }
   }

   @Nullable
   private static IIngredientType<?> typeOf(Object ingredient) {
      if (ingredient instanceof ItemStack) {
         return VanillaTypes.ITEM_STACK;
      } else if (CatalogFluids.asFluid(ingredient) != null) {
         return Services.PLATFORM.jeiFluidType();
      } else {
         for (Object t : CatalogPlugin.HELPERS.keySet()) {
            if (t instanceof IIngredientType<?> it && it.getIngredientClass().isInstance(ingredient)) {
               return it;
            }
         }

         return null;
      }
   }

   @Nullable
   private static IIngredientType<?> typeOfClass(Class<?> cls) {
      if (ItemStack.class.isAssignableFrom(cls)) {
         return VanillaTypes.ITEM_STACK;
      } else if (Services.PLATFORM.jeiFluidType().getIngredientClass().isAssignableFrom(cls)) {
         return Services.PLATFORM.jeiFluidType();
      } else {
         for (Object t : CatalogPlugin.HELPERS.keySet()) {
            if (t instanceof IIngredientType<?> it && it.getIngredientClass().isAssignableFrom(cls)) {
               return it;
            }
         }

         return null;
      }
   }

   static final IIngredientHelper<ItemStack> ITEM_HELPER = new IIngredientHelper<>() {
      @Override
      public IIngredientType<ItemStack> getIngredientType() {
         return VanillaTypes.ITEM_STACK;
      }

      @Override
      public String getDisplayName(ItemStack stack) {
         return stack.getHoverName().getString();
      }

      @Override
      public String getUniqueId(ItemStack stack, mezz.jei.api.ingredients.subtypes.UidContext context) {
         return CatalogStacks.uid(stack);
      }

      @Override
      public ResourceLocation getResourceLocation(ItemStack stack) {
         return BuiltInRegistries.ITEM.getKey(stack.getItem());
      }

      @Override
      public ItemStack copyIngredient(ItemStack stack) {
         return stack.copy();
      }

      @Override
      public ItemStack normalizeIngredient(ItemStack stack) {
         return stack.copyWithCount(1);
      }

      @Override
      public long getAmount(ItemStack stack) {
         return stack.getCount();
      }

      @Override
      public ItemStack copyWithAmount(ItemStack stack, long amount) {
         return stack.copyWithCount((int)Math.max(0L, Math.min(Integer.MAX_VALUE, amount)));
      }

      @Override
      public ItemStack getCheatItemStack(ItemStack stack) {
         return stack.copy();
      }

      @Override
      public boolean isValidIngredient(ItemStack stack) {
         return !stack.isEmpty();
      }

      @Override
      public Stream<ResourceLocation> getTagStream(ItemStack stack) {
         return stack.getTags().map(net.minecraft.tags.TagKey::location);
      }

      @Override
      public String getErrorInfo(@Nullable ItemStack stack) {
         return stack == null ? "null" : BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount();
      }
   };
   static final IIngredientRenderer<ItemStack> ITEM_RENDERER = new IIngredientRenderer<>() {
      @Override
      public void render(net.minecraft.client.gui.GuiGraphics g, ItemStack stack) {
         if (stack != null && !stack.isEmpty()) {
            g.renderFakeItem(stack, 0, 0);
            g.renderItemDecorations(Minecraft.getInstance().font, stack, 0, 0);
         }
      }

      @Override
      public List<net.minecraft.network.chat.Component> getTooltip(ItemStack stack, net.minecraft.world.item.TooltipFlag flag) {
         Minecraft mc = Minecraft.getInstance();
         return stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, flag);
      }
   };
   @Nullable
   private static volatile IIngredientHelper<?> fluidHelper;
   @Nullable
   private static volatile IIngredientRenderer<?> fluidRenderer;

   private static IIngredientHelper<?> fluidHelper() {
      IIngredientHelper<?> cached = fluidHelper;
      if (cached != null) {
         return cached;
      } else {
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("getIngredientType", (p, a) -> Services.PLATFORM.jeiFluidType());
         h.put("getDisplayName", (p, a) -> {
            TeiFluidStack f = CatalogFluids.asFluid(a[0]);
            return f == null ? "" : f.getHoverName().getString();
         });
         h.put("getUniqueId", (p, a) -> {
            TeiFluidStack f = CatalogFluids.asFluid(a[0]);
            return f == null ? "" : BuiltInRegistries.FLUID.getKey(f.getFluid()) + (f.getComponentsPatch().isEmpty() ? "" : ";" + f.getComponentsPatch());
         });
         h.put("getResourceLocation", (p, a) -> {
            TeiFluidStack f = CatalogFluids.asFluid(a[0]);
            return BuiltInRegistries.FLUID.getKey(f == null ? net.minecraft.world.level.material.Fluids.EMPTY : f.getFluid());
         });
         h.put("copyIngredient", (p, a) -> {
            TeiFluidStack f = CatalogFluids.asFluid(a[0]);
            return f == null ? a[0] : Services.PLATFORM.toJeiFluid(f.copy());
         });
         h.put("getErrorInfo", (p, a) -> String.valueOf(a[0]));
         IIngredientHelper<?> made = CatalogProxy.of(IIngredientHelper.class, h);
         fluidHelper = made;
         return made;
      }
   }

   private static IIngredientRenderer<?> fluidRenderer() {
      IIngredientRenderer<?> cached = fluidRenderer;
      if (cached != null) {
         return cached;
      } else {
         Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
         h.put("render", (p, a) -> {
            TeiFluidStack f = a.length >= 2 ? CatalogFluids.asFluid(a[1]) : null;
            if (f != null && !f.isEmpty() && a[0] instanceof net.minecraft.client.gui.GuiGraphics g) {
               CatalogFluids.drawArea(g, f, 0, 0, 16, 16, 0L);
            }

            return null;
         });
         h.put("getTooltip", (p, a) -> {
            TeiFluidStack f = a.length >= 1 ? CatalogFluids.asFluid(a[0]) : null;
            return f == null ? List.of() : List.of(f.getHoverName());
         });
         IIngredientRenderer<?> made = CatalogProxy.of(IIngredientRenderer.class, h);
         fluidRenderer = made;
         return made;
      }
   }

   static IIngredientManager ingredientManager() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("getAllIngredients", (p, a) -> ingredientsOf(a[0]));
      h.put("getAllTypedIngredients", (p, a) -> ingredientsOf(a[0]).stream().map(v -> CatalogTransfer.typed((IIngredientType<Object>)a[0], v)).toList());
      h.put("getIngredientHelper", (p, a) -> {
         Object type = a[0] instanceof IIngredientType ? a[0] : typeOf(a[0]);
         Object helper = type == null ? null : CatalogPlugin.HELPERS.get(type);
         if (helper != null) {
            return helper;
         } else if (type == VanillaTypes.ITEM_STACK) {
            return ITEM_HELPER;
         } else if (type != null && type == Services.PLATFORM.jeiFluidType()) {
            return fluidHelper();
         } else {
            return CatalogProxy.empty(IIngredientHelper.class);
         }
      });
      h.put("getIngredientRenderer", (p, a) -> {
         Object type = a[0] instanceof IIngredientType ? a[0] : typeOf(a[0]);
         Object renderer = type == null ? null : CatalogPlugin.RENDERERS.get(type);
         if (renderer != null) {
            return renderer;
         } else if (type == VanillaTypes.ITEM_STACK) {
            return ITEM_RENDERER;
         } else if (type != null && type == Services.PLATFORM.jeiFluidType()) {
            return fluidRenderer();
         } else {
            return CatalogProxy.empty(IIngredientRenderer.class);
         }
      });
      h.put("getRegisteredIngredientTypes", (p, a) -> {
         List<Object> types = new ArrayList<>(List.of(VanillaTypes.ITEM_STACK, Services.PLATFORM.jeiFluidType()));

         for (Object t : CatalogPlugin.HELPERS.keySet()) {
            if (!types.contains(t)) {
               types.add(t);
            }
         }

         return types;
      });
      h.put("getIngredientType", (p, a) -> typeOf(a[0]));
      h.put("getIngredientTypeChecked", (p, a) -> Optional.ofNullable(a[0] instanceof Class<?> c ? typeOfClass(c) : typeOf(a[0])));
      h.put(
         "createTypedIngredient",
         (p, a) -> a.length >= 2 && a[0] instanceof IIngredientType t && a[1] != null ? Optional.of(CatalogTransfer.typed(t, a[1])) : Optional.empty()
      );
      h.put("normalizeTypedIngredient", (p, a) -> a[0]);
      h.put("getClickableIngredientFactory", (p, a) -> CatalogScreens.FACTORY);
      h.put(
         "createClickableIngredient",
         (p, a) -> a.length >= 3 && a[0] instanceof IIngredientType t && a[1] != null && a[2] instanceof Rect2i area
               ? Optional.of(CatalogScreens.clickable(CatalogTransfer.typed(t, a[1]), area))
               : Optional.empty()
      );
      h.put("removeIngredientsAtRuntime", (p, a) -> {
         setRemoved(asStacks(a[0], (Collection<?>)a[1]), true);
         return null;
      });
      h.put("addIngredientsAtRuntime", (p, a) -> {
         setRemoved(asStacks(a[0], (Collection<?>)a[1]), false);
         return null;
      });
      h.put("refreshIngredientsAtRuntime", (p, a) -> null);
      h.put("registerIngredientListener", (p, a) -> null);
      h.put("getIngredientAliases", (p, a) -> List.of());
      return CatalogProxy.of(IIngredientManager.class, h);
   }

   private static double[] mouse() {
      Minecraft mc = Minecraft.getInstance();
      double mx = mc.mouseHandler.xpos() * (double)mc.getWindow().getGuiScaledWidth() / (double)Math.max(1, mc.getWindow().getScreenWidth());
      double my = mc.mouseHandler.ypos() * (double)mc.getWindow().getGuiScaledHeight() / (double)Math.max(1, mc.getWindow().getScreenHeight());
      return new double[]{mx, my};
   }

   @Nullable
   private static ItemStack listStackUnderMouse(boolean favorites) {
      double[] m = mouse();
      Favorites.Entry e = ItemListOverlay.INSTANCE.hovered(m[0], m[1]);
      if (e != null && e.stack() != null && !e.stack().isEmpty()) {
         return ItemListOverlay.INSTANCE.isOverFavorites(m[0], m[1]) != favorites ? null : e.stack();
      } else {
         return null;
      }
   }

   private static List<ItemStack> filteredItems() {
      List<ItemStack> all = index.itemList();
      String q = ItemListOverlay.INSTANCE.searchText();
      List<ItemStack> out = new ArrayList<>();
      if (q != null && !q.isBlank()) {
         for (int i : index.search().query(q)) {
            if (i >= 0 && i < all.size()) {
               ItemStack s = all.get(i);
               if (!ItemListOverlay.isHiddenStack(s) && !ModIngredientStacks.isCarrier(s)) {
                  out.add(s);
               }
            }
         }

         return out;
      } else {
         for (ItemStack s : all) {
            if (!ItemListOverlay.isHiddenStack(s) && !ModIngredientStacks.isCarrier(s)) {
               out.add(s);
            }
         }

         return out;
      }
   }

   private static IIngredientFilter ingredientFilter() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("setFilterText", (p, a) -> {
         ItemListOverlay.INSTANCE.setSearchText(String.valueOf(a[0]));
         return null;
      });
      h.put("getFilterText", (p, a) -> ItemListOverlay.INSTANCE.searchText());
      h.put("getFilteredIngredients", (p, a) -> a[0] == VanillaTypes.ITEM_STACK ? filteredItems() : List.of());
      return CatalogProxy.of(IIngredientFilter.class, h);
   }

   private static Object underMouse(boolean favorites, Object[] a) {
      ItemStack s = listStackUnderMouse(favorites);
      ModIngredientStacks.Entry mod = s == null ? null : ModIngredientStacks.entry(s);
      if (mod != null) {
         if (a.length == 0) {
            return mod.type() instanceof IIngredientType t ? Optional.of(CatalogTransfer.typed(t, mod.ingredient())) : Optional.empty();
         } else {
            return a[0] == mod.type() ? mod.ingredient() : null;
         }
      } else if (a.length == 0) {
         return s == null ? Optional.empty() : Optional.of(CatalogTransfer.typed(VanillaTypes.ITEM_STACK, s));
      } else {
         return s != null && a[0] == VanillaTypes.ITEM_STACK ? s : null;
      }
   }

   static List<ItemStack> asStacks(Object type, Collection<?> ingredients) {
      List<ItemStack> out = new ArrayList<>();

      for (Object v : ingredients) {
         if (v != null) {
            if (v instanceof ItemStack s) {
               out.add(s);
            } else {
               TeiFluidStack c = CatalogFluids.asFluid(v);
               if (c != null) {
                  if (!c.isEmpty()) {
                     out.add(FluidIngredients.stack(c.getFluid()));
                  }
               } else {
                  ItemStack cx = CatalogPlugin.carrierOf(type, v);
                  if (cx != null) {
                     out.add(cx);
                  }
               }
            }
         }
      }

      return out;
   }

   private static IIngredientListOverlay listOverlay() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("getIngredientUnderMouse", (p, a) -> underMouse(false, a));
      h.put("isListDisplayed", (p, a) -> {
         Minecraft mc = Minecraft.getInstance();
         return ItemListOverlay.supports(mc.screen);
      });
      h.put("hasKeyboardFocus", (p, a) -> ItemListOverlay.INSTANCE.searchFocused());
      h.put("getVisibleIngredients", (p, a) -> a[0] == VanillaTypes.ITEM_STACK ? filteredItems() : List.of());
      return CatalogProxy.of(IIngredientListOverlay.class, h);
   }

   private static IBookmarkOverlay bookmarkOverlay() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("getIngredientUnderMouse", (p, a) -> underMouse(true, a));
      return new mezz.jei.gui.overlay.bookmarks.BookmarkOverlay(CatalogProxy.of(IBookmarkOverlay.class, h));
   }

   private static boolean show(List<IFocus<?>> focuses) {
      for (IFocus<?> f : focuses) {
         Object v = f.getTypedValue().getIngredient();
         ItemStack carrier = CatalogPlugin.carrierOf(f.getTypedValue().getType(), v);
         ItemStack var10000;
         if (carrier != null) {
            var10000 = carrier;
         } else if (v instanceof ItemStack s) {
            var10000 = s;
         } else {
            TeiFluidStack var8 = CatalogFluids.asFluid(v);
            var10000 = var8 != null && !var8.isEmpty() ? FluidIngredients.stack(var8.getFluid()) : ItemStack.EMPTY;
         }

         ItemStack stack = var10000;
         if (!stack.isEmpty() && RecipeScreen.open(stack, f.getRole() != RecipeIngredientRole.OUTPUT)) {
            return true;
         }
      }

      return false;
   }

   static boolean opensNothing(Runnable click) {
      showMissed = false;
      click.run();
      return showMissed;
   }

   private static IRecipesGui recipesGui() {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("show", (p, a) -> {
         showMissed = !show(focusList(a[0]));
         return null;
      });
      h.put("showTypes", (p, a) -> {
         showMissed = true;
         for (Object t : (List)a[0]) {
            TeiCategory c = index.category(uid(t));
            if (c != null && RecipeScreen.openCategory(c)) {
               showMissed = false;
               break;
            }
         }

         return null;
      });
      h.put("showRecipes", (p, a) -> {
         IRecipeCategory<?> cat = (IRecipeCategory<?>)a[0];
         ResourceLocation uid = cat.getRecipeType().getUid();
         List<TeiDisplay> list = new ArrayList<>();

         for (Object r : (List)a[1]) {
            CatalogPlugin.CatalogDisplay d = displayOf(r);
            if (d != null) {
               list.add(d);
            }
         }

         if (!list.isEmpty()) {
            showMissed = !RecipeScreen.openDisplays(list);
         } else {
            TeiCategory c = index.category(uid);
            showMissed = c == null || !RecipeScreen.openCategory(c);
         }

         return null;
      });
      h.put("getParentScreen", (p, a) -> Optional.empty());
      h.put("getIngredientUnderMouse", (p, a) -> Optional.empty());
      return CatalogProxy.of(IRecipesGui.class, h);
   }

   static <V> IFocus<V> focus(RecipeIngredientRole role, ITypedIngredient<V> typed) {
      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("getTypedValue", (p, a) -> typed);
      h.put("getRole", (p, a) -> role);
      h.put("checkedCast", (p, a) -> typed.getType() == a[0] ? Optional.of(p) : Optional.empty());
      return CatalogProxy.of(IFocus.class, h);
   }

   static IFocusGroup focusGroup(Collection<?> focuses) {
      List<IFocus<?>> list = new ArrayList<>();

      for (Object o : focuses) {
         if (o instanceof IFocus<?> f) {
            list.add(f);
         }
      }

      Map<String, CatalogProxy.Handler> h = CatalogProxy.handlers();
      h.put("isEmpty", (p, a) -> list.isEmpty());
      h.put("getAllFocuses", (p, a) -> List.copyOf(list));
      h.put("getFocuses", (p, a) -> {
         Stream<IFocus<?>> s = list.stream();

         for (Object arg : a) {
            if (arg instanceof RecipeIngredientRole r) {
               s = s.filter(fx -> fx.getRole() == r);
            } else if (arg instanceof IIngredientType<?> t) {
               s = s.filter(fx -> fx.getTypedValue().getType() == t);
            }
         }

         return s;
      });
      return CatalogProxy.of(IFocusGroup.class, h);
   }

   static Map<String, CatalogProxy.Handler> focusFactoryHandlers() {
      Map<String, CatalogProxy.Handler> h = new HashMap<>();
      h.put("getEmptyFocusGroup", (p, a) -> focusGroup(List.of()));
      h.put("createFocusGroup", (p, a) -> focusGroup((Collection<?>)a[0]));
      h.put("createFocus", (p, a) -> {
         RecipeIngredientRole role = (RecipeIngredientRole)a[0];
         if (a.length == 2) {
            return focus(role, (ITypedIngredient)a[1]);
         } else {
            IIngredientType<Object> type = (IIngredientType<Object>)a[1];
            return focus(role, CatalogTransfer.typed(type, a[2]));
         }
      });
      return h;
   }
}
