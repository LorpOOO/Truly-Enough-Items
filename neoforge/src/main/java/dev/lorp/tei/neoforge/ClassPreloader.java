package dev.lorp.tei.neoforge;

import dev.lorp.tei.TrulyEnoughItems;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.ModFileScanData;
import net.neoforged.neoforgespi.language.ModFileScanData.AnnotationData;
import net.neoforged.neoforgespi.language.ModFileScanData.ClassData;
import org.objectweb.asm.Type;

public final class ClassPreloader {
   private static final Type MIXIN = Type.getType("Lorg/spongepowered/asm/mixin/Mixin;");
   private static final Set<Type> PLUGINS = Set.of(Type.getType("Lmezz/jei/api/JeiPlugin;"), Type.getType("Ldev/emi/emi/api/EmiEntrypoint;"));
   private static boolean started;
   /** Cap per mod, for mods whose plugin sits in a broad package. */
   private static final int MAX_PER_MOD = 600;

   private ClassPreloader() {
   }

   public static void start() {
      if (!started) {
         started = true;

         List<String> names;
         try {
            names = collect();
         } catch (Throwable var3) {
            TrulyEnoughItems.LOGGER.debug("[TEI] Class preloading skipped", var3);
            return;
         }

         ClassLoader loader = TrulyEnoughItems.class.getClassLoader();
         Thread t = new Thread(() -> {
            long s = System.nanoTime();
            int ok = 0;

            for (String n : names) {
               try {
                  Class.forName(n, false, loader);
                  ok++;
               } catch (Throwable var8) {
               }
            }

            try {
               dev.lorp.tei.plugin.external.CatalogProxy.prewarm();
            } catch (Throwable ignored) {
            }

            TrulyEnoughItems.LOGGER.info("[TEI] Preloaded {} of {} classes in {} ms", new Object[]{ok, names.size(), (System.nanoTime() - s) / 1000000L});
         }, "TEI-Preload");
         t.setDaemon(true);
         t.setPriority(1);
         t.start();
      }
   }

   private static List<String> collect() {
      List<String> plugins = new ArrayList<>();
      List<String> pluginPackages = new ArrayList<>();
      List<String> own = new ArrayList<>();

      for (ModFileScanData data : ModList.get().getAllScanData()) {
         boolean tei = data.getIModInfoData().stream().anyMatch(f -> f.getMods().stream().anyMatch(m -> m.getModId().equals("tei")));
         Set<String> mixins = new HashSet<>();
         Set<String> packages = new HashSet<>();

         for (AnnotationData a : data.getAnnotations()) {
            if (a.annotationType().equals(MIXIN)) {
               mixins.add(a.clazz().getClassName());
            } else if (PLUGINS.contains(a.annotationType())) {
               String n = a.clazz().getClassName();
               plugins.add(n);
               int dot = n.lastIndexOf('.');
               if (dot > 0) {
                  packages.add(n.substring(0, dot + 1));
               }
            }
         }

         // A mod's JEI/EMI plugin package (categories, recipe wrappers, widgets) is what the first index build
         // loads class by class on the render thread; reading and transforming those classes was most of that
         // build's main-thread time. Load them here in the background instead.
         if (!tei && !packages.isEmpty()) {
            int taken = 0;

            for (ClassData c : data.getClasses()) {
               String n = c.clazz().getClassName();
               if (taken < MAX_PER_MOD && !mixins.contains(n) && !n.contains(".mixin.") && !n.endsWith("package-info")
                  && packages.stream().anyMatch(n::startsWith) && !plugins.contains(n)) {
                  pluginPackages.add(n);
                  taken++;
               }
            }
         }

         if (tei) {
            for (ClassData c : data.getClasses()) {
               String n = c.clazz().getClassName();
               if (!mixins.contains(n) && !n.contains(".mixin.") && !n.endsWith("package-info")) {
                  own.add(n);
               }
            }
         }
      }

      List<String> out = new ArrayList<>(plugins.size() + own.size() + pluginPackages.size());
      out.addAll(plugins);
      out.addAll(own);
      out.addAll(pluginPackages);
      return out;
   }
}
