package dev.lorp.tei.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.lorp.tei.lootview.fabric.TeiLootFabric;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.TeiClient;
import dev.lorp.tei.client.TeiTags;
import dev.lorp.tei.client.TooltipHandler;
import dev.lorp.tei.client.ViewerWarningFilter;
import dev.lorp.tei.client.effect.EffectScreens;
import dev.lorp.tei.client.transfer.CraftBinds;
import dev.lorp.tei.compat.descriptions.MissingDescriptions;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/** Fabric client entry point: wires the same TeiClient hooks NeoForgeClient wires from NeoForge events. */
public final class TeiFabricClient implements ClientModInitializer {
   @Override
   public void onInitializeClient() {
      TeiClient.init();
      FabricClientNetwork.init();
      dev.lorp.tei.lootview.fabric.TeiLootFabricClient.init();
      int n = 0;

      for (PreparableReloadListener l : TeiClient.reloadListeners()) {
         ResourceManagerHelper.get(PackType.CLIENT_RESOURCES)
            .registerReloadListener(FabricReloadListeners.identified(TrulyEnoughItems.id("client_" + n++), l));
      }

      ModelLoadingPlugin.register(ctx -> TeiTags.registerModels(id -> ctx.addModels(id)));
      TooltipComponentCallback.EVENT.register(data -> TeiClient.TOOLTIP_TYPES.contains(data.getClass()) ? TeiClient.tooltipComponent(data) : null);
      ClientLifecycleEvents.CLIENT_STARTED.register(client -> TeiClient.onLoadComplete());
      CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> TeiClient.onTagsUpdated(client));
      ClientTickEvents.END_CLIENT_TICK.register(client -> TeiClient.onClientTickEnd());
      ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> TeiClient.onLoggingIn());
      ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TeiClient.onLoggingOut());
      ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> TooltipHandler.onTooltip(stack, lines, Minecraft.getInstance().player != null));
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> !ViewerWarningFilter.isViewerWarning(message));
      ClientReceiveMessageEvents.ALLOW_CHAT
         .register((message, signed, sender, params, time) -> !ViewerWarningFilter.isViewerWarning(message));
      ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
         if (screen == client.screen) {
            FabricClassPreloader.start();
            TeiClient.onScreenInit(screen);
         }

         // Per-screen events are recreated on every init, so these are registered fresh each time.
         ScreenEvents.afterRender(screen).register((s, g, mx, my, pt) -> {
            TeiClient.onScreenRender(s, g, mx, my, pt);
            EffectScreens.onRender(s, g, mx, my);
            TeiClient.onScreenRenderLast(s, g, mx, my);
         });
         ScreenMouseEvents.allowMouseClick(screen)
            .register((s, mx, my, button) -> !CraftBinds.onMouse(s, mx, my, button) && !TeiClient.onMouseClick(s, mx, my, button));
         ScreenMouseEvents.allowMouseRelease(screen).register((s, mx, my, button) -> !TeiClient.onMouseRelease(s, mx, my, button));
         ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, h, v) -> !TeiClient.onMouseScroll(s, mx, my, v));
         ScreenKeyboardEvents.allowKeyPress(screen)
            .register((s, key, scan, mods) -> !CraftBinds.onKey(s, key, scan) && !TeiClient.onKey(s, key, scan, mods));
      });
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
         (LiteralArgumentBuilder<FabricClientCommandSource>)ClientCommandManager.literal("tei")
            .then(ClientCommandManager.literal("why")
               .then(ClientCommandManager.argument("item", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                  .executes(ctx -> dev.lorp.tei.client.TeiWhy.run(com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "item")))))
      ));
      // The TEI's client command.
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
         (LiteralArgumentBuilder<FabricClientCommandSource>)ClientCommandManager.literal("tei_effects")
            .then(ClientCommandManager.literal("missingdescriptions").executes(ctx -> MissingDescriptions.run()))
      ));
   }
}
