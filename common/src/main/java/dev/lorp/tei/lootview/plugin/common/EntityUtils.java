package dev.lorp.tei.lootview.plugin.common;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

public class EntityUtils {
   private static final Logger LOGGER = LogUtils.getLogger();

   @NotNull
   public static List<Entity> getSheepVariants(Level level) {
      List<Entity> entities = new ArrayList<>();

      for (DyeColor color : DyeColor.values()) {
         Sheep sheep;
         try {
            sheep = (Sheep)EntityType.SHEEP.create(level);
         } catch (Throwable var9) {
            LOGGER.warn("Failed to create colored sheep with color {}: {}", new Object[]{color.getSerializedName(), var9.getMessage(), var9});
            continue;
         }

         if (sheep != null) {
            sheep.setColor(color);
            entities.add(sheep);
         }
      }

      Sheep sheepx;
      try {
         sheepx = (Sheep)EntityType.SHEEP.create(level);
      } catch (Throwable var8) {
         LOGGER.warn("Failed to create sheep: {}", var8.getMessage(), var8);
         return entities;
      }

      if (sheepx != null) {
         sheepx.setSheared(true);
         entities.add(sheepx);
      }

      return entities;
   }
}
