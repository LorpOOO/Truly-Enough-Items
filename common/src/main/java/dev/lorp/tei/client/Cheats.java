package dev.lorp.tei.client;

import dev.lorp.tei.cheat.CheatNetwork;
import dev.lorp.tei.platform.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.ItemPickerMenu;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;

public final class Cheats {
   private Cheats() {
   }

   public static boolean isCheatMode() {
      Minecraft mc = Minecraft.getInstance();

      return switch ((TeiConfig.CheatMode)TeiConfig.CHEAT_MODE.get()) {
         case TRUE -> true;
         case CREATIVE -> mc.player == null || mc.player.isCreative();
         case FALSE -> false;
      };
   }

   private static boolean hasServer() {
      ClientPacketListener c = Minecraft.getInstance().getConnection();

      try {
         return c != null && Net.serverHasChannel(CheatNetwork.CreateItemPayload.TYPE);
      } catch (Throwable var2) {
         return false;
      }
   }

   public static boolean give(ItemStack stack, int amount, int mode) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && !stack.isEmpty() && ModIngredientStacks.isCarrier(stack)) {
         // A fluid can't be given directly: give its filled bucket instead, if the fluid has one
         ItemStack bucket = bucketOf(stack);
         if (bucket.isEmpty()) {
            return false;
         }

         stack = bucket;
         amount = Math.min(amount, bucket.getMaxStackSize());
      }

      if (player == null || stack.isEmpty() || amount <= 0) {
         return false;
      } else if (ModIngredientStacks.isCarrier(stack)) {
         return false;
      } else {
         ItemStack is = stack.copyWithCount(amount);
         if (mode == 1 && player.isCreative() && mc.screen instanceof CreativeModeInventoryScreen cs) {
            ((ItemPickerMenu)cs.getMenu()).setCarried(is);
            return true;
         } else if (hasServer()) {
            Net.sendToServer(new CheatNetwork.CreateItemPayload(mode, is));
            return true;
         } else if (player.isCreative() && mc.gameMode != null) {
            return creativeInsert(mc, player, is);
         } else {
            if (player.hasPermissions(2) && mc.level != null) {
               String item = new ItemInput(is.getItemHolder(), is.getComponentsPatch()).serialize(mc.level.registryAccess());
               return runCommand(TeiConfig.GIVE_COMMAND.get(), "{item_identifier}", item, "{count}", String.valueOf(amount));
            }

            return false;
         }
      }
   }

   /**
    * Gives {@code amount} of the stack into hotbar slot {@code slot} (0-8), replacing what is there (JEI's cheat to
    * hotbar). TEI's server handler takes it as mode 2 + slot; an older one just adds it to the inventory.
    */
   public static boolean giveToHotbar(ItemStack stack, int amount, int slot) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player == null || slot < 0 || slot > 8) {
         return false;
      }

      if (ModIngredientStacks.isCarrier(stack)) {
         stack = bucketOf(stack);
         amount = Math.min(amount, stack.getMaxStackSize());
      }

      if (stack.isEmpty() || amount <= 0 || ModIngredientStacks.isCarrier(stack)) {
         return false;
      }

      ItemStack is = stack.copyWithCount(amount);
      if (hasServer()) {
         Net.sendToServer(new CheatNetwork.CreateItemPayload(2 + slot, is));
         return true;
      } else if (player.isCreative() && mc.gameMode != null) {
         player.getInventory().setItem(slot, is);
         mc.gameMode.handleCreativeModeItemAdd(is, 36 + slot);
         return true;
      } else if (player.hasPermissions(2) && mc.level != null) {
         String item = new ItemInput(is.getItemHolder(), is.getComponentsPatch()).serialize(mc.level.registryAccess());
         String command = "item replace entity @s hotbar." + slot + " with " + item + " " + amount;
         if (command.length() < 256) {
            player.connection.sendCommand(command);
            return true;
         }
      }

      return false;
   }

   /** Runs the configured gamemode command; {@code mode} is a vanilla name such as "creative" or "survival". */
   public static boolean runGamemodeCommand(String mode) {
      return runCommand(TeiConfig.GAMEMODE_COMMAND.get(), "{gamemode}", mode);
   }

   /** Runs the configured time command; {@code time} is anything /time set takes ("day", "night", "6000"). */
   public static boolean runTimeCommand(String time) {
      return runCommand(TeiConfig.TIME_COMMAND.get(), "{time}", time);
   }

   /** Runs the configured weather command; {@code weather} is "clear", "rain" or "thunder". */
   public static boolean runWeatherCommand(String weather) {
      return runCommand(TeiConfig.WEATHER_COMMAND.get(), "{weather}", weather);
   }

   /**
    * Fills a command template ({player_name} plus the given placeholder/value pairs) and sends it. False when there is no
    * player, the template is blank or the command is too long for the chat packet.
    */
   public static boolean runCommand(String template, String... placeholders) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null || template == null || template.isBlank()) {
         return false;
      }

      String command = template.trim().replace("{player_name}", player.getGameProfile().getName());
      for (int i = 0; i + 1 < placeholders.length; i += 2) {
         command = command.replace(placeholders[i], placeholders[i + 1]);
      }

      // REI's templates start with a slash; sendCommand takes the command without it.
      if (command.startsWith("/")) {
         command = command.substring(1);
      }

      if (command.isEmpty() || command.length() >= 256) {
         return false;
      }

      player.connection.sendCommand(command);
      return true;
   }

   private static ItemStack bucketOf(ItemStack carrier) {
      Fluid fluid = FluidIngredients.fluidOf(carrier);
      if (fluid == null) {
         return ItemStack.EMPTY;
      }

      try {
         Item bucket = fluid.getBucket();
         // EMPTY bucket or AIR means the fluid has no bucket form
         return bucket == null || bucket == Items.AIR || bucket == Items.BUCKET ? ItemStack.EMPTY : new ItemStack(bucket);
      } catch (Throwable var3) {
         return ItemStack.EMPTY;
      }
   }

   private static boolean creativeInsert(Minecraft mc, LocalPlayer player, ItemStack stack) {
      Inventory inv = player.getInventory();
      int left = stack.getCount();
      boolean any = false;

      for (int guard = 0; left > 0 && guard < 64; guard++) {
         int slot = inv.getSlotWithRemainingSpace(stack);
         ItemStack target;
         if (slot >= 0) {
            ItemStack cur = inv.getItem(slot);
            int add = Math.min(left, cur.getMaxStackSize() - cur.getCount());
            if (add <= 0) {
               break;
            }

            target = cur.copyWithCount(cur.getCount() + add);
            left -= add;
         } else {
            slot = inv.getFreeSlot();
            if (slot < 0) {
               break;
            }

            int add = Math.min(left, stack.getMaxStackSize());
            target = stack.copyWithCount(add);
            left -= add;
         }

         inv.setItem(slot, target);
         int menuSlot = slot < 9 ? 36 + slot : slot;
         mc.gameMode.handleCreativeModeItemAdd(target, menuSlot);
         any = true;
      }

      return any;
   }

   public static boolean deleteCursor(Screen screen) {
      if (screen instanceof AbstractContainerScreen<?> acs) {
         ItemStack carried = acs.getMenu().getCarried();
         if (carried.isEmpty()) {
            return false;
         } else {
            Minecraft mc = Minecraft.getInstance();
            if (screen instanceof CreativeModeInventoryScreen && mc.player != null && mc.player.isCreative()) {
               acs.getMenu().setCarried(ItemStack.EMPTY);
               return true;
            } else if (hasServer()) {
               acs.getMenu().setCarried(ItemStack.EMPTY);
               Net.sendToServer(new CheatNetwork.CreateItemPayload(1, ItemStack.EMPTY));
               return true;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }
}
