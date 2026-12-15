package dev.lorp.tei.client;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.platform.Services;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.lorp.tei.core.SearchIndex;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class TooltipHandler {
   private static final int MAX_RAW_LINES = 12;
   @Nullable
   private static TeiDisplay outputContext;

   private TooltipHandler() {
   }

   public static List<Component> outputTooltip(TeiDisplay d, Supplier<List<Component>> build) {
      outputContext = d;

      List var2;
      try {
         var2 = build.get();
      } finally {
         outputContext = null;
      }

      return var2;
   }

   public static void onTooltip(ItemStack stack, List<Component> tooltip, boolean inWorld) {
      List<Component> modTip = ModIngredientStacks.tooltip(stack);
      if (modTip != null) {
         tooltip.clear();
         tooltip.addAll(modTip);
         String name = modName(ModIngredientStacks.namespace(stack));
         // appendModId: the mod's name on fluids and other non-item stacks (appendItemModId covers items).
         if (!TeiConfig.APPEND_MOD_ID.get() || hasLine(modTip, name)) {
            return;
         }

         tooltip.add(Component.literal(name).withStyle(ChatFormatting.BLUE));
      } else if (inWorld) {
         extraLines(stack, tooltip);
      }

      if (modTip == null && inWorld && TeiConfig.APPEND_ITEM_MOD_ID.get()) {
         if (!stack.isEmpty()) {
            String ns = BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
            String name = modName(ns);
            if (hasLine(tooltip, name)) {
               return;
            }

            tooltip.add(Component.literal(name).withStyle(ChatFormatting.BLUE));
         }
      }
   }

   /**
    * Search aliases (with advanced tooltips on, like other debug-ish lines) and the creative tabs the item is in. Added
    * before the mod name, which stays the last line.
    */
   private static void extraLines(ItemStack stack, List<Component> tooltip) {
      if (stack.isEmpty()) {
         return;
      }

      try {
         if (TeiConfig.SHOW_SEARCH_ALIASES.get() && Minecraft.getInstance().options.advancedItemTooltips) {
            List<String> aliases = TeiAliases.of(stack);
            if (!aliases.isEmpty()) {
               tooltip.add(Component.translatable("tei.tooltip.aliases", String.join(", ", aliases)).withStyle(ChatFormatting.DARK_GRAY));
            }
         }

         if (TeiConfig.SHOW_CREATIVE_TAB_NAMES.get()) {
            List<Component> tabs = SearchIndex.creativeTabNames(stack);
            if (!tabs.isEmpty()) {
               MutableComponent line = Component.empty();

               for (int i = 0; i < tabs.size(); i++) {
                  if (i > 0) {
                     line.append(", ");
                  }

                  line.append(tabs.get(i));
               }

               tooltip.add(Component.translatable("tei.tooltip.creative_tabs", line).withStyle(ChatFormatting.DARK_GRAY));
            }
         }
      } catch (Throwable ignored) {
      }
   }

   /**
    * Whether a line already reads {@code text}. Runs on every frame a tooltip is shown, so it never resolves a line
    * to a string: only plain-text lines are compared, piece by piece (a mod-name line is always plain text, and
    * resolving translatable lines is what makes {@code getString()} expensive, e.g. with Text Animator installed).
    */
   private static boolean hasLine(List<Component> lines, String text) {
      for (Component line : lines) {
         if (plainEquals(line, text)) {
            return true;
         }
      }

      return false;
   }

   private static boolean plainEquals(Component line, String text) {
      if (line.getContents() instanceof PlainTextContents.LiteralContents lit) {
         List<Component> siblings = line.getSiblings();
         if (siblings.isEmpty()) {
            return lit.text().equals(text);
         } else if (!text.startsWith(lit.text())) {
            return false;
         } else {
            StringBuilder sb = new StringBuilder(text.length()).append(lit.text());

            for (Component sib : siblings) {
               if (!(sib.getContents() instanceof PlainTextContents.LiteralContents sl) || !sib.getSiblings().isEmpty()) {
                  return false;
               }

               sb.append(sl.text());
               if (sb.length() > text.length()) {
                  return false;
               }
            }

            return sb.toString().equals(text);
         }
      } else {
         return line.getContents() == PlainTextContents.EMPTY && line.getSiblings().size() == 1 && plainEquals(line.getSiblings().getFirst(), text);
      }
   }

   public static String categoryMod(TeiCategory c) {
      String ns = c.id().getNamespace();
      if (ns.equals("tei")) {
         ns = BuiltInRegistries.ITEM.getKey(c.icon().getItem()).getNamespace();
      }

      return modName(ns);
   }

   public static String modName(String namespace) {
      if (namespace.equals("minecraft")) {
         return "Minecraft";
      } else {
         if (TrulyEnoughItems.isBuiltIn(namespace)) {
            namespace = "tei";
         }

         return Services.PLATFORM.modName(namespace).orElse(namespace);
      }
   }

   public static Optional<TooltipComponent> rawImage(TeiDisplay d, ItemStack stack) {
      return !stack.isEmpty() && TeiConfig.SHOW_RAW_MATERIALS.get() && d.usableForRecipeTree()
         ? Optional.ofNullable(CostTooltip.of(d, stack.getItem()))
         : Optional.empty();
   }
}
