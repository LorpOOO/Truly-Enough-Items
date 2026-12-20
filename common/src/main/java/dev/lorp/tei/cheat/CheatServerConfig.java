package dev.lorp.tei.cheat;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.Services;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.server.level.ServerPlayer;

public final class CheatServerConfig {
   private static boolean forOp = true;
   private static boolean forCreative = true;
   private static boolean forGive = false;
   private static long loadedStamp = Long.MIN_VALUE;
   private static long lastCheck;

   private CheatServerConfig() {
   }

   private static Path file() {
      return Services.PLATFORM.configDir().resolve("tei").resolve("server.json");
   }

   public static boolean canCheat(ServerPlayer player) {
      reloadIfChanged();
      if (forOp && player.hasPermissions(2)) {
         return true;
      } else if (forCreative && player.isCreative()) {
         return true;
      } else {
         return forGive && canUseGive(player);
      }
   }

   private static boolean canUseGive(ServerPlayer player) {
      try {
         var node = player.server.getCommands().getDispatcher().getRoot().getChild("give");
         return node != null && node.canUse(player.createCommandSourceStack());
      } catch (Throwable t) {
         return false;
      }
   }

   private static synchronized void reloadIfChanged() {
      long now = System.currentTimeMillis();
      if (loadedStamp != Long.MIN_VALUE && now - lastCheck >= 0L && now - lastCheck < 1000L) {
         return;
      }

      lastCheck = now;
      Path f = file();
      long stamp;
      try {
         stamp = Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : -1L;
      } catch (Exception e) {
         stamp = -1L;
      }

      if (stamp == loadedStamp) {
         return;
      }

      loadedStamp = stamp;
      if (stamp == -1L) {
         save(f);
         return;
      }

      try {
         JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
         forOp = !o.has("enableCheatModeForOp") || o.get("enableCheatModeForOp").getAsBoolean();
         forCreative = !o.has("enableCheatModeForCreative") || o.get("enableCheatModeForCreative").getAsBoolean();
         forGive = o.has("enableCheatModeForGive") && o.get("enableCheatModeForGive").getAsBoolean();
      } catch (Exception e) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not read {}: {}", f, e.toString());
      }
   }

   private static void save(Path f) {
      try {
         JsonObject o = new JsonObject();
         o.addProperty("enableCheatModeForOp", forOp);
         o.addProperty("enableCheatModeForCreative", forCreative);
         o.addProperty("enableCheatModeForGive", forGive);
         Files.createDirectories(f.getParent());
         Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
         Files.writeString(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(o), StandardCharsets.UTF_8);
         try {
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
         } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
         }

         loadedStamp = Files.getLastModifiedTime(f).toMillis();
      } catch (Exception e) {
         TrulyEnoughItems.LOGGER.warn("[TEI] Could not write {}: {}", f, e.toString());
      }
   }
}
