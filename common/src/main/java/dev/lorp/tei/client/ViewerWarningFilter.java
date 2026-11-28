package dev.lorp.tei.client;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class ViewerWarningFilter {
   private ViewerWarningFilter() {
   }

   public static boolean isViewerWarning(Component message) {
      if (hasViewerKey(message)) {
         return true;
      } else {
         String text = message.getString().toLowerCase(Locale.ROOT);
         boolean namesViewer = text.matches("(?s).*\\bemi\\b.*")
            || text.contains("just enough items")
            || text.contains("roughly enough items")
            || text.contains(" jei")
            || text.contains(" rei")
            || text.contains("recipe viewer");
         boolean nags = text.contains("recommend")
            || text.contains("please install")
            || text.contains("not installed")
            || text.contains("is required")
            || text.contains("won't be able to view")
            || text.contains("cannot view the recipes");
         return namesViewer && nags;
      }
   }

   private static boolean hasViewerKey(Component c) {
      if (c.getContents() instanceof TranslatableContents t) {
         String key = t.getKey().toLowerCase(Locale.ROOT);
         if (key.endsWith(".noemi")
            || key.contains("no_emi")
            || key.contains("nojei")
            || key.contains("no_jei")
            || key.contains("no_recipe_viewer")
            || key.contains("norecipeviewer")) {
            return true;
         }

         for (Object arg : t.getArgs()) {
            if (arg instanceof Component a && hasViewerKey(a)) {
               return true;
            }
         }
      }

      for (Component sibling : c.getSiblings()) {
         if (hasViewerKey(sibling)) {
            return true;
         }
      }

      return false;
   }
}
