package dev.lorp.tei.lootview.network;

import com.mojang.serialization.JsonOps;
import dev.lorp.tei.lootview.Utils;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import org.jetbrains.annotations.Nullable;

public final class LootType {
   public static final ResourceLocation CHESTS = Utils.modLoc("chest_loot");
   public static final StreamCodec<RegistryFriendlyByteBuf, Map<ResourceLocation, String>> CODEC = ByteBufCodecs.map(
      HashMap::new, ResourceLocation.STREAM_CODEC.cast(), ByteBufCodecs.STRING_UTF8.cast()
   );

   private LootType() {
   }

   static String of(@Nullable LootTable table) {
      return table == null
         ? ""
         : LootContextParamSets.CODEC
            .encodeStart(JsonOps.INSTANCE, table.getParamSet())
            .result()
            .map(e -> ResourceLocation.parse(e.getAsString()).getPath())
            .orElse("");
   }

   public static ResourceLocation tab(String type, ResourceLocation table) {
      String kind = type.isEmpty() || type.equals("generic") ? table.getPath().split("/", 2)[0] : type;
      return switch (kind) {
         case "block", "blocks", "block_use" -> Utils.modLoc("block_loot");
         case "entity", "entities" -> Utils.modLoc("entity_loot");
         case "fishing" -> Utils.modLoc("fishing_loot");
         case "archaeology" -> Utils.modLoc("archaeology_loot");
         case "barter" -> Utils.modLoc("piglin_bartering");
         case "shearing" -> Utils.modLoc("shearing");
         case "equipment" -> Utils.modLoc("trial_chambers");
         default -> CHESTS;
      };
   }
}
