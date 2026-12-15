package dev.lorp.tei.plugin.external;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.lorp.tei.lootview.display.IMouseEvents;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeDecorator;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.FluidEmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.TankWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.FluidAmounts;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.fluid.TeiFluidStack;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

final class WidgetDisplay implements TeiDisplay {
   private static final Map<Class<?>, Boolean> PLAIN_SLOT_CLASSES = new ConcurrentHashMap<>();
   private final EmiRecipe recipe;
   private final TeiCategory category;
   private final ResourceLocation id;
   private final int width;
   private final int naturalHeight;
   private int height;
   /** The recipe draws past a shortened height (e.g. an LDLib2 UI sized to the full display): keep it whole, scaled. */
   private boolean fullHeight;
   /**
    * LDLib2's ModularUIEMIRecipe keeps its UI in a cache that drops (and tears down, onRemoved) an entry 10 s after the
    * last lookup. EMI asks for widgets every time it shows a page; TEI builds them once, so it kept drawing a UI LDLib2
    * had already closed: multiblock scenes, names and slot lists came out empty. The getter is looked up again before
    * each draw, which keeps the entry alive while shown and rebuilds the widgets when LDLib2 hands out a new UI.
    */
   @Nullable
   private java.lang.reflect.Method uiGetter;
   private boolean uiGetterResolved;
   @Nullable
   private Object builtUi;
   /** The LDLib2 UI was rebuilt from scratch on the render thread (the first one may come from the indexer). */
   private boolean freshUi;
   private final List<EmiRecipeDecorator> decorators;
   private final List<Widget> widgets = new ArrayList<>();
   private final List<TeiSlot> all = new ArrayList<>();
   private final List<TeiSlot> visible = new ArrayList<>();
   private final Map<TeiSlot, SlotWidget> slotOf = new IdentityHashMap<>();
   private final Map<Widget, Boolean> teiDrawn = new IdentityHashMap<>();
   private final Map<Widget, Boolean> broken = new IdentityHashMap<>();
   private boolean tree;
   private static final Map<Class<?>, Boolean> PLAIN_RENDER_CLASSES = new ConcurrentHashMap<>();
   private int cachedX = Integer.MIN_VALUE;
   private int cachedY = Integer.MIN_VALUE;
   private long cachedAt;
   private WidgetTooltipImage.Parts cached = WidgetTooltipImage.Parts.EMPTY;

   EmiRecipe emiRecipe() {
      return this.recipe;
   }

   /** The EMI recipe a TEI display stands for, when it is one. */
   @org.jetbrains.annotations.Nullable
   public static EmiRecipe emiRecipeOf(@org.jetbrains.annotations.Nullable dev.lorp.tei.api.TeiDisplay d) {
      return d instanceof WidgetDisplay ed ? ed.recipe : null;
   }

   @Override
   public net.minecraft.world.item.crafting.RecipeHolder<?> backingRecipe() {
      try {
         return this.recipe.getBackingRecipe();
      } catch (Throwable t) {
         return null;
      }
   }

   List<Widget> emiWidgets() {
      return this.widgets;
   }

   WidgetDisplay(EmiRecipe recipe, TeiCategory category, ResourceLocation id, List<EmiRecipeDecorator> decorators) {
      this.recipe = recipe;
      this.category = category;
      this.id = id;

      int w;
      int h;
      try {
         w = recipe.getDisplayWidth();
         h = recipe.getDisplayHeight();
      } catch (Throwable var10) {
         w = 150;
         h = 60;
      }

      this.width = Math.max(1, w);
      this.naturalHeight = Math.max(1, h);
      this.decorators = decorators;

      boolean supportsTree;
      try {
         supportsTree = recipe.supportsRecipeTree();
      } catch (Throwable var9) {
         supportsTree = false;
      }

      this.tree = supportsTree;
      this.build(this.currentHeight());
      if (!this.tree && category == dev.lorp.tei.plugin.vanilla.VanillaPlugin.CRAFTING && this.hasRole(TeiSlot.Role.INPUT) && this.hasRole(TeiSlot.Role.OUTPUT)) {
         // Mods split one crafting recipe into lookup copies (Sophisticated Storage: one indexes only the inputs, one
         // only the output) and EMI's default then says "no tree", or they turn it off outright. On the crafting grid the
         // slots still show the whole recipe, so it gets the tree and default buttons like any other crafting recipe.
         this.tree = true;
      }
      if (!this.fullHeight && this.height < this.naturalHeight && this.widgetsBottom() > this.height) {
         // Widgets that ignore the holder's height (LDLib2 lays its UI out at getDisplayHeight) would be cut by the frame.
         this.fullHeight = true;
         this.build(this.naturalHeight);
      }
   }

   /** Evicts this recipe's UI from LDLib2's cache, so the next lookup creates a new one. */
   private void dropCachedUi() {
      for (Class<?> c = this.recipe.getClass(); c != null; c = c.getSuperclass()) {
         if (c.getName().equals("com.lowdragmc.lowdraglib2.integration.xei.emi.ModularUIEMIRecipe")) {
            try {
               java.lang.reflect.Field f = c.getDeclaredField("uiCache");
               f.setAccessible(true);
               if (f.get(this.recipe) instanceof com.google.common.cache.Cache<?, ?> cache) {
                  cache.invalidate(this.recipe);
               }
            } catch (Throwable e) {
               TrulyEnoughItems.LOGGER.debug("[TEI] Could not reset the LDLib2 UI of {}", this.id, e);
            }

            return;
         }
      }
   }

   /** The LDLib2 UI this recipe would show now (touching LDLib2's cache), or null for other recipes. */
   @Nullable
   private Object currentUi() {
      if (!this.uiGetterResolved) {
         this.uiGetterResolved = true;

         for (Class<?> c = this.recipe.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().equals("com.lowdragmc.lowdraglib2.integration.xei.emi.ModularUIEMIRecipe")) {
               try {
                  this.uiGetter = c.getMethod("getModularUI");
               } catch (ReflectiveOperationException ignored) {
               }

               break;
            }
         }
      }

      if (this.uiGetter == null) {
         return null;
      }

      try {
         return this.uiGetter.invoke(this.recipe);
      } catch (Throwable e) {
         this.uiGetter = null;
         return null;
      }
   }

   private int widgetsBottom() {
      int bottom = 0;

      for (Widget w : this.widgets) {
         try {
            Bounds b = w.getBounds();
            bottom = Math.max(bottom, b.bottom());
         } catch (Throwable ignored) {
         }
      }

      return bottom;
   }

   private int currentHeight() {
      return this.fullHeight || this.naturalHeight <= 120 ? this.naturalHeight : Math.max(18, Math.min(this.naturalHeight, RecipeScreen.verticalRecipeSpace(this.category)));
   }

   private void build(int buildHeight) {
      this.height = buildHeight;
      this.gridFill = -1;
      this.widgets.clear();
      this.all.clear();
      this.visible.clear();
      this.slotOf.clear();
      this.teiDrawn.clear();
      this.broken.clear();
      final int ww = this.width;
      final int hh = this.height;
      WidgetHolder holder = new WidgetHolder() {
         @Override
         public int getWidth() {
            return ww;
         }

         @Override
         public int getHeight() {
            return hh;
         }

         @Override
         public <T extends Widget> T add(T widget) {
            WidgetDisplay.this.widgets.add(widget);
            return widget;
         }
      };
      boolean ok = true;

      try {
         this.recipe.addWidgets(holder);
         this.builtUi = this.currentUi();
      } catch (Throwable var10) {
         ok = false;
         this.widgets.clear();
         TrulyEnoughItems.LOGGER.debug("[TEI] EMI recipe {} failed to build widgets", this.id, var10);
      }

      if (ok) {
         if (TeiConfig.SHOW_RECIPE_DECORATORS.get()) {
            for (EmiRecipeDecorator d : this.decorators) {
               try {
                  d.decorateRecipe(this.recipe, holder);
               } catch (Throwable var9) {
               }
            }
         }

         this.buildSlots();
         if (this.all.isEmpty()) {
            this.indexSlots();
         }
      } else {
         this.fallbackSlots();
      }
   }

   private void indexSlots() {
      for (EmiIngredient ing : this.safeInputs()) {
         this.addIndexSlot(ing, TeiSlot.Role.INPUT);
      }

      for (EmiIngredient ing : this.safeCatalysts()) {
         this.addIndexSlot(ing, TeiSlot.Role.CATALYST);
      }

      for (EmiStack out : this.safeOutputs()) {
         this.addIndexSlot(out, TeiSlot.Role.OUTPUT);
      }
   }

   private void addIndexSlot(EmiIngredient ing, TeiSlot.Role role) {
      List<ItemStack> items = itemsOf(ing);
      if (!items.isEmpty()) {
         this.all.add(new TeiSlot(-10000, -10000, items, role, false, 0, null, false));
      }
   }

   boolean hasSlots() {
      return !this.all.isEmpty();
   }

   private void buildSlots() {
      List<EmiStack> outputs = this.safeOutputs();
      List<EmiIngredient> catalysts = this.safeCatalysts();
      Iterator var3 = this.widgets.iterator();

      while (true) {
         EmiIngredient ing;
         Bounds b;
         SlotWidget sw;
         while (true) {
            if (!var3.hasNext()) {
               return;
            }

            Widget w = (Widget)var3.next();
            if (w instanceof SlotWidget) {
               sw = (SlotWidget)w;
               try {
                  ing = sw.getStack();
                  b = sw.getBounds();
                  break;
               } catch (Throwable var19) {
               }
            }
         }

         if (ing != null) {
            TeiSlot.Role role = this.role(sw, ing, outputs, catalysts);
            List<ItemStack> items = new ArrayList<>();
            Component note = null;
            boolean onlyItems = true;

            for (EmiStack s : safeStacks(ing)) {
               if (!s.isEmpty()) {
                  ItemStack is = s.getItemStack();
                  if (!is.isEmpty()) {
                     long amount = safeStacks(ing).size() > 1 ? ing.getAmount() : s.getAmount();
                     items.add(is.copyWithCount((int)Math.max(1L, Math.min(2147483647L, amount))));
                  } else {
                     onlyItems = false;
                     if (s instanceof FluidEmiStack) {
                        FluidEmiStack fs = (FluidEmiStack)s;
                        Object amount = fs.getKey();
                        if (amount instanceof Fluid) {
                           Fluid fluid = (Fluid)amount;
                           if (fluid != Fluids.EMPTY) {
                              items.add(FluidIngredients.stack(fluid));
                           }

                           long amountx = ing.getAmount() > 0L ? ing.getAmount() : s.getAmount();
                           if (note == null) {
                              note = Component.translatable(
                                 "tei.jei.fluid", new Object[]{new TeiFluidStack(fluid, 1000L).getHoverName(), FluidAmounts.text(amountx)}
                              );
                           }
                        }
                     }
                  }
               }
            }

            boolean large = b.width() == 26 && b.height() == 26;
            boolean plain = onlyItems && !sw.tei$isCustom() && (large || b.width() == 18 && b.height() == 18) && isPlainSlotClass(sw.getClass());
            TeiSlot index = new TeiSlot(b.x(), b.y(), items, role, large, 0, note, false);
            this.all.add(index);
            if (plain) {
               this.visible.add(index);
               this.slotOf.put(index, sw);
               this.teiDrawn.put(sw, Boolean.TRUE);
            }
         }
      }
   }

   private void fallbackSlots() {
      int x = 0;

      for (EmiIngredient ing : this.safeInputs()) {
         List<ItemStack> items = itemsOf(ing);
         TeiSlot s = TeiSlot.input(x, 0, items);
         this.all.add(s);
         this.visible.add(s);
         x += 18;
      }

      x += 24;

      for (EmiStack out : this.safeOutputs()) {
         TeiSlot s = TeiSlot.output(x, 0, itemsOf(out));
         this.all.add(s);
         this.visible.add(s);
         x += 18;
      }
   }

   private static List<ItemStack> itemsOf(EmiIngredient ing) {
      List<ItemStack> items = new ArrayList<>();

      for (EmiStack s : safeStacks(ing)) {
         ItemStack is = s.getItemStack();
         if (!is.isEmpty()) {
            items.add(is.copy());
         } else {
            Object var6 = s.getKey();
            if (var6 instanceof Fluid) {
               Fluid f = (Fluid)var6;
               if (f != Fluids.EMPTY) {
                  items.add(FluidIngredients.stack(f));
               }
            }
         }
      }

      return items;
   }

   private static List<EmiStack> safeStacks(EmiIngredient ing) {
      try {
         return ing.getEmiStacks();
      } catch (Throwable var2) {
         return List.of();
      }
   }

   private List<EmiStack> safeOutputs() {
      try {
         return this.recipe.getOutputs();
      } catch (Throwable var2) {
         return List.of();
      }
   }

   private List<EmiIngredient> safeInputs() {
      try {
         return this.recipe.getInputs();
      } catch (Throwable var2) {
         return List.of();
      }
   }

   private List<EmiIngredient> safeCatalysts() {
      try {
         return this.recipe.getCatalysts();
      } catch (Throwable var2) {
         return List.of();
      }
   }

   private TeiSlot.Role role(SlotWidget sw, EmiIngredient ing, List<EmiStack> outputs, List<EmiIngredient> catalysts) {
      try {
         if (sw.getRecipe() != null) {
            return TeiSlot.Role.OUTPUT;
         }

         if (sw.tei$isCatalyst()) {
            return TeiSlot.Role.CATALYST;
         }

         for (EmiIngredient i : this.recipe.getInputs()) {
            if (i == ing) {
               return TeiSlot.Role.INPUT;
            }
         }

         for (EmiIngredient c : catalysts) {
            if (c == ing) {
               return TeiSlot.Role.CATALYST;
            }
         }

         for (EmiStack o : outputs) {
            if (o == ing) {
               return TeiSlot.Role.OUTPUT;
            }
         }

         for (EmiStack s : ing.getEmiStacks()) {
            if (!s.isEmpty()) {
               for (EmiStack ox : outputs) {
                  if (exact(ox, s)) {
                     return TeiSlot.Role.OUTPUT;
                  }
               }

               for (EmiIngredient ix : this.recipe.getInputs()) {
                  for (EmiStack is : ix.getEmiStacks()) {
                     if (exact(is, s)) {
                        return TeiSlot.Role.INPUT;
                     }
                  }
               }

               for (EmiStack oxx : outputs) {
                  if (oxx.isEqual(s)) {
                     return TeiSlot.Role.OUTPUT;
                  }
               }

               for (EmiIngredient cx : catalysts) {
                  for (EmiStack cs : cx.getEmiStacks()) {
                     if (cs.isEqual(s)) {
                        return TeiSlot.Role.CATALYST;
                     }
                  }
               }
               break;
            }
         }
      } catch (Throwable var12) {
      }

      return TeiSlot.Role.INPUT;
   }

   private static boolean exact(EmiStack a, EmiStack b) {
      if (!a.isEqual(b)) {
         return false;
      } else {
         ItemStack ia = a.getItemStack();
         ItemStack ib = b.getItemStack();
         return !ia.isEmpty() && !ib.isEmpty() ? ItemStack.isSameItemSameComponents(ia, ib) : Objects.equals(a.getComponentChanges(), b.getComponentChanges());
      }
   }

   private static boolean isEmptyPlainTank(TankWidget tank) {
      try {
         if (!tank.getStack().isEmpty()) {
            return false;
         }
      } catch (Throwable var2) {
         return false;
      }

      return PLAIN_RENDER_CLASSES.computeIfAbsent(tank.getClass(), c -> {
         try {
            return c.getMethod("render", GuiGraphics.class, int.class, int.class, float.class).getDeclaringClass() == SlotWidget.class;
         } catch (Throwable var2x) {
            return false;
         }
      });
   }

   private static boolean isPlainSlotClass(Class<?> cls) {
      return PLAIN_SLOT_CLASSES.computeIfAbsent(cls, c -> {
         try {
            for (String name : new String[]{"render", "drawStack", "drawOverlay"}) {
               Method m = c.getMethod(name, GuiGraphics.class, int.class, int.class, float.class);
               if (m.getDeclaringClass() != SlotWidget.class) {
                  return false;
               }
            }

            return c.getMethod("getStack").getDeclaringClass() == SlotWidget.class;
         } catch (Throwable var6) {
            return false;
         }
      });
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
   public List<TeiSlot> renderSlots() {
      return this.visible;
   }

   @Override
   public int width() {
      return this.width;
   }

   @Override
   public int height() {
      return this.currentHeight();
   }

   @Nullable
   private static List<TeiFluidStack> fluidsOf(EmiIngredient ing) {
      List<TeiFluidStack> out = new ArrayList<>();

      for (EmiStack s : safeStacks(ing)) {
         if (s instanceof FluidEmiStack) {
            Object amount = s.getKey();
            if (amount instanceof Fluid) {
               Fluid f = (Fluid)amount;
               if (f != Fluids.EMPTY) {
                  long amountx = ing.getAmount() > 0L ? ing.getAmount() : s.getAmount();
                  int amt = (int)Math.max(1L, Math.min(2147483647L, amountx));
                  out.add(new TeiFluidStack(BuiltInRegistries.FLUID.wrapAsHolder(f), (long)amt, s.getComponentChanges()));
               }
            }
         }
      }

      return out.isEmpty() ? null : out;
   }

   @Nullable
   @Override
   public List<TeiFluidStack> fluidsAt(int relX, int relY) {
      for (int i = this.widgets.size() - 1; i >= 0; i--) {
         Object var5 = this.widgets.get(i);
         if (var5 instanceof SlotWidget) {
            SlotWidget sw = (SlotWidget)var5;
            if (!this.teiDrawn.containsKey(sw)) {
               try {
                  if (sw.getBounds().contains(relX, relY) && sw.getStack() != null) {
                     return fluidsOf(sw.getStack());
                  }
               } catch (Throwable var6) {
               }
            }
         }
      }

      return null;
   }

   @Override
   public List<List<TeiFluidStack>> fluidInputs() {
      List<List<TeiFluidStack>> out = new ArrayList<>();

      for (EmiIngredient ing : this.safeInputs()) {
         List<TeiFluidStack> f = fluidsOf(ing);
         if (f != null) {
            out.add(f);
         }
      }

      return out;
   }

   @Override
   public boolean catalystMark(TeiSlot slot) {
      SlotWidget sw = this.slotOf.get(slot);
      if (sw == null) {
         return TeiDisplay.super.catalystMark(slot);
      }

      // EMI marks only slots flagged as catalysts; an item merely listed in getCatalysts() (often the machine) is not.
      try {
         return sw.tei$isCatalyst();
      } catch (Throwable e) {
         return true;
      }
   }

   private boolean hasRole(TeiSlot.Role role) {
      for (TeiSlot s : this.slots()) {
         if (s.role() == role) {
            for (net.minecraft.world.item.ItemStack st : s.stacks()) {
               if (!st.isEmpty()) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   @Override
   public boolean usableForRecipeTree() {
      return this.tree;
   }

   private static float delta() {
      try {
         return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
      } catch (Throwable var1) {
         return 0.0F;
      }
   }

   /** Grid cells (bits 0..8) to draw empty, computed once per widget list; -1 = not yet. */
   private int gridFill = -1;

   /**
    * Mod crafting recipes shown in the crafting category often add slots only for the cells they use (Sophisticated
    * Storage's dye and upgrade recipes: two slots in a column). Draw the rest of the 3x3 grid empty, so they read like
    * every other crafting recipe. Only when the inputs already sit on that grid.
    */
   private void drawCraftingGrid(GuiGraphics g, int x, int y) {
      if (this.category != dev.lorp.tei.plugin.vanilla.VanillaPlugin.CRAFTING) {
         return;
      }

      if (this.gridFill < 0) {
         int used = 0;
         boolean ok = true;

         for (Widget w : this.widgets) {
            Bounds b;
            try {
               b = w.getBounds();
            } catch (Throwable t) {
               continue;
            }

            if (b == null || b.width() <= 0 || b.height() <= 0) {
               continue;
            }

            boolean inGrid = b.x() < 54 && b.y() < 54 && b.x() + b.width() > 0 && b.y() + b.height() > 0;
            if (w instanceof SlotWidget && b.width() == 18 && b.height() == 18 && b.x() % 18 == 0 && b.y() % 18 == 0 && b.x() >= 0 && b.y() >= 0
               && b.x() < 54 && b.y() < 54) {
               used |= 1 << (b.y() / 18 * 3 + b.x() / 18);
            } else if (w instanceof SlotWidget && b.width() == 18 && b.height() == 18 && !inGrid) {
               // an 18px slot elsewhere: not a plain 3x3 layout
               ok = false;
            } else if (inGrid) {
               // The arrow, result or anything else of a compact layout sits where the empty cells would go.
               ok = false;
            }
         }

         this.gridFill = ok && used != 0 ? ~used & 511 : 0;
      }

      if (this.gridFill != 0) {
         for (int i = 0; i < 9; i++) {
            if ((this.gridFill & 1 << i) != 0) {
               TeiDraw.slot(g, x + i % 3 * 18, y + i / 3 * 18, 18);
            }
         }
      }
   }

   @Override
   public void render(GuiGraphics g, Font font, int x, int y, int mx, int my, long tick) {
      int want = this.currentHeight();
      if (want != this.height) {
         this.build(want);
         this.cachedX = Integer.MIN_VALUE;
      } else {
         Object ui = this.currentUi();
         if (ui != null && !this.freshUi) {
            // MBD2's pattern preview builds its multiblock scene when the UI is created; created during indexing it
            // came out empty. Start over here, on the render thread, the way EMI creates it when a page is shown.
            this.freshUi = true;
            this.dropCachedUi();
            this.build(want);
            this.cachedX = Integer.MIN_VALUE;
         } else if (ui != null && ui != this.builtUi) {
            this.build(want);
            this.cachedX = Integer.MIN_VALUE;
         }
      }

      int rmx = mx - x;
      int rmy = my - y;
      float delta = delta();
      this.drawCraftingGrid(g, x, y);

      for (Widget w : this.widgets) {
         if (!this.broken.containsKey(w)) {
            g.pose().pushPose();
            g.pose().translate((float)x, (float)y, 0.0F);

            try {
               if (this.teiDrawn.containsKey(w)) {
                  ((SlotWidget)w).drawBackground(g, rmx, rmy, delta);
               } else {
                  if (w instanceof TankWidget tank && isEmptyPlainTank(tank)) {
                     tank.drawBackground(g, rmx, rmy, delta);
                     Bounds b = tank.getBounds();
                     TeiDraw.fluidDroplet(g, b.x(), b.y(), b.width(), b.height());
                     g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                     tank.drawStack(g, rmx, rmy, delta);
                     RenderSystem.disableDepthTest();
                     tank.drawOverlay(g, rmx, rmy, delta);
                     continue;
                  }

                  if (w.getClass().getName().equals(LDLIB2_WIDGET)) {
                     // LDLib2 maps its scissor rectangles to the screen itself; TEI's pose-mapped scissor (meant
                     // for its own scaled recipes) moved them a second time, clipping away the name, the parts list
                     // and the multiblock scene.
                     int saved = dev.lorp.tei.client.gui.DisplayRenderer.poseScissor;
                     dev.lorp.tei.client.gui.DisplayRenderer.poseScissor = 0;

                     try {
                        w.render(g, rmx, rmy, delta);
                     } finally {
                        dev.lorp.tei.client.gui.DisplayRenderer.poseScissor = saved;
                     }
                  } else {
                     w.render(g, rmx, rmy, delta);
                  }
               }
            } catch (Throwable var20) {
               this.broken.put(w, Boolean.TRUE);
               TrulyEnoughItems.LOGGER.warn("[TEI] EMI widget {} in {} failed to draw: {}", new Object[]{w.getClass().getName(), this.id, var20.toString()});
            } finally {
               g.pose().popPose();
               g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
         }
      }
   }

   @Override
   public float chance(TeiSlot slot) {
      SlotWidget sw = this.slotOf.get(slot);
      if (sw == null) {
         return 1.0F;
      } else {
         try {
            return sw.getStack().getChance();
         } catch (Throwable var4) {
            return 1.0F;
         }
      }
   }

   @Override
   public List<Component> slotTooltip(TeiSlot slot) {
      SlotWidget sw = this.slotOf.get(slot);
      if (sw == null) {
         return List.of();
      } else {
         try {
            return WidgetTooltipImage.textOnly(sw.tei$slotTooltip());
         } catch (Throwable var4) {
            return List.of();
         }
      }
   }

   private WidgetTooltipImage.Parts tooltipAt(int relX, int relY) {
      long now = System.currentTimeMillis();
      if (relX == this.cachedX && relY == this.cachedY && now - this.cachedAt < 50L) {
         return this.cached;
      } else {
         WidgetTooltipImage.Parts parts = WidgetTooltipImage.Parts.EMPTY;

         for (int i = this.widgets.size() - 1; i >= 0; i--) {
            Widget w = this.widgets.get(i);
            if (!this.teiDrawn.containsKey(w) && !this.broken.containsKey(w)) {
               try {
                  if (w.getBounds().contains(relX, relY)) {
                     List<ClientTooltipComponent> list = w.getTooltip(relX, relY);
                     if (list != null && !list.isEmpty()) {
                        parts = WidgetTooltipImage.split(list);
                        break;
                     }
                  }
               } catch (Throwable var9) {
               }
            }
         }

         this.cachedX = relX;
         this.cachedY = relY;
         this.cachedAt = now;
         this.cached = parts;
         return parts;
      }
   }

   @Override
   public List<Component> tooltip(int relX, int relY) {
      return this.tooltipAt(relX, relY).lines();
   }

   @Override
   public Optional<TooltipComponent> tooltipImage(int relX, int relY) {
      return this.tooltipAt(relX, relY).image();
   }

   private static final String LDLIB2_WIDGET = "com.lowdragmc.lowdraglib2.integration.xei.emi.ModularUIEMIWidget";
   @Nullable
   private static java.lang.reflect.Field ldlibUiField;
   @Nullable
   private static java.lang.reflect.Method ldlibGetWidget;

   /**
    * The GUI listener of an LDLib2 UI embedded in an EMI recipe. EMI never routes input to widgets itself here: LDLib2
    * mixes into EMI's RecipeScreen to pass clicks, releases, drags, scrolls and keys to the UI with screen coordinates.
    * That class does not exist under TEI, so TEI does the same, otherwise buttons, drop-downs and scenes stay dead.
    */
   @Nullable
   private static GuiEventListener ldlibListener(Widget w) {
      if (!w.getClass().getName().equals(LDLIB2_WIDGET)) {
         return null;
      }

      try {
         if (ldlibUiField == null) {
            ldlibUiField = w.getClass().getField("modularUI");
         }

         Object ui = ldlibUiField.get(w);
         if (ui == null) {
            return null;
         }

         if (ldlibGetWidget == null) {
            ldlibGetWidget = ui.getClass().getMethod("getWidget");
         }

         return ldlibGetWidget.invoke(ui) instanceof GuiEventListener l ? l : null;
      } catch (Throwable e) {
         return null;
      }
   }

   /** The mouse in GUI (screen) coordinates, which LDLib2 maps into its UI through the pose it was last drawn with. */
   private static double[] screenMouse() {
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      double x = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
      double y = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
      return new double[]{x, y};
   }

   @Override
   public void mouseReleased(double relX, double relY, int button) {
      double[] m = screenMouse();

      for (Widget w : this.widgets) {
         GuiEventListener l = ldlibListener(w);
         if (l != null) {
            try {
               l.mouseReleased(m[0], m[1], button);
            } catch (Throwable ignored) {
            }
         }
      }
   }

   @Override
   public boolean keyPressed(int key, int scan, int mods) {
      for (Widget w : this.widgets) {
         GuiEventListener l = ldlibListener(w);
         if (l != null) {
            try {
               if (l.keyPressed(key, scan, mods)) {
                  return true;
               }
            } catch (Throwable ignored) {
            }
         }
      }

      return false;
   }

   @Override
   public boolean mouseClicked(double relX, double relY, int button) {
      int rx = (int)Math.floor(relX);
      int ry = (int)Math.floor(relY);

      for (int i = this.widgets.size() - 1; i >= 0; i--) {
         Widget w = this.widgets.get(i);
         GuiEventListener ldlib = ldlibListener(w);
         if (ldlib != null) {
            try {
               if (w.getBounds().contains(rx, ry)) {
                  double[] m = screenMouse();
                  // Claimed even when the UI ignores it, so the release and drags come back to this display.
                  ldlib.mouseClicked(m[0], m[1], button);
                  this.cachedX = Integer.MIN_VALUE;
                  return true;
               }
            } catch (Throwable ignored) {
            }
         }
      }

      for (int i = this.widgets.size() - 1; i >= 0; i--) {
         Widget w = this.widgets.get(i);
         if (!this.teiDrawn.containsKey(w) && !this.broken.containsKey(w)) {
            try {
               if (w.getBounds().contains(rx, ry)) {
                  if (w instanceof SlotWidget sw) {
                     if (button != 0 && button != 1) {
                        return false;
                     }

                     for (TeiSlot s : this.all) {
                        if (s.x() == sw.getBounds().x() && s.y() == sw.getBounds().y() && !s.stacks().isEmpty()) {
                           RecipeScreen.open(s.stacks().getFirst().copyWithCount(1), button == 1);
                           return true;
                        }
                     }

                     return false;
                  }

                  if (w.mouseClicked(rx, ry, button)) {
                     this.cachedX = Integer.MIN_VALUE;
                     return true;
                  }
               }
            } catch (Throwable var13) {
            }
         }
      }

      return false;
   }

   @Override
   public boolean mouseScrolled(double relX, double relY, double delta) {
      for (int i = this.widgets.size() - 1; i >= 0; i--) {
         Widget w = this.widgets.get(i);
         GuiEventListener ldlib = ldlibListener(w);
         if (ldlib != null) {
            try {
               if (w.getBounds().contains((int)Math.floor(relX), (int)Math.floor(relY))) {
                  double[] m = screenMouse();
                  if (ldlib.mouseScrolled(m[0], m[1], 0.0, delta)) {
                     this.cachedX = Integer.MIN_VALUE;
                  }

                  // The UI owns the wheel over it (zooming a scene must not also flip recipe pages).
                  return true;
               }
            } catch (Throwable ignored) {
            }

            continue;
         }

         if (!this.broken.containsKey(w)) {
            try {
               if (w instanceof IMouseEvents m) {
                  if (m.onMouseScrolled(relX, relY, delta)) {
                     this.cachedX = Integer.MIN_VALUE;
                     return true;
                  }
               } else if (w instanceof GuiEventListener l
                  && w.getBounds().contains((int)Math.floor(relX), (int)Math.floor(relY))
                  && l.mouseScrolled(relX, relY, 0.0, delta)) {
                  this.cachedX = Integer.MIN_VALUE;
                  return true;
               }
            } catch (Throwable var11) {
            }
         }
      }

      return false;
   }

   @Override
   public void mouseDragged(double relX, double relY, int button, double dx, double dy) {
      for (int i = this.widgets.size() - 1; i >= 0; i--) {
         Widget w = this.widgets.get(i);
         GuiEventListener ldlib = ldlibListener(w);
         if (ldlib != null) {
            try {
               double[] m = screenMouse();
               ldlib.mouseDragged(m[0], m[1], button, dx, dy);
               this.cachedX = Integer.MIN_VALUE;
            } catch (Throwable ignored) {
            }

            continue;
         }

         if (!this.broken.containsKey(w)) {
            try {
               if (w instanceof IMouseEvents m) {
                  if (m.onMouseDragged(relX, relY, button, dx, dy)) {
                     this.cachedX = Integer.MIN_VALUE;
                     return;
                  }
               } else if (w instanceof GuiEventListener l && l.mouseDragged(relX, relY, button, dx, dy)) {
                  this.cachedX = Integer.MIN_VALUE;
                  return;
               }
            } catch (Throwable var14) {
            }
         }
      }
   }
}
