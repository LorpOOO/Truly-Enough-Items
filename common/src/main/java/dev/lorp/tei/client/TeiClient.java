package dev.lorp.tei.client;

import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.effect.EffectScreens;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.client.gui.PinnedOverlay;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.RecipeTreeScreen;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.client.transfer.RecipeTransfer;
import dev.lorp.tei.compat.ftblibrary.FtbLibraryCompat;
import dev.lorp.tei.compat.ftbquests.FtbQuestsCompat;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeTree;
import dev.lorp.tei.core.SearchIndex;
import dev.lorp.tei.effect.EffectData;
import dev.lorp.tei.loot.LootData;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.external.WidgetPlugin;
import dev.lorp.tei.plugin.external.WidgetTooltipImage;
import dev.lorp.tei.plugin.external.CatalogPlugin;
import dev.lorp.tei.plugin.external.CatalogRuntime;
import dev.lorp.tei.plugin.external.CatalogScreens;
import dev.lorp.tei.structure.StructureData;
import dev.lorp.tei.worldgen.OreData;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class TeiClient {
   public static final List<Class<? extends TooltipComponent>> TOOLTIP_TYPES = List.of(
      TagTooltip.class, RecipeTooltip.class, CostTooltip.class, WidgetTooltipImage.class
   );

   private TeiClient() {
   }

   public static void init() {
      TeiConfig.SPEC.onLoad(TeiGlobalConfig::startup);
      TeiConfig.SPEC.load(Services.PLATFORM.configDir().resolve("tei-client.toml"));
      RecipeTree.defaultRecipe = DefaultRecipes::get;
      LootData.onChange = IndexManager::markDirty;
      dev.lorp.tei.core.StackPool.markOf = TagTooltip::known;
      dev.lorp.tei.api.TeiMenus.onReload = () -> {
         if (net.minecraft.client.Minecraft.getInstance().level != null) {
            IndexManager.markDirtyUnlessUnprepared();
         }
      };
      OreData.onChange = IndexManager::markDirty;
      IndexManager.onSwap(TeiClient::onIndexSwap);
      IndexManager.onSwap(RecipeTreeScreen::onIndexSwap);
      IndexManager.onSwap(CatalogRuntime::onIndexSwap);
      FtbLibraryCompat.init();
   }

   public static void onLoadComplete() {
      FtbQuestsCompat.init();
      CatalogPlugin.viewerPluginMods();
   }

   @Nullable
   public static ClientTooltipComponent tooltipComponent(TooltipComponent data) {
      if (data instanceof TagTooltip t) {
         return new TagTooltip.Client(t);
      } else if (data instanceof RecipeTooltip t) {
         return new RecipeTooltip.Client(t);
      } else if (data instanceof CostTooltip t) {
         return new CostTooltip.Client(t);
      } else {
         return data instanceof WidgetTooltipImage t ? t.client() : null;
      }
   }

   public static List<PreparableReloadListener> reloadListeners() {
      return List.of(
         (ResourceManagerReloadListener)rm -> IndexManager.get().search().refreshNames(),
         (ResourceManagerReloadListener)rm -> SmoothTextures.clear(),
         (ResourceManagerReloadListener)rm -> {
            MobView.load(rm);
            MobIngredients.clear();
         },
         (ResourceManagerReloadListener)rm -> Biomes.clearIcons(),
         (ResourceManagerReloadListener)rm -> {
            dev.lorp.tei.plugin.multiblock.MultiblockScene.releaseAll();
            if (dev.lorp.tei.plugin.multiblock.PatchouliMultiblocks.clearCache() && Minecraft.getInstance().level != null) {
               IndexManager.markDirtyUnlessUnprepared();
            }
         },
         new TeiTags.ExclusionsLoader(),
         new TeiAliases.Loader(),
         new TeiGroups.Loader(),
         new PackData.Loader()
      );
   }

   public static void onRecipesUpdated() {
      IndexManager.onRecipes();
   }

   public static void onTagsUpdated(boolean fromServer) {
      TagTooltip.invalidate();
      SearchIndex.invalidateTagCache();
      try {
         dev.emi.emi.runtime.EmiTagKey.reload();
      } catch (Throwable var2) {
      }

      if (fromServer) {
         IndexManager.markDirty();
      }
   }

   public static void onClientTickEnd() {
      VanillaKeys.tick();
      IndexManager.tick();
      DevAutoTest.tick();
      RecipeSyncWarning.tick();
      LocalServerData.tick();
      TeiBenchmark.tick();
      dev.lorp.tei.plugin.multiblock.MultiblockScene.releaseUnused();
      FtbQuestsCompat.tick();
      FtbLibraryCompat.tick();
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.screen != null) {
         IndexManager.get().search().tickTooltips(2000000L);
      }
   }

   public static void onRenderFrameStart() {
      ScreenTooltips.reset();
      if (TeiBenchmark.ENABLED) {
         TeiBenchmark.onFrameStart();
      }

      IndexManager.frame();
   }

   public static void onLoggingOut() {
      IndexManager.clear();
      dev.lorp.tei.core.StackPool.clear();
      RecipeSyncWarning.onLeave();
      LootData.clear();
      dev.lorp.tei.api.TeiMenus.clear();
      OreData.clear();
      EffectData.clear();
      StructureData.clear();
      ItemListOverlay.INSTANCE.reset();
      Favorites.reset();
      HiddenStacks.reset();
      RecipeTransfer.invalidate();
      Craftables.reset();
      History.clear();
      ModIngredientStacks.clear();
      dev.lorp.tei.core.TreeKey.clear();
      dev.lorp.tei.plugin.external.CatalogPlugin.dropLiveViews();
      RecipeScreen.clearStatics();
      dev.emi.emi.runtime.EmiTagKey.CACHE.clear();
      dev.lorp.tei.api.CategoryIcons.clear();
      TagTooltip.invalidate();
      SmoothTextures.clear();
      dev.lorp.tei.compat.ldlib2.LdLib2Screens.reset();
      dev.lorp.tei.client.gui.PinnedOverlay.INSTANCE.reset();
      ItemListOverlay.resetStatics();
      RecipeScreen.cancelPrewarm();
   }

   public static void onLoggingIn() {
      if (!Minecraft.getInstance().hasSingleplayerServer() && Minecraft.getInstance().level != null) {
         dev.lorp.tei.platform.ClientServices.CLIENT.loadVillagerTrades(Minecraft.getInstance().level.registryAccess());
      }

      IndexManager.onJoin();
      RecipeSyncWarning.onJoin();
   }

   public static void onScreenRenderLast(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
      if (ItemListOverlay.supports(screen)) {
         inScreenSpace(graphics, () -> SmoothTextures.draw(() -> {
            PinnedOverlay.INSTANCE.render(screen, graphics, mouseX, mouseY);
            if (PinnedOverlay.INSTANCE.hoveredStack() == null) {
               ItemListOverlay.INSTANCE.redrawTooltip();
            }
         }));
         ScreenTooltips.replay(graphics, (ScreenTooltips.TooltipInvoker)(Object)graphics);
      }

      ScreenTooltips.reset();
   }

   public static void inScreenSpace(GuiGraphics graphics, Runnable draw) {
      com.mojang.blaze3d.vertex.PoseStack pose = graphics.pose();
      org.joml.Matrix4f p = pose.last().pose();
      org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
      boolean poseOff = (p.properties() & org.joml.Matrix4fc.PROPERTY_IDENTITY) == 0 && !isIdentity(p);
      boolean mvOff = mv.m30() != 0.0F || mv.m31() != 0.0F || mv.m00() != 1.0F || mv.m11() != 1.0F;
      if (!poseOff && !mvOff) {
         draw.run();
         return;
      }

      if (LEAK_LOGGED.add(Minecraft.getInstance().screen == null ? Object.class : Minecraft.getInstance().screen.getClass())) {
         dev.lorp.tei.TrulyEnoughItems.LOGGER.info(
            "[TEI] {} left a render offset (pose {}, {} / model-view {}, {}); TEI draws in screen space",
            Minecraft.getInstance().screen == null ? "?" : Minecraft.getInstance().screen.getClass().getName(), p.m30(), p.m31(), mv.m30(), mv.m31()
         );
      }

      graphics.flush();
      if (mvOff) {
         float z = mv.m32();
         mv.pushMatrix();
         mv.identity().translate(0.0F, 0.0F, z);
         com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
      }

      pose.pushPose();
      pose.last().pose().identity();
      pose.last().normal().identity();

      try {
         draw.run();
      } finally {
         graphics.flush();
         pose.popPose();
         if (mvOff) {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
         }
      }
   }

   private static final java.util.Set<Class<?>> LEAK_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

   private static boolean isIdentity(org.joml.Matrix4f m) {
      return m.m00() == 1.0F && m.m11() == 1.0F && m.m22() == 1.0F && m.m30() == 0.0F && m.m31() == 0.0F && m.m32() == 0.0F
         && m.m01() == 0.0F && m.m10() == 0.0F;
   }

   private static void onIndexSwap() {
      RecipeTransfer.clearCache();
      dev.lorp.tei.plugin.external.CatalogPlugin.dropLiveViews();
      ItemListOverlay.INSTANCE.forgetIndex();
      Craftables.forgetIndex();
      DefaultRecipes.forgetIndex();
      CostTooltip.forgetIndex();
      try {
         dev.lorp.tei.plugin.external.TeiEmiBridge.onIndexSwap();
      } catch (Throwable ignored) {
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         Favorites.ensureLoaded(mc.level.registryAccess());
         History.ensureLoaded(mc.level.registryAccess());
      }

      TeiTags.logNonTagIngredients(IndexManager.get().displays());
      if (mc.screen != null && ItemListOverlay.supports(mc.screen)) {
         ItemListOverlay.INSTANCE.init(mc.screen);
      }
   }

   public static void onScreenInit(Screen screen) {
      if (screen == Minecraft.getInstance().screen) {
         if (ItemListOverlay.supports(screen)) {
            ItemListOverlay.INSTANCE.init(screen);
         }
      }
   }

   public static void onScreenRender(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      ScreenTooltips.overlayStarts();
      inScreenSpace(graphics, () -> SmoothTextures.draw(() -> renderOverlay(screen, graphics, mouseX, mouseY, partialTick)));
   }

   private static void renderOverlay(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      if (ItemListOverlay.supports(screen)) {
         long s = TeiBenchmark.ENABLED ? System.nanoTime() : 0L;
         if (TeiBenchmark.ENABLED) {
            TeiBenchmark.overlaySampling(true);
         }

         ItemListOverlay.INSTANCE.render(graphics, mouseX, mouseY, partialTick);
         if (TeiBenchmark.ENABLED) {
            TeiBenchmark.overlaySampling(false);
            TeiBenchmark.overlay(System.nanoTime() - s);
         }
      }

      if (TeiConfig.DEV_MODE.get() && ItemListOverlay.supports(screen)) {
         int failed = dev.lorp.tei.client.gui.DisplayRenderer.failedCount();
         Component label = failed > 0
            ? Component.translatable("tei.dev_mode.label_errors", failed).withStyle(net.minecraft.ChatFormatting.RED)
            : Component.translatable("tei.dev_mode.label").withStyle(net.minecraft.ChatFormatting.GRAY);
         net.minecraft.client.gui.Font font = Minecraft.getInstance().font;
         int[] at = ItemListOverlay.INSTANCE.devLabelPos(font.width(label), screen.height);
         graphics.drawString(font, label, at[0], at[1], -1, true);
      }

      TeiDraw.renderTruncatedTooltip(graphics, mouseX, mouseY);
      if (screen instanceof AbstractContainerScreen<?> acs && acs.hoveredSlot == null && acs.getMenu().getCarried().isEmpty()) {
         List<Component> lines = CatalogScreens.clickAreaTooltip(acs, (double)mouseX, (double)mouseY);
         if (lines.isEmpty()) {
            lines = VanillaClickAreas.tooltip(acs, (double)mouseX, (double)mouseY);
         }

         if (!lines.isEmpty()) {
            graphics.renderComponentTooltip(Minecraft.getInstance().font, lines, mouseX, mouseY);
         }
      }
   }

   public static boolean onMouseClick(Screen screen, double mouseX, double mouseY, int button) {
      if (ItemListOverlay.supports(screen) && PinnedOverlay.INSTANCE.mouseClicked(mouseX, mouseY, button)) {
         return true;
      } else if (ItemListOverlay.supports(screen) && ItemListOverlay.INSTANCE.mouseClicked(screen, mouseX, mouseY, button)) {
         return true;
      } else if (EffectScreens.onClick(screen, mouseX, mouseY, button)) {
         return true;
      } else {
         if (button == 0 && screen instanceof AbstractContainerScreen<?> acs && acs.hoveredSlot == null && (CatalogScreens.clickArea(acs, mouseX, mouseY) || VanillaClickAreas.click(acs, mouseX, mouseY))) {
            return true;
         }

         return false;
      }
   }

   public static boolean onMouseDrag(Screen screen, double mouseX, double mouseY) {
      return PinnedOverlay.INSTANCE.mouseDragged(mouseX, mouseY)
         ? true
         : ItemListOverlay.supports(screen) && ItemListOverlay.INSTANCE.mouseDragged(mouseX, mouseY);
   }

   public static boolean onMouseRelease(Screen screen, double mouseX, double mouseY, int button) {
      return PinnedOverlay.INSTANCE.mouseReleased()
         ? true
         : ItemListOverlay.supports(screen) && ItemListOverlay.INSTANCE.mouseReleased(screen, mouseX, mouseY, button);
   }

   public static boolean onMouseScroll(Screen screen, double mouseX, double mouseY, double scrollY) {
      return ItemListOverlay.supports(screen) && PinnedOverlay.INSTANCE.mouseScrolled(mouseX, mouseY, scrollY)
         ? true
         : ItemListOverlay.supports(screen) && ItemListOverlay.INSTANCE.mouseScrolled(mouseX, mouseY, scrollY);
   }

   public static boolean onChar(Screen screen, char codePoint, int modifiers) {
      return ItemListOverlay.supports(screen) && ItemListOverlay.INSTANCE.charTyped(codePoint, modifiers);
   }

   public static boolean onKey(Screen screen, int keyCode, int scanCode, int modifiers) {
      if (!ItemListOverlay.supports(screen)) {
         return false;
      } else if (ItemListOverlay.INSTANCE.keyPressed(keyCode, scanCode, modifiers)) {
         return true;
      } else if (isTyping(screen)) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         double mx = mc.mouseHandler.xpos() * (double)mc.getWindow().getGuiScaledWidth() / (double)mc.getWindow().getScreenWidth();
         double my = mc.mouseHandler.ypos() * (double)mc.getWindow().getGuiScaledHeight() / (double)mc.getWindow().getScreenHeight();
         if (TeiKeys.matches(TeiKeys.FAVORITE, keyCode, scanCode)) {
            Favorites.Entry open = ItemListOverlay.INSTANCE.openRecipeAt(mx, my);
            if (open != null && ItemListOverlay.INSTANCE.openRecipeHover() == null) {
               Favorites.remove(open);
               return true;
            }

            if (PinnedOverlay.INSTANCE.hoveredStack() == null && PinnedOverlay.INSTANCE.removeAt(mx, my)) {
               return true;
            }
         }

         if (!(screen instanceof RecipeScreen)) {
            if (TeiKeys.matches(TeiKeys.VIEW_TREE, keyCode, scanCode)) {
               mc.setScreen(new RecipeTreeScreen(screen));
               return true;
            }

            if (TeiKeys.matches(TeiKeys.DISPLAY_ALL_RECIPES, keyCode, scanCode)) {
               List<TeiCategory> cats = IndexManager.get().categories();
               if (!cats.isEmpty() && RecipeScreen.openAll(cats.getFirst())) {
                  return true;
               }
            }
         }

         if (screen instanceof RecipeScreen rs && ItemListOverlay.INSTANCE.hovered(mx, my) == null) {
            boolean recipes = TeiKeys.matches(TeiKeys.SHOW_RECIPES, keyCode, scanCode);
            if ((recipes || TeiKeys.matches(TeiKeys.SHOW_USES, keyCode, scanCode)) && rs.viewHoveredTag(!recipes)) {
               return true;
            }
         }

         Favorites.Entry overlayEntry = ItemListOverlay.INSTANCE.hovered(mx, my);
         if (overlayEntry != null && Favorites.folderOf(overlayEntry.stack()) != null) {
            Favorites.Folder folder = Favorites.folderOf(overlayEntry);
            if (folder != null && TeiKeys.matches(TeiKeys.FAVORITE, keyCode, scanCode)) {
               ItemListOverlay.INSTANCE.pressUnpin(folder);
               return true;
            }

            return false;
         }

         ItemStack pinned = PinnedOverlay.INSTANCE.hoveredStack();
         if (pinned == null) {
            pinned = ItemListOverlay.INSTANCE.openRecipeHover();
         }

         ItemStack stack = pinned != null ? pinned : (overlayEntry != null ? overlayEntry.stack() : hoveredInScreen(screen));
         if ((stack == null || stack.isEmpty())
            && overlayEntry == null
            && screen instanceof RecipeScreen rsx
            && TeiKeys.matches(TeiKeys.FAVORITE, keyCode, scanCode)) {
            TeiDisplay d = rsx.recipeAt(mx, my);
            if (d != null && d.id() != null) {
               RecipeScreen.toggleRecipeBookmark(d);
               return true;
            }
         }

         if (stack != null && !stack.isEmpty()) {
            boolean handled = false;
            if (TeiKeys.matches(TeiKeys.SHOW_RECIPES, keyCode, scanCode)) {
               if (overlayEntry != null && overlayEntry.recipe() != null) {
                  RecipeScreen.openPinned(overlayEntry.recipe(), stack);
               } else {
                  ItemListOverlay.openRecipes(stack, false);
               }

               handled = true;
            } else if (TeiKeys.matches(TeiKeys.SHOW_USES, keyCode, scanCode)) {
               ItemListOverlay.openRecipes(stack, true);
               handled = true;
            } else if (TeiKeys.matches(TeiKeys.FAVORITE, keyCode, scanCode)) {
               if (overlayEntry != null && ItemListOverlay.INSTANCE.isOverFavorites(mx, my)) {
                  Favorites.remove(overlayEntry);
               } else {
                  label147: {
                     if (overlayEntry == null
                        && screen instanceof RecipeScreen rsxx
                        && rsxx.hoveredOutputRecipe() != null
                        && rsxx.hoveredOutputRecipe().id() != null) {
                        Favorites.toggle(new Favorites.Entry(stack, rsxx.hoveredOutputRecipe().id()));
                        break label147;
                     }

                     Favorites.toggle(new Favorites.Entry(stack, null));
                  }
               }

               handled = true;
            }

            return handled;
         } else {
            return false;
         }
      }
   }

   private static boolean isTyping(Screen screen) {
      if (screen.getFocused() instanceof EditBox box && box.isFocused()) {
         return true;
      }

      if (screen instanceof CreativeModeInventoryScreen c && c.searchBox != null && c.searchBox.isFocused()) {
         return true;
      }

      return false;
   }

   @Nullable
   private static ItemStack hoveredInScreen(Screen screen) {
      if (screen instanceof RecipeScreen rs) {
         return rs.hoveredStack();
      } else {
         Minecraft mc = Minecraft.getInstance();
         double mx = mc.mouseHandler.xpos() * (double)mc.getWindow().getGuiScaledWidth() / (double)mc.getWindow().getScreenWidth();
         double my = mc.mouseHandler.ypos() * (double)mc.getWindow().getGuiScaledHeight() / (double)mc.getWindow().getScreenHeight();
         ItemStack clickable = CatalogScreens.ingredientAt(screen, mx, my);
         if (clickable == null || clickable.isEmpty()) {
            clickable = WidgetPlugin.providedStack(screen, (int)mx, (int)my);
         }

         if (clickable != null && !clickable.isEmpty()) {
            return clickable;
         }

         if (screen instanceof AbstractContainerScreen<?> acs) {
            Slot slot = acs.hoveredSlot;
            if (slot != null && slot.hasItem()) {
               return slot.getItem();
            }
         }

         return EffectScreens.hovered(screen, mx, my);
      }
   }
}
