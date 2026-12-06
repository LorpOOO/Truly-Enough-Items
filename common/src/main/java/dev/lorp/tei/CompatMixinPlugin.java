package dev.lorp.tei;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Mixins into other mods ({@code compat.*}) apply only when that mod is in the pack. Without this the mixin system
 * still looked their targets up and logged "Error loading class" for every mod that is not installed.
 */
public final class CompatMixinPlugin implements IMixinConfigPlugin {
   /** Mixin class name prefix (in {@code compat}) to the mod id it needs. */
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

   /** Asked of the loader that is running, by reflection: this class is shared by the NeoForge and Fabric jars. */
   static boolean isModLoaded(String id) {
      try {
         Class<?> c = Class.forName("net.neoforged.fml.loading.LoadingModList");
         Object list = c.getMethod("get").invoke(null);
         return list != null && c.getMethod("getModFileById", String.class).invoke(list, id) != null;
      } catch (ClassNotFoundException notNeoForge) {
      } catch (Throwable t) {
         return true;
      }

      try {
         Class<?> c = Class.forName("net.fabricmc.loader.api.FabricLoader");
         Object loader = c.getMethod("getInstance").invoke(null);
         return (Boolean)c.getMethod("isModLoaded", String.class).invoke(loader, id);
      } catch (Throwable t) {
         return true;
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
   }
}
