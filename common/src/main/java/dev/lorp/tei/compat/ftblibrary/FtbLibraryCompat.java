package dev.lorp.tei.compat.ftblibrary;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.HiddenStacks;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.platform.Services;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class FtbLibraryCompat {
   private static final List<String> FOREIGN = List.of(
      "ftblibrary.select_item.list_mode.jei", "ftblibrary.select_item.list_mode.emi", "ftblibrary.select_item.list_mode.rei"
   );
   private static Object teiMode;
   private static Object modeIndex;
   private static Field modes;
   private static Method item;
   private static Object icon;
   private static Class<?> modeInterface;
   private static Field modeIdx;
   private static int lastModeCount = -1;
   /** The selectable resources for the current index and hidden-stack state; rebuilt only when either changes. */
   private static List<Object> cached;
   private static Object cachedIndex;
   private static int cachedHidden;

   private FtbLibraryCompat() {
   }

   public static void init() {
      if (Services.PLATFORM.isModLoaded("ftblibrary")) {
         try {
            Class<?> modeClass = Class.forName("dev.ftb.mods.ftblibrary.config.ui.resource.ResourceSearchMode");
            modeInterface = modeClass;
            Class<?> screen = Class.forName("dev.ftb.mods.ftblibrary.config.ui.resource.SelectItemStackScreen");
            Class<?> resource = Class.forName("dev.ftb.mods.ftblibrary.config.ui.resource.SelectableResource");
            Class<?> iconClass = Class.forName("dev.ftb.mods.ftblibrary.icon.Icon");
            modeIndex = screen.getField("KNOWN_MODES").get(null);
            modes = modeIndex.getClass().getDeclaredField("modes");
            modes.setAccessible(true);
            item = resource.getMethod("item", ItemStack.class);
            Object full = iconClass.getMethod("getIcon", ResourceLocation.class).invoke(null, TrulyEnoughItems.id("textures/gui/widgets.png"));
            icon = iconClass.getMethod("withUV", float.class, float.class, float.class, float.class, float.class, float.class)
               .invoke(full, 0.0F, 146.0F, 16.0F, 16.0F, 256.0F, 256.0F);
            InvocationHandler h = FtbLibraryCompat::invoke;
            teiMode = Proxy.newProxyInstance(modeClass.getClassLoader(), new Class[]{modeClass}, h);
            clean();
            IndexManager.onSwap(FtbLibraryCompat::clean);
         } catch (Throwable var6) {
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not add the TEI list mode to FTB Library: {}", var6.toString());
         }
      }
   }

   /** On every index swap (logout included): drop the cached resources so they do not pin the old index. */
   public static void clean() {
      synchronized (FtbLibraryCompat.class) {
         cached = null;
         cachedIndex = null;
      }

      fixModes();
   }

   /**
    * Every client tick: keep TEI's list mode first and foreign viewers' modes out. Cheap when nothing changed (the
    * common case): one field read and a first-element check, no reflection lookups and no cache reset.
    */
   public static void tick() {
      if (modeIndex != null) {
         try {
            List<Object> list = (List<Object>)modes.get(modeIndex);
            if (list.size() != lastModeCount || list.isEmpty() || list.get(0) != teiMode) {
               fixModes();
            }
         } catch (Throwable var1) {
         }
      }
   }

   private static void fixModes() {
      if (modeIndex != null) {
         try {
            List<Object> list = (List<Object>)modes.get(modeIndex);
            boolean removed = list.removeIf(m -> m != teiMode && isForeign(m));
            list.remove(teiMode);
            list.add(0, teiMode);
            Field idx = modeIdx;
            if (idx == null) {
               idx = modeIndex.getClass().getDeclaredField("modeIdx");
               idx.setAccessible(true);
               modeIdx = idx;
            }

            if (removed || idx.getInt(modeIndex) >= list.size()) {
               idx.setInt(modeIndex, 0);
            }

            lastModeCount = list.size();
         } catch (Throwable var3) {
            TrulyEnoughItems.LOGGER.debug("[TEI] FTB Library list modes", var3);
         }
      }
   }

   private static boolean isForeign(Object mode) {
      String cls = mode.getClass().getName();
      if (cls.startsWith("dev.ftb.mods.ftblibrary.integration.")) {
         return true;
      } else {
         try {
            if (modeInterface.getMethod("getDisplayName").invoke(mode) instanceof Component c
               && c.getContents() instanceof TranslatableContents tc
               && FOREIGN.contains(tc.getKey())) {
               return true;
            }

            return false;
         } catch (Throwable var6) {
            return false;
         }
      }
   }

   private static synchronized List<Object> resources() throws Throwable {
      Object index = IndexManager.get();
      int hidden = HiddenStacks.version();
      List<Object> list = cached;
      if (list != null && cachedIndex == index && cachedHidden == hidden) {
         return list;
      } else {
         List<Object> out = new ArrayList<>();

         for (ItemStack s : IndexManager.get().itemList()) {
            if (!s.isEmpty() && !ModIngredientStacks.isCarrier(s) && !HiddenStacks.isHidden(s)) {
               out.add(item.invoke(null, s));
            }
         }

         cached = List.copyOf(out);
         cachedIndex = index;
         cachedHidden = hidden;
         return cached;
      }
   }

   private static Object invoke(Object proxy, Method m, Object[] a) throws Throwable {
      return switch (m.getName()) {
         case "getIcon" -> icon;
         case "getDisplayName" -> Component.literal("TEI");
         case "getAllResources" -> new ArrayList<>(resources());
         case "clearCache" -> {
            cached = null;
            yield null;
         }
         case "hashCode" -> System.identityHashCode(proxy);
         case "equals" -> proxy == a[0];
         case "toString" -> "TEI list mode";
         default -> m.isDefault() ? InvocationHandler.invokeDefault(proxy, m, a) : null;
      };
   }
}
