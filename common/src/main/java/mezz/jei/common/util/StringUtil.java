package mezz.jei.common.util;

import java.util.Collection;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class StringUtil {
   private StringUtil() {
   }

   public static Component stripStyling(Component component) {
      MutableComponent text = component.plainCopy();
      component.getSiblings().forEach(sibling -> text.append(stripStyling(sibling)));
      return text;
   }

   public static String removeChatFormatting(String string) {
      return ChatFormatting.stripFormatting(string);
   }

   public static String intsToString(Collection<Integer> indexes) {
      return indexes.stream().sorted().map(String::valueOf).collect(Collectors.joining(", "));
   }
}
