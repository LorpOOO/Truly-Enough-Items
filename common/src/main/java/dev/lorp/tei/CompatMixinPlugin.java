package dev.lorp.tei;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class CompatMixinPlugin implements IMixinConfigPlugin {
   private static final Logger LOG = LoggerFactory.getLogger("tei");
   private static final Map<String, String> MOD_OF = Map.of(
      "Thaumaturge", "thaumaturge",
      "LdLib2", "ldlib2",
      "GlodiumAe2Jei", "glodium",
      "BrewinAndChewin", "brewinandchewin",
      "Jade", "jade"
   );

   @Override
   public void onLoad(String mixinPackage) {
   }

   @Override
   public String getRefMapperConfig() {
      return null;
   }

   @Override
   public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
      String simple = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
      for (Map.Entry<String, String> e : MOD_OF.entrySet()) {
         if (simple.startsWith(e.getKey())) {
            return isModLoaded(e.getValue());
         }
      }

      return true;
   }

   static boolean isModLoaded(String id) {
      try {
         Class<?> c = Class.forName("net.neoforged.fml.loading.LoadingModList");
         Object list = c.getMethod("get").invoke(null);
         return list != null && c.getMethod("getModFileById", String.class).invoke(list, id) != null;
      } catch (ClassNotFoundException notNeoForge) {
      } catch (Throwable t) {
         LOG.warn("[TEI] Could not check whether {} is loaded; its compat mixins are skipped", id, t);
         return false;
      }

      try {
         Class<?> c = Class.forName("net.fabricmc.loader.api.FabricLoader");
         Object loader = c.getMethod("getInstance").invoke(null);
         return (Boolean)c.getMethod("isModLoaded", String.class).invoke(loader, id);
      } catch (Throwable t) {
         LOG.warn("[TEI] Could not check whether {} is loaded; its compat mixins are skipped", id, t);
         return false;
      }
   }

   @Override
   public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
   }

   @Override
   public List<String> getMixins() {
      return null;
   }

   @Override
   public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }

   @Override
   public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
      try {
         warnUnapplied(targetClassName, targetClass, mixinClassName, mixinInfo);
      } catch (Throwable t) {
         LOG.debug("[TEI] Could not check injectors of {}", mixinClassName, t);
      }
   }

   /**
    * Optional injectors (require = 0) fail silently. Their handler methods are still merged into the target, so a handler
    * that nothing in the target calls means the injection point was not found; say so in the log.
    */
   private static void warnUnapplied(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
      ClassNode mixin = mixinInfo.getClassNode(0);
      if (mixin == null || mixin.methods == null) {
         return;
      }

      Set<String> called = new HashSet<>();

      for (MethodNode m : targetClass.methods) {
         if (m.instructions != null) {
            for (AbstractInsnNode insn : m.instructions) {
               if (insn instanceof MethodInsnNode call && call.owner.equals(targetClass.name)) {
                  called.add(call.name);
               }
            }
         }
      }

      for (MethodNode handler : mixin.methods) {
         // Only optional injectors: a required one that misses its target already fails the launch, and
         // MixinExtras wrappers (WrapOperation/WrapWithCondition) are linked after this hook runs, so checking
         // them here reports false failures.
         if (isOptionalInjector(handler)) {
            boolean applied = false;
            boolean found = false;

            for (MethodNode m : targetClass.methods) {
               if (m.name.equals(handler.name) || m.name.endsWith("$" + handler.name)) {
                  found = true;
                  if (called.contains(m.name)) {
                     applied = true;
                     break;
                  }
               }
            }

            if (found && !applied) {
               LOG.warn("[TEI] Mixin {} did not apply {} to {}; that feature is off", mixinClassName, handler.name, targetClassName);
            }
         }
      }
   }

   private static boolean isOptionalInjector(MethodNode m) {
      return hasOptionalInjectorAnnotation(m.invisibleAnnotations) || hasOptionalInjectorAnnotation(m.visibleAnnotations);
   }

   private static boolean hasOptionalInjectorAnnotation(List<AnnotationNode> annotations) {
      if (annotations != null) {
         for (AnnotationNode a : annotations) {
            if (a.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/") && a.values != null) {
               for (int i = 0; i + 1 < a.values.size(); i += 2) {
                  if ("require".equals(a.values.get(i)) && a.values.get(i + 1) instanceof Integer r && r == 0) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }
}
