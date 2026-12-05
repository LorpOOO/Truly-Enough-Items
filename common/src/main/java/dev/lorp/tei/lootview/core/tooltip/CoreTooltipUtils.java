package dev.lorp.tei.lootview.core.tooltip;

import dev.lorp.tei.lootview.core.api.ICoreServerUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class CoreTooltipUtils {
   @NotNull
   public static List<Component> toComponents(List<TooltipNode> tooltip, int pad, boolean showAdvancedTooltip) {
      List<Component> components = new ArrayList<>();

      for (TooltipNode node : tooltip) {
         components.addAll(toComponents(node, pad, showAdvancedTooltip));
      }

      return components;
   }

   @NotNull
   public static List<Component> toComponents(TooltipNode tooltip, int pad, boolean showAdvancedTooltip) {
      return tooltip.getComponents(pad, showAdvancedTooltip);
   }

   @NotNull
   public static <T, TServerUtils extends ICoreServerUtils<TServerUtils>> TooltipBuilder getBuiltInRegistryTooltip(
      TServerUtils utils, Registry<T> registry, T value
   ) {
      return utils.getValueTooltip(utils, registry.getKey(value));
   }
}
