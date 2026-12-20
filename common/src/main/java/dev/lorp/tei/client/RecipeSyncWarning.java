package dev.lorp.tei.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;

public final class RecipeSyncWarning {
   private static final int DELAY_TICKS = 200;
   private static int ticks = -1;

   private RecipeSyncWarning() {
   }

   public static void onJoin() {
      ticks = DELAY_TICKS;
   }

   public static void onLeave() {
      ticks = -1;
   }

   public static void tick() {
      if (ticks < 0 || --ticks > 0) {
         return;
      }

      ticks = -1;
      Minecraft mc = Minecraft.getInstance();
      ClientPacketListener c = mc.getConnection();
      if (mc.player == null || c == null || mc.hasSingleplayerServer()) {
         return;
      }

      try {
         if (!TeiConfig.RECIPE_SYNC_WARNING.get() || !c.getRecipeManager().getRecipes().isEmpty()) {
            return;
         }
      } catch (Throwable t) {
         return;
      }

      mc.player.displayClientMessage(Component.translatable("tei.warning.recipe_sync").withStyle(ChatFormatting.YELLOW), false);
   }
}
