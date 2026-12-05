package dev.lorp.tei.lootview;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class Utils {
   public static final String MOD_ID = "tei";
   public static final String COMMON_CONFIG_NAME = "loot_common.json";

   @NotNull
   public static ResourceLocation modLoc(String path) {
      return ResourceLocation.fromNamespaceAndPath("tei", path);
   }
}
