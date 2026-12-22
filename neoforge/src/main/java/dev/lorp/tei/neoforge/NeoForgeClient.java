package dev.lorp.tei.neoforge;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.TeiBenchmark;
import dev.lorp.tei.client.TeiClient;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.TooltipHandler;
import dev.lorp.tei.client.ViewerWarningFilter;
import dev.lorp.tei.client.effect.EffectScreens;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.client.gui.PackConfigScreen;
import dev.lorp.tei.client.transfer.CraftBinds;
import dev.lorp.tei.client.transfer.RecipeTransfer;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.platform.Services;
import dev.lorp.tei.plugin.kubejs.KubeJsGroups;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.GatherEffectScreenTooltipsEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent.UpdateCause;

public final class NeoForgeClient {
   private NeoForgeClient() {
   }

   static void init(IEventBus modBus, ModContainer container) {
      TeiClient.init();
      container.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory)(c, parent) -> new PackConfigScreen(parent));
      modBus.addListener((RegisterClientReloadListenersEvent e) -> TeiClient.reloadListeners().forEach(e::registerReloadListener));
      modBus.addListener((ModelEvent.RegisterAdditional e) -> TeiTags.registerModels(id -> e.register(ModelResourceLocation.standalone(id))));
      modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> {
         for (Class<? extends TooltipComponent> type : TeiClient.TOOLTIP_TYPES) {
            register(e, type);
         }
      });
      modBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) -> NeoForgeKeys.register(e));
      modBus.addListener((FMLLoadCompleteEvent e) -> e.enqueueWork(TeiClient::onLoadComplete));
      IEventBus bus = NeoForge.EVENT_BUS;
      bus.addListener((RecipesUpdatedEvent e) -> TeiClient.onRecipesUpdated());
      bus.addListener((TagsUpdatedEvent e) -> {
         if (e.getUpdateCause() == UpdateCause.CLIENT_PACKET_RECEIVED) {
            ClientVillagerTrades.onServerTags(e.getRegistryAccess());
         }

         TeiClient.onTagsUpdated(e.getUpdateCause() == UpdateCause.CLIENT_PACKET_RECEIVED);
      });
      bus.addListener((ClientTickEvent.Post e) -> TeiClient.onClientTickEnd());
      bus.addListener((RenderFrameEvent.Pre e) -> TeiClient.onRenderFrameStart());
      if (TeiBenchmark.ENABLED) {
         bus.addListener(EventPriority.HIGHEST, (ScreenEvent.Render.Pre e) -> TeiBenchmark.onRenderPre());
         bus.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> TeiBenchmark.onRenderPost());
      }

      bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> TeiClient.onLoggingOut());
      bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> TeiClient.onLoggingIn());
      bus.addListener((ItemTooltipEvent e) -> TooltipHandler.onTooltip(e.getItemStack(), e.getToolTip(), e.getEntity() != null));
      bus.addListener((ClientChatReceivedEvent e) -> {
         if (ViewerWarningFilter.isViewerWarning(e.getMessage())) {
            e.setCanceled(true);
         }
      });
      bus.addListener((ScreenEvent.Opening e) -> RecipeTransfer.onOpening(e.getCurrentScreen(), e.getNewScreen()));
      bus.addListener((ScreenEvent.Init.Post e) -> {
         if (e.getScreen() == Minecraft.getInstance().screen) {
            ClassPreloader.start();
            TeiClient.onScreenInit(e.getScreen());
         }
      });
      bus.addListener((ScreenEvent.Render.Post e) -> TeiClient.onScreenRender(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), e.getPartialTick()));
      bus.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> TeiClient.onScreenRenderLast(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
      bus.addListener(EventPriority.HIGH, (ScreenEvent.MouseButtonPressed.Pre e) -> {
         if (CraftBinds.onMouse(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton())) {
            e.setCanceled(true);
         }
      });
      bus.addListener(EventPriority.HIGH, (ScreenEvent.KeyPressed.Pre e) -> {
         if (CraftBinds.onKey(e.getScreen(), e.getKeyCode(), e.getScanCode())) {
            e.setCanceled(true);
         }
      });
      bus.addListener((ScreenEvent.MouseButtonPressed.Pre e) -> {
         if (TeiClient.onMouseClick(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton())) {
            e.setCanceled(true);
         }
      });
      bus.addListener((ScreenEvent.MouseScrolled.Pre e) -> {
         if (TeiClient.onMouseScroll(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getScrollDeltaY())) {
            e.setCanceled(true);
         }
      });
      bus.addListener((ScreenEvent.MouseDragged.Pre e) -> {
         if (TeiClient.onMouseDrag(e.getScreen(), e.getMouseX(), e.getMouseY())) {
            e.setCanceled(true);
         }
      });
      bus.addListener((ScreenEvent.MouseButtonReleased.Pre e) -> {
         if (TeiClient.onMouseRelease(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton())) {
            e.setCanceled(true);
         }
      });
      bus.addListener((ScreenEvent.KeyPressed.Pre e) -> {
         if (TeiClient.onKey(e.getScreen(), e.getKeyCode(), e.getScanCode(), e.getModifiers())) {
            e.setCanceled(true);
         }
      });
      bus.addListener((ScreenEvent.CharacterTyped.Pre e) -> {
         if (TeiClient.onChar(e.getScreen(), e.getCodePoint(), e.getModifiers())) {
            e.setCanceled(true);
         }
      });
      bus.addListener((RenderTooltipEvent.GatherComponents e) -> CraftBinds.onTooltip(e.getItemStack(), e.getTooltipElements()));
      bus.addListener((ScreenEvent.RenderInventoryMobEffects e) -> {
         ItemListOverlay.EffectPlacement p = ItemListOverlay.INSTANCE.mobEffects(e.getScreen());
         if (p != null) {
            if (p.hidden()) {
               e.setCanceled(true);
            }

            if (p.compact() != null) {
               e.setCompact(p.compact());
            }

            if (p.horizontalOffset() != null) {
               e.setHorizontalOffset(p.horizontalOffset());
            }
         }
      });
      bus.addListener((GatherEffectScreenTooltipsEvent e) -> EffectScreens.onGatherTooltips(e.getEffectInstance(), e.getTooltip()));
      bus.addListener((ScreenEvent.Render.Post e) -> EffectScreens.onRender(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
      listenForKubeJsRecipeViewerData();
   }

   private static <T extends TooltipComponent> void register(RegisterClientTooltipComponentFactoriesEvent e, Class<T> type) {
      e.register(type, TeiClient::tooltipComponent);
   }

   private static void listenForKubeJsRecipeViewerData() {
      if (Services.PLATFORM.isModLoaded("kubejs")) {
         try {
            Class<?> c = Class.forName("dev.latvian.mods.kubejs.recipe.viewer.server.RemoteRecipeViewerDataUpdatedEvent");
            if (!Event.class.isAssignableFrom(c)) {
               return;
            }

            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, (Class)c, ev -> IndexManager.markDirty());
         } catch (Throwable var2) {
            TrulyEnoughItems.LOGGER.debug("[TEI] KubeJS recipe viewer data event not found: {}", var2.toString());
         }

         try {
            KubeJsGroups.register();
         } catch (Throwable var1) {
            TrulyEnoughItems.LOGGER.warn("[TEI] KubeJS item list groups unavailable: {}", var1.toString());
         }
      }
   }
}
