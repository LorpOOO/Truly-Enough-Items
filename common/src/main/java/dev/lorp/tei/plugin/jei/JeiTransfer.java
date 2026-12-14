package dev.lorp.tei.plugin.jei;

import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.transfer.SlotFill;
import dev.lorp.tei.client.transfer.Transfer;
import dev.lorp.tei.client.transfer.TransferHandler;
import dev.lorp.tei.fluid.TeiFluidStack;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

public final class JeiTransfer implements TransferHandler {
   static final JeiTransfer.Helper HELPER = new JeiTransfer.Helper();

   @Nullable
   static JeiTransfer.Source source(TeiDisplay d) {
      JeiTransfer.Source s = JeiAdapterPlugin.jeiSource(d);
      if (s != null) {
         return s;
      } else {
         Object recipe = d;
         ClientLevel level = Minecraft.getInstance().level;
         if (d.id() != null && level != null) {
            RecipeHolder<?> h = (RecipeHolder<?>)level.getRecipeManager().byKey(d.id()).orElse(null);
            if (h != null) {
               recipe = h;
            }
         }

         return new JeiTransfer.Source(recipe, d.category().id(), viewOf(d));
      }
   }

   private static IRecipeSlotsView viewOf(TeiDisplay d) {
      List<IRecipeSlotView> views = new ArrayList<>();

      for (TeiSlot s : d.slots()) {
         RecipeIngredientRole role = switch (s.role()) {
            case INPUT -> RecipeIngredientRole.INPUT;
            case OUTPUT -> RecipeIngredientRole.OUTPUT;
            case CATALYST -> RecipeIngredientRole.CATALYST;
         };
         List<ITypedIngredient<?>> list = new ArrayList<>();

         for (ItemStack st : s.stacks()) {
            if (!ModIngredientStacks.isCarrier(st)) {
               list.add(typed(VanillaTypes.ITEM_STACK, st));
            }
         }

         int off = (s.size() - 16) / 2;
         views.add(slotView(list, role, s.x() + off, s.y() + off));
      }

      for (List<TeiFluidStack> fluids : d.fluidInputs()) {
         List<ITypedIngredient<?>> list = new ArrayList<>();

         for (TeiFluidStack f : fluids) {
            list.add(JeiFluids.typed(f));
         }

         views.add(slotView(list, RecipeIngredientRole.INPUT, Integer.MIN_VALUE, 0));
      }

      return slotsView(views);
   }

   static IRecipeSlotsView slotsView(List<IRecipeSlotView> views) {
      List<IRecipeSlotView> copy = List.copyOf(views);
      return JeiProxy.of(IRecipeSlotsView.class, Map.of("getSlotViews", (p, a) -> copy));
   }

   static IRecipeSlotView slotView(List<ITypedIngredient<?>> ingredients, RecipeIngredientRole role, int x, int y) {
      List<ITypedIngredient<?>> list = List.copyOf(ingredients);
      return JeiProxy.of(
         IRecipeSlotView.class,
         Map.of(
            "getAllIngredients",
            (p, a) -> list.stream(),
            "getAllIngredientsList",
            (p, a) -> list,
            "getDisplayedIngredient",
            (p, a) -> list.isEmpty() ? Optional.empty() : Optional.of(list.get((int)(System.currentTimeMillis() / 1000L % (long)list.size()))),
            "getDisplayedIngredients",
            (p, a) -> list.isEmpty() ? Stream.empty() : Stream.of(list.getFirst()),
            "getTagKey",
            (p, a) -> Optional.empty(),
            "getRole",
            (p, a) -> role,
            "getSlotName",
            (p, a) -> Optional.empty(),
            "drawHighlight",
            (p, a) -> {
               if (x != Integer.MIN_VALUE) {
                  ((GuiGraphics)a[0]).fill(x, y, x + 16, y + 16, (Integer)a[1]);
               }

               return null;
            }
         )
      );
   }

   static <T> ITypedIngredient<T> typed(IIngredientType<T> type, T value) {
      return JeiProxy.of(ITypedIngredient.class, Map.of("getType", (p, a) -> type, "getIngredient", (p, a) -> value, "normalize", (p, a) -> p));
   }

   private static boolean menuMatches(AbstractContainerMenu menu, Class<?> cls, Optional<? extends MenuType<?>> type) {
      if (cls == null || !cls.isInstance(menu)) {
         return false;
      } else if (type == null || type.isEmpty()) {
         return true;
      } else {
         try {
            if (menu.getType() == type.get()) {
               return true;
            }
         } catch (UnsupportedOperationException var4) {
            return false;
         }

         // Wireless terminals subclass the wired menu and bring their own MenuType.
         return menu.getClass() != cls;
      }
   }

   @Override
   public boolean alwaysShows(TeiDisplay display) {
      List<IRecipeTransferHandler<?, ?>> list = JeiHandlers.transfer.getOrDefault(display.category().id(), List.of());
      if (list.isEmpty()) {
         return false;
      } else {
         JeiTransfer.Source src = null;

         for (IRecipeTransferHandler h : list) {
            RecipeType<?> rt = h.getRecipeType();
            if (rt != null) {
               if (src == null) {
                  src = source(display);
               }

               if (src == null) {
                  return false;
               }

               if (rt.getRecipeClass().isInstance(src.recipe())) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   @Nullable
   @Override
   public Transfer find(AbstractContainerScreen<?> screen, TeiDisplay display) {
      if (JeiHandlers.transfer.isEmpty() && JeiHandlers.universal.isEmpty()) {
         return null;
      } else {
         AbstractContainerMenu menu = screen.getMenu();
         JeiTransfer.Source src = null;

         for (IRecipeTransferHandler h : JeiHandlers.transfer.getOrDefault(display.category().id(), List.of())) {
            if (menuMatches(menu, h.getContainerClass(), h.getMenuType())) {
               if (src == null) {
                  src = source(display);
               }

               if (src == null) {
                  return null;
               }

               RecipeType<?> rt = h.getRecipeType();
               if (rt == null || rt.getRecipeClass().isInstance(src.recipe())) {
                  JeiTransfer.Call call = (ctx, doTransfer) -> h.transferRecipe(ctx, doTransfer);
                  if (JeiTransfer.TomsTerminalFix.applies(h)) {
                     call = JeiTransfer.TomsTerminalFix.wrap(call);
                  }

                  JeiTransfer.Bound b = new JeiTransfer.Bound(screen, src, call, rt);
                  if (b.applicable()) {
                     return b;
                  }
               }
            }
         }

         for (IUniversalRecipeTransferHandler u : JeiHandlers.universal) {
            if (menuMatches(menu, u.getContainerClass(), u.getMenuType())) {
               if (src == null) {
                  src = source(display);
               }

               if (src == null) {
                  return null;
               }

               JeiTransfer.Bound b = new JeiTransfer.Bound(
                  screen,
                  src,
                  (ctx, doTransfer) -> u.transferRecipe(
                        ctx.getContainer(), ctx.getRecipe(), ctx.getRecipeSlots(), ctx.getPlayer(), ctx.isMaxTransfer(), doTransfer
                     ),
                  null
               );
               if (b.applicable()) {
                  return b;
               }
            }
         }

         return null;
      }
   }

   static ITooltipBuilder tooltipBuilder(List<Component> out) {
      Map<String, JeiProxy.Handler> h = JeiProxy.handlers();
      h.put("add", (p, a) -> {
         if (a[0] instanceof Component c) {
            out.add(c);
         } else if (a[0] instanceof FormattedText ft) {
            out.add(Component.literal(ft.getString()));
         }

         return null;
      });
      h.put("addAll", (p, a) -> {
         for (Object o : (Collection)a[0]) {
            if (o instanceof Component c) {
               out.add(c);
            } else if (o instanceof FormattedText ft) {
               out.add(Component.literal(ft.getString()));
            }
         }

         return null;
      });
      h.put("getLines", (p, a) -> out);
      return JeiProxy.of(ITooltipBuilder.class, h);
   }

   private static record BasicHandler<C extends AbstractContainerMenu, R>(IRecipeTransferInfo<C, R> info) implements IRecipeTransferHandler<C, R> {
      @Override
      public Class<? extends C> getContainerClass() {
         return this.info.getContainerClass();
      }

      @Override
      public Optional<MenuType<C>> getMenuType() {
         return this.info.getMenuType();
      }

      @Override
      public RecipeType<R> getRecipeType() {
         return this.info.getRecipeType();
      }

      @Nullable
      @Override
      public IRecipeTransferError transferRecipe(C container, R recipe, IRecipeSlotsView view, Player player, boolean maxTransfer, boolean doTransfer) {
         if (!this.info.canHandle(container, recipe)) {
            IRecipeTransferError e = this.info.getHandlingError(container, recipe);
            return e != null ? e : JeiTransfer.HELPER.createInternalError();
         } else {
            List<Slot> crafting = this.info.getRecipeSlots(container, recipe);
            List<Slot> inventory = this.info.getInventorySlots(container, recipe);
            List<IRecipeSlotView> inputs = view.getSlotViews(RecipeIngredientRole.INPUT);
            List<List<ItemStack>> ingredients = new ArrayList<>();
            List<IRecipeSlotView> itemViews = new ArrayList<>();

            for (IRecipeSlotView v : inputs) {
               List<ItemStack> items = v.getItemStacks().toList();
               if (!items.isEmpty() || v.isEmpty()) {
                  ingredients.add(items);
                  itemViews.add(v);
               }
            }

            if (ingredients.size() > crafting.size()) {
               return JeiTransfer.HELPER.createInternalError();
            } else {
               List<Slot> sources = new ArrayList<>(crafting);
               sources.addAll(inventory);
               List<ItemStack> contents = SlotFill.contents(sources, container);
               List<Boolean> avail = SlotFill.availability(ingredients, contents);
               List<IRecipeSlotView> missing = new ArrayList<>();

               for (int i = 0; i < avail.size(); i++) {
                  if (!avail.get(i)) {
                     missing.add(itemViews.get(i));
                  }
               }

               if (!missing.isEmpty()) {
                  return JeiTransfer.HELPER
                     .createUserErrorForMissingSlots(
                        Component.translatableWithFallback("emi.not_enough_ingredients", "Not enough ingredients to craft"), missing
                     );
               } else {
                  if (doTransfer) {
                     List<ItemStack> stacks = SlotFill.plan(ingredients, sources, crafting, null, ItemStack.EMPTY, maxTransfer ? Integer.MAX_VALUE : 1);
                     if (stacks == null) {
                        return JeiTransfer.HELPER.createInternalError();
                     }

                     SlotFill.fill(container, sources, crafting, null, stacks, Transfer.Destination.NONE);
                  }

                  return null;
               }
            }
         }
      }
   }

   private static record BasicInfo<C extends AbstractContainerMenu, R>(
      Class<? extends C> cls, @Nullable MenuType<C> menuType, RecipeType<R> recipeType, int recipeStart, int recipeCount, int invStart, int invCount
   ) implements IRecipeTransferInfo<C, R> {
      @Override
      public Class<? extends C> getContainerClass() {
         return this.cls;
      }

      @Override
      public Optional<MenuType<C>> getMenuType() {
         return Optional.ofNullable(this.menuType);
      }

      @Override
      public RecipeType<R> getRecipeType() {
         return this.recipeType;
      }

      @Override
      public boolean canHandle(C container, R recipe) {
         return true;
      }

      @Override
      public List<Slot> getRecipeSlots(C container, R recipe) {
         return range(container, this.recipeStart, this.recipeCount);
      }

      @Override
      public List<Slot> getInventorySlots(C container, R recipe) {
         return range(container, this.invStart, this.invCount);
      }

      private static List<Slot> range(AbstractContainerMenu menu, int start, int count) {
         List<Slot> out = new ArrayList<>();

         for (int i = start; i < start + count && i < menu.slots.size(); i++) {
            if (i >= 0) {
               out.add((Slot)menu.slots.get(i));
            }
         }

         return out;
      }
   }

   private static final class Bound implements Transfer {
      final AbstractContainerScreen<?> screen;
      final JeiTransfer.Source src;
      final JeiTransfer.Call call;
      @Nullable
      final RecipeType<?> type;
      @Nullable
      IRecipeTransferError error;
      boolean internal;

      Bound(AbstractContainerScreen<?> screen, JeiTransfer.Source src, JeiTransfer.Call call, @Nullable RecipeType<?> type) {
         this.screen = screen;
         this.src = src;
         this.call = call;
         this.type = type;

         try {
            this.error = call.run(this.context(false), false);
            this.internal = this.error != null && this.error.getType() == IRecipeTransferError.Type.INTERNAL;
         } catch (Throwable var6) {
            this.internal = true;
         }
      }

      boolean applicable() {
         return !this.internal;
      }

      IRecipeTransferContext<Object, AbstractContainerMenu> context(boolean max) {
         Player player = Minecraft.getInstance().player;
         Map<String, JeiProxy.Handler> h = JeiProxy.handlers();
         h.put("getTransferId", (p, a) -> 0);
         h.put("completeRecipeTransfer", (p, a) -> null);
         h.put("getRecipe", (p, a) -> this.src.recipe());
         h.put("getRecipeType", (p, a) -> this.type);
         h.put("getContainer", (p, a) -> this.screen.getMenu());
         h.put("getScreen", (p, a) -> this.screen);
         h.put("getRecipeSlots", (p, a) -> this.src.view());
         h.put("getPlayer", (p, a) -> player);
         h.put("isMaxTransfer", (p, a) -> max);
         return JeiProxy.of(IRecipeTransferContext.class, h);
      }

      @Override
      public boolean canCraft() {
         return this.error == null || this.error.getType().allowsTransfer;
      }

      @Override
      public List<Component> tooltip() {
         if (this.error == null) {
            return List.of();
         } else {
            List<Component> out = new ArrayList<>();

            try {
               this.error.getTooltip(JeiTransfer.tooltipBuilder(out));
            } catch (Throwable var3) {
            }

            return out;
         }
      }

      @Override
      public int buttonColor() {
         if (this.error != null && this.error.getType() == IRecipeTransferError.Type.COSMETIC) {
            int c = this.error.getButtonHighlightColor();
            return c == -2130729728 ? 0 : c;
         } else {
            return 0;
         }
      }

      @Override
      public void renderFeedback(GuiGraphics g, int x, int y, int mx, int my) {
         if (this.error != null) {
            this.error.showError(g, mx, my, this.src.view(), x, y);
         }
      }

      @Override
      public boolean craft(int amount, Transfer.Destination destination) {
         IRecipeTransferError e = this.call.run(this.context(amount > 1), true);
         return e == null || e.getType().allowsTransfer;
      }
   }

   @FunctionalInterface
   private interface Call {
      @Nullable
      IRecipeTransferError run(IRecipeTransferContext<Object, AbstractContainerMenu> var1, boolean var2);
   }

   private static record Error(IRecipeTransferError.Type type, List<Component> lines, Collection<IRecipeSlotView> slots) implements IRecipeTransferError {
      @Override
      public IRecipeTransferError.Type getType() {
         return this.type;
      }

      @Override
      public List<Component> getTooltip() {
         return this.lines;
      }

      @Override
      public void getTooltip(ITooltipBuilder tooltip) {
         tooltip.addAll(this.lines);
      }

      @Override
      public void showError(GuiGraphics g, int mouseX, int mouseY, IRecipeSlotsView view, int recipeX, int recipeY) {
         g.pose().pushPose();
         g.pose().translate((float)recipeX, (float)recipeY, 0.0F);

         for (IRecipeSlotView s : this.slots) {
            s.drawHighlight(g, 1727987712);
         }

         g.pose().popPose();
      }

      @Override
      public int getMissingCountHint() {
         return this.slots.isEmpty() ? -1 : this.slots.size();
      }
   }

   static final class Helper implements IRecipeTransferHandlerHelper {
      @Override
      public IRecipeTransferError createInternalError() {
         return new JeiTransfer.Error(IRecipeTransferError.Type.INTERNAL, List.of(), List.of());
      }

      @Override
      public IRecipeTransferError createUserErrorWithTooltip(Component tooltipMessage) {
         return new JeiTransfer.Error(IRecipeTransferError.Type.USER_FACING, List.of(tooltipMessage.copy().withStyle(ChatFormatting.RED)), List.of());
      }

      @Override
      public IRecipeTransferError createUserErrorForMissingSlots(Component tooltipMessage, Collection<IRecipeSlotView> missingItemSlots) {
         return new JeiTransfer.Error(
            IRecipeTransferError.Type.USER_FACING, List.of(tooltipMessage.copy().withStyle(ChatFormatting.RED)), List.copyOf(missingItemSlots)
         );
      }

      @Override
      public <C extends AbstractContainerMenu, R> IRecipeTransferInfo<C, R> createBasicRecipeTransferInfo(
         Class<? extends C> containerClass,
         @Nullable MenuType<C> menuType,
         RecipeType<R> recipeType,
         int recipeSlotStart,
         int recipeSlotCount,
         int inventorySlotStart,
         int inventorySlotCount
      ) {
         return new JeiTransfer.BasicInfo<>(containerClass, menuType, recipeType, recipeSlotStart, recipeSlotCount, inventorySlotStart, inventorySlotCount);
      }

      @Override
      public <C extends AbstractContainerMenu, R> IRecipeTransferHandler<C, R> createUnregisteredRecipeTransferHandler(IRecipeTransferInfo<C, R> info) {
         return new JeiTransfer.BasicHandler<>(info);
      }

      @Nullable
      @Override
      public <C extends AbstractContainerMenu, R> IRecipeTransferError transferRecipeWithInputAlternatives(
         IRecipeTransferHandler<C, R> handler, IRecipeTransferContext<R, C> context, List<IRecipeSlotsView> inputAlternatives, boolean doTransfer
      ) {
         return handler.transferRecipe(context, doTransfer);
      }

      @Override
      public IRecipeSlotsView createRecipeSlotsView(List<IRecipeSlotView> slotViews) {
         return JeiTransfer.slotsView(slotViews);
      }

      @Override
      public IRecipeSlotView copyWithIngredients(IRecipeSlotView recipeSlot, List<ItemStack> ingredients) {
         List<ITypedIngredient<?>> list = new ArrayList<>();

         for (ItemStack s : ingredients) {
            list.add(JeiTransfer.typed(VanillaTypes.ITEM_STACK, s));
         }

         return JeiTransfer.slotView(list, recipeSlot.getRole(), Integer.MIN_VALUE, 0);
      }

      @Override
      public boolean recipeTransferHasServerSupport() {
         return true;
      }

      @Override
      public Map<Integer, Ingredient> getGuiSlotIndexToIngredientMap(RecipeHolder<CraftingRecipe> holder) {
         CraftingRecipe recipe = (CraftingRecipe)holder.value();
         List<Ingredient> ings = recipe.getIngredients();
         int w = recipe instanceof ShapedRecipe s ? s.getWidth() : 3;
         Map<Integer, Ingredient> out = new LinkedHashMap<>();

         for (int i = 0; i < ings.size(); i++) {
            if (!ings.get(i).isEmpty()) {
               int col = i % w;
               int row = i / w;
               if (col <= 2 && row <= 2) {
                  out.put(row * 3 + col, ings.get(i));
               }
            }
         }

         return out;
      }
   }

   static record Source(Object recipe, ResourceLocation type, IRecipeSlotsView view) {
   }

   static final class TomsTerminalFix {
      private static final String HANDLER = "com.tom.storagemod.jei.CraftingTerminalTransferHandler";

      static boolean applies(Object handler) {
         return handler.getClass().getName().equals("com.tom.storagemod.jei.CraftingTerminalTransferHandler");
      }

      static JeiTransfer.Call wrap(JeiTransfer.Call inner) {
         return (ctx, doTransfer) -> {
            final IRecipeTransferError err = inner.run(ctx, doTransfer);
            if (err == null) {
               return null;
            } else {
               JeiTransfer.Error base = unwrap(err);
               if (base != null && !base.slots().isEmpty()) {
                  List<ItemStack> owned = owned(ctx);
                  List<IRecipeSlotView> still = new ArrayList<>();

                  for (IRecipeSlotView v : base.slots()) {
                     if (!presentIgnoringDamage(v, owned)) {
                        still.add(v);
                     }
                  }

                  if (still.size() == base.slots().size()) {
                     return err;
                  } else if (still.isEmpty()) {
                     return null;
                  } else {
                     final JeiTransfer.Error fixed = new JeiTransfer.Error(base.type(), base.lines(), List.copyOf(still));
                     return (IRecipeTransferError)(err == base ? fixed : new IRecipeTransferError() {
                        @Override
                        public IRecipeTransferError.Type getType() {
                           return err.getType();
                        }

                        @Override
                        public void showError(GuiGraphics g, int mx, int my, IRecipeSlotsView view, int rx, int ry) {
                           fixed.showError(g, mx, my, view, rx, ry);
                        }

                        @Override
                        public void getTooltip(ITooltipBuilder tooltip) {
                           fixed.getTooltip(tooltip);
                        }

                        @Override
                        public int getMissingCountHint() {
                           return fixed.getMissingCountHint();
                        }
                     });
                  }
               } else {
                  return err;
               }
            }
         };
      }

      @Nullable
      private static JeiTransfer.Error unwrap(IRecipeTransferError err) {
         if (err instanceof JeiTransfer.Error) {
            return (JeiTransfer.Error)err;
         } else {
            try {
               Field f = err.getClass().getDeclaredField("parent");
               f.setAccessible(true);
               return f.get(err) instanceof JeiTransfer.Error e ? e : null;
            } catch (Throwable var4) {
               return null;
            }
         }
      }

      private static List<ItemStack> owned(IRecipeTransferContext<Object, AbstractContainerMenu> ctx) {
         List<ItemStack> out = new ArrayList<>();
         Player player = ctx.getPlayer();
         if (player != null) {
            for (ItemStack st : player.getInventory().items) {
               if (!st.isEmpty()) {
                  out.add(st);
               }
            }
         }

         try {
            Object stored = ctx.getContainer().getClass().getMethod("getStoredItems").invoke(ctx.getContainer());
            if (stored instanceof Iterable) {
               for (Object o : (Iterable)stored) {
                  Object stx = o.getClass().getMethod("getStack").invoke(o);
                  if (stx instanceof ItemStack) {
                     ItemStack s = (ItemStack)stx;
                     if (!s.isEmpty()) {
                        out.add(s);
                     }
                  }
               }
            }
         } catch (Throwable var9) {
         }

         return out;
      }

      private static boolean presentIgnoringDamage(IRecipeSlotView v, List<ItemStack> owned) {
         for (ItemStack want : v.getIngredients(VanillaTypes.ITEM_STACK).toList()) {
            if (want.isDamageableItem()) {
               for (ItemStack have : owned) {
                  if (ItemStack.isSameItem(want, have)) {
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }
}
