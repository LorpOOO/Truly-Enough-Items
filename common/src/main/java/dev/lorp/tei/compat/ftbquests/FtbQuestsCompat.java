package dev.lorp.tei.compat.ftbquests;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.Favorites;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.HiddenStacks;
import dev.lorp.tei.client.TeiKeys;
import dev.lorp.tei.client.gui.ItemListOverlay;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.platform.Services;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

public final class FtbQuestsCompat {
   private static int refreshIn = -1;

   private FtbQuestsCompat() {
   }

   public static void init() {
      if (Services.PLATFORM.isModLoaded("ftbquests")) {
         try {
            Class<?> helper = Class.forName("dev.ftb.mods.ftbquests.integration.RecipeModHelper");
            Class<?> quests = Class.forName("dev.ftb.mods.ftbquests.FTBQuests");
            Object impl = direct();
            if (impl == null) {
               impl = Proxy.newProxyInstance(helper.getClassLoader(), new Class[]{helper}, FtbQuestsCompat::invoke);
            }

            install(quests, helper, impl);
            TrulyEnoughItems.LOGGER.info("[TEI] FTB Quests recipe helper installed (TEI)");
         } catch (Throwable var3) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not install the FTB Quests recipe helper: {}", var3.toString());
         }
      }
   }

   static void install(Class<?> quests, Class<?> helper, Object impl) throws ReflectiveOperationException {
      for (java.lang.reflect.Field f : quests.getDeclaredFields()) {
         int mods = f.getModifiers();
         if (f.getType() == helper && java.lang.reflect.Modifier.isStatic(mods) && !java.lang.reflect.Modifier.isFinal(mods)) {
            f.setAccessible(true);
            f.set(null, impl);
            return;
         }
      }

      quests.getMethod("setRecipeModHelper", helper).invoke(null, impl);
   }

   private static Object direct() {
      try {
         return FtbQuestsRecipeHelper.fits() ? new FtbQuestsRecipeHelper() : null;
      } catch (Throwable var1) {
         return null;
      }
   }

   static void scheduleRefresh() {
      refreshIn = 10;
   }

   public static void tick() {
      if (refreshIn >= 0) {
         if (--refreshIn < 0) {
            try {
               if (!FtbQuestsPlugin.refresh()) {
                  refreshIn = 20;
               }
            } catch (Throwable var2) {
               TrulyEnoughItems.LOGGER.warn("[TEI] FTB Quests incremental refresh failed, rebuilding: {}", var2.toString());
               IndexManager.markDirty();
            }
         }
      }
   }

   private static Object invoke(Object proxy, Method m, Object[] a) throws Throwable {
      String var3 = m.getName();
      switch (var3) {
         case "refreshAll":
         case "refreshRecipes":
            scheduleRefresh();
            return null;
         case "showRecipes": {
            Object arg = a[0];
            ItemStack stack = arg instanceof ItemStack s ? s : fluidStack(arg);
            if (stack != null && !stack.isEmpty()) {
               Minecraft.getInstance().execute(() -> ItemListOverlay.openRecipes(stack, false));
            }

            return null;
         }
         case "isRecipeModAvailable":
            return true;
         case "toggleBookmark": {
            ItemStack stack = (ItemStack)a[0];
            Favorites.Entry e = new Favorites.Entry(stack.copyWithCount(1), null);
            Favorites.toggle(e);
            return tristate(Favorites.contains(e) ? "TRUE" : "FALSE", m.getReturnType());
         }
         case "updateItemsDynamic":
            Collection<ItemStack> remove = (Collection<ItemStack>)a[0];
            Collection<ItemStack> add = (Collection<ItemStack>)a[1];
            if (remove != null && !remove.isEmpty()) {
               HiddenStacks.setRuntimeRemoved(remove, true);
            }

            if (add != null && !add.isEmpty()) {
               HiddenStacks.setRuntimeRemoved(add, false);
            }

            return null;
         case "isBookmarkKey":
            Object key = a[0];
            int code = key.getClass().getField("keyCode").getInt(key);
            int scan = key.getClass().getField("scanCode").getInt(key);
            return TeiKeys.matches(TeiKeys.FAVORITE, code, scan);
         case "getHelperName":
            return "TEI";
         case "equals":
            return proxy == a[0];
         case "hashCode":
            return System.identityHashCode(proxy);
         case "toString":
            return "TEI recipe helper";
         default:
            return m.isDefault() ? InvocationHandler.invokeDefault(proxy, m, a) : null;
      }
   }

   private static ItemStack fluidStack(Object fluidStack) {
      try {
         Fluid fluid = (Fluid)fluidStack.getClass().getMethod("getFluid").invoke(fluidStack);
         return FluidIngredients.stack(fluid);
      } catch (Throwable var2) {
         return ItemStack.EMPTY;
      }
   }

   private static Object tristate(String name, Class<?> type) {
      return Enum.valueOf((Class)type, name);
   }
}
