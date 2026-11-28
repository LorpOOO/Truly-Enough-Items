package dev.lorp.tei.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class IndexTimings {
   public static final Map<String, Long> PREPARE_NS = new ConcurrentHashMap<>();
   public static final Map<String, Long> REGISTER_NS = new ConcurrentHashMap<>();
   public static volatile long collectItemsNs;
   public static volatile long mainThreadNs;
   public static volatile long maxSliceNs;
   /** What ran in the longest single main-thread step, and how long it took. */
   public static volatile String maxStepAt = "";
   public static volatile long maxStepNs;
   /** Longest indivisible unit inside the current main-thread step (a plugin call, one recipe, a finish pass). */
   public static String unitAt = "";
   public static long unitNs;

   public static void unit(String label, long ns) {
      if (ns > unitNs) {
         unitNs = ns;
         unitAt = label;
      }
   }
   public static volatile long buildNs;
   public static volatile long sinceDirtyNs;
   public static volatile int slices;
   public static volatile long itemListNs;
   public static volatile boolean sampleActive;
   public static final Map<String, Integer> SAMPLES = new ConcurrentHashMap<>();
   public static volatile Map<String, Integer> sink = SAMPLES;
   private static volatile Thread sampler;

   private IndexTimings() {
   }

   public static void startSampling(Thread target) {
      if (sampler == null) {
         Thread t = new Thread(
            () -> {
               while (sampler == Thread.currentThread()) {
                  if (!sampleActive) {
                     try {
                        Thread.sleep(1L);
                     } catch (InterruptedException var8) {
                        return;
                     }
                  } else {
                     StackTraceElement[] st = target.getStackTrace();
                     boolean seenLoader = false;

                     for (StackTraceElement e : st) {
                        String c = e.getClassName();
                        if (c.startsWith("cpw.") || c.startsWith("java.lang.ClassLoader") || c.startsWith("java.lang.Class")) {
                           seenLoader = true;
                        }

                        if (seenLoader
                           && (
                              c.startsWith("dev.lorp")
                                 || !c.startsWith("java.")
                                    && !c.startsWith("jdk.")
                                    && !c.startsWith("sun.")
                                    && !c.startsWith("cpw.")
                                    && !c.startsWith("net.neoforged.fml")
                                    && !c.startsWith("org.spongepowered")
                                    && !c.startsWith("org.objectweb")
                                    && !c.startsWith("com.sun")
                           )) {
                           sink.merge("[class loading from] " + c + "." + e.getMethodName() + ":" + e.getLineNumber(), 1, Integer::sum);
                           break;
                        }
                     }

                     if (sink != SAMPLES) {
                        for (StackTraceElement e : st) {
                           if (e.getClassName().startsWith("dev.lorp.tei") && !e.getClassName().startsWith("dev.lorp.tei.external")) {
                              sink.merge("[tei] " + e.getClassName() + "." + e.getMethodName() + ":" + e.getLineNumber(), 1, Integer::sum);
                              break;
                           }
                        }
                     }

                     for (StackTraceElement ex : st) {
                        String cx = ex.getClassName();
                        if (!cx.startsWith("java.")
                           && !cx.startsWith("jdk.")
                           && !cx.startsWith("sun.")
                           && !cx.startsWith("com.sun.proxy")
                           && !cx.startsWith("jdk.proxy")
                           && !cx.contains("$Proxy")) {
                           sink.merge(cx + "." + ex.getMethodName() + ":" + ex.getLineNumber(), 1, Integer::sum);
                           break;
                        }
                     }

                     try {
                        Thread.sleep(1L);
                     } catch (InterruptedException var9) {
                        return;
                     }
                  }
               }
            },
            "TEI-Sampler"
         );
         t.setDaemon(true);
         sampler = t;
         t.start();
      }
   }

   public static void stopSampling() {
      sampler = null;
      sampleActive = false;
   }

   public static void reset() {
      PREPARE_NS.clear();
      REGISTER_NS.clear();
   }
}
