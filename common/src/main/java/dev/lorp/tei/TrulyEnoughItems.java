package dev.lorp.tei;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

public final class TrulyEnoughItems {
   public static final String MOD_ID = "tei";
   public static final Logger LOGGER = LogUtils.getLogger();

   private TrulyEnoughItems() {
   }

   public static ResourceLocation id(String path) {
      return ResourceLocation.fromNamespaceAndPath("tei", path);
   }

   public static boolean isBuiltIn(String namespace) {
      return namespace.equals("ali") || namespace.equals("aci") || namespace.equals("jeed") || namespace.equals("meed");
   }
}
