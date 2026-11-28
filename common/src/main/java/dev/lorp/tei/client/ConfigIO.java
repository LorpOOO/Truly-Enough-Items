package dev.lorp.tei.client;

import dev.lorp.tei.TrulyEnoughItems;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class ConfigIO {
   private ConfigIO() {
   }

   public static void writeAtomic(Path file, String content) throws IOException {
      Path dir = file.toAbsolutePath().getParent();
      if (dir != null) {
         Files.createDirectories(dir);
      }

      Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
      Files.writeString(tmp, content, StandardCharsets.UTF_8);

      try {
         Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException var7) {
         Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException var8) {
         try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
         } catch (IOException var6) {
            var6.addSuppressed(var8);
            Files.deleteIfExists(tmp);
            throw var6;
         }
      }
   }

   public static boolean backupCorrupt(Path file) {
      try {
         if (!Files.exists(file)) {
            return true;
         } else {
            Path bak = file.resolveSibling(file.getFileName() + ".bak");
            if (Files.exists(bak)) {
               if (Files.mismatch(file, bak) == -1L) {
                  return true;
               }

               bak = file.resolveSibling(file.getFileName() + "." + System.currentTimeMillis() + ".bak");
            }

            Files.copy(file, bak);
            TrulyEnoughItems.LOGGER.warn("[TEI] {} could not be read; a copy was kept as {}", file, bak.getFileName());
            return true;
         }
      } catch (IOException var2) {
         TrulyEnoughItems.LOGGER.error("[TEI] Could not back up {}", file, var2);
         return false;
      }
   }
}
