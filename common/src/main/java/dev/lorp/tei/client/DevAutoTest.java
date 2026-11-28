package dev.lorp.tei.client;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.client.gui.RecipeScreen;
import dev.lorp.tei.client.gui.RecipeTreeScreen;
import dev.lorp.tei.core.IndexManager;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;

public final class DevAutoTest {
   public static final boolean ENABLED = Boolean.getBoolean("tei.autotest");
   private static int ticks = -1;

   private DevAutoTest() {
   }

   public static void tick() {
      if (ENABLED) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && !IndexManager.get().displays().isEmpty()) {
            ticks++;

            try {
               switch (ticks) {
                  case 20:
                     giveItems(mc);
                     break;
                  case 40:
                     mc.setScreen(new InventoryScreen(mc.player));
                     break;
                  case 60:
                     shot(mc, "tei_1_inventory");
                     break;
                  case 70:
                     RecipeScreen.open(new ItemStack(Items.PISTON), false);
                     break;
                  case 90:
                     shot(mc, "tei_2_recipes_piston");
                     break;
                  case 100:
                     RecipeScreen.open(new ItemStack(Items.IRON_INGOT), false);
                     break;
                  case 120:
                     shot(mc, "tei_3_recipes_iron");
                     break;
                  case 130:
                     Reference<Enchantment> holder = mc.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.MENDING);
                     RecipeScreen.open(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, 1)), false);
                     break;
                  case 150:
                     shot(mc, "tei_4_enchant_book");
                     break;
                  case 160:
                     TeiDisplay d = IndexManager.get().byRecipeId(ResourceLocation.withDefaultNamespace("piston"));
                     if (d != null) {
                        RecipeTreeScreen.setGoal(d, new ItemStack(Items.PISTON));
                        mc.setScreen(new RecipeTreeScreen(mc.screen));
                     }
                     break;
                  case 166:
                     shot(mc, "tei_5_tree_piston");
                     break;
                  case 190:
                     mc.setScreen(new InventoryScreen(mc.player));
                     break;
                  case 200:
                     ItemListOverlay.INSTANCE.toggleCraftables();
                     break;
                  case 220:
                     shot(mc, "tei_6_craftables");
                     break;
                  case 230:
                     ItemListOverlay.INSTANCE.toggleCraftables();
               }
            } catch (Throwable var2) {
               TrulyEnoughItems.LOGGER.error("[TEI] autotest step {} failed", ticks, var2);
            }
         }
      }
   }

   private static void giveItems(Minecraft mc) {
      IntegratedServer server = mc.getSingleplayerServer();
      if (server != null) {
         UUID uuid = mc.player.getUUID();
         server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(uuid);
            if (p != null) {
               p.getInventory().add(new ItemStack(Items.OAK_LOG, 32));
               p.getInventory().add(new ItemStack(Items.COBBLESTONE, 64));
               p.getInventory().add(new ItemStack(Items.IRON_INGOT, 16));
               p.getInventory().add(new ItemStack(Items.REDSTONE, 16));
            }
         });
      }
   }

   private static void shot(Minecraft mc, String name) {
      Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> TrulyEnoughItems.LOGGER.info("[TEI] autotest screenshot {}", name));
   }
}
