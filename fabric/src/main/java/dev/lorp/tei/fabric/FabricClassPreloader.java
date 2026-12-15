package dev.lorp.tei.fabric;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

/**
 * Fabric counterpart of the NeoForge ClassPreloader: in the background, loads (without initialising) TEI's own
 * classes, the JEI/EMI plugin classes of every mod and the classes in those plugins' packages, and defines TEI's JEI
 * proxy classes, so the first recipe index build does not read and transform them one by one on the render thread.
 */
final class FabricClassPreloader {
   private static final int MAX_PER_MOD = 600;
   private static boolean started;

   private FabricClassPreloader() {
   }

   static void start() {
      if (started) {
         return;
      }

      started = true;
      ClassLoader loader = FabricClassPreloader.class.getClassLoader();
      Thread t = new Thread(() -> {
         List<String> names;
         try {
            names = collect();
         } catch (Throwable e) {
            return;
         }

         for (String n : names) {
            try {
               Class.forName(n, false, loader);
            } catch (Throwable ignored) {
            }
         }

         try {
            dev.lorp.tei.plugin.external.CatalogProxy.prewarm();
         } catch (Throwable ignored) {
         }
      }, "TEI-Preload");
      t.setDaemon(true);
      t.setPriority(Thread.MIN_PRIORITY);
      t.start();
   }

   private static List<String> collect() {
      Set<String> out = new LinkedHashSet<>();
      FabricLoader fl = FabricLoader.getInstance();
      fl.getModContainer("tei").ifPresent(tei -> addClasses(tei, List.of("dev.lorp.tei."), Integer.MAX_VALUE, out));

      for (String key : List.of("jei_mod_plugin", "emi")) {
         List<EntrypointContainer<Object>> eps;
         try {
            eps = fl.getEntrypointContainers(key, Object.class);
         } catch (Throwable e) {
            continue;
         }

         for (EntrypointContainer<Object> ep : eps) {
            String cls = ep.getDefinition();
            int sep = cls.indexOf("::");
            if (sep >= 0) {
               cls = cls.substring(0, sep);
            }

            if (ep.getProvider().getMetadata().getId().equals("tei")) {
               continue;
            }

            out.add(cls);
            int dot = cls.lastIndexOf('.');
            if (dot > 0) {
               addClasses(ep.getProvider(), List.of(cls.substring(0, dot + 1)), MAX_PER_MOD, out);
            }
         }
      }

      return new ArrayList<>(out);
   }

   private static void addClasses(ModContainer mod, List<String> packages, int max, Set<String> out) {
      Set<String> found = new HashSet<>();
      for (Path root : mod.getRootPaths()) {
         try (Stream<Path> files = Files.walk(root)) {
            for (Path p : (Iterable<Path>)files::iterator) {
               if (found.size() >= max) {
                  break;
               }

               String rel = root.relativize(p).toString().replace('\\', '/');
               if (!rel.endsWith(".class") || rel.endsWith("package-info.class") || rel.endsWith("module-info.class")) {
                  continue;
               }

               String name = rel.substring(0, rel.length() - ".class".length()).replace('/', '.');
               if (name.contains(".mixin.") || name.contains(".mixins.")) {
                  continue;
               }

               for (String pkg : packages) {
                  if (name.startsWith(pkg)) {
                     found.add(name);
                     break;
                  }
               }
            }
         } catch (Throwable ignored) {
         }
      }

      out.addAll(found);
   }
}
