package dev.lorp.tei.client;

import dev.lorp.tei.core.IndexManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /tei why <item id | @modid>}: tells why items are or are not in TEI's item list (not in the index, removed by a
 * JEI plugin, hidden by an EMI/KubeJS filter, by config/tei/hidden.json or by the player).
 */
public final class TeiWhy {
   private static final int MAX_LINES = 40;

   private TeiWhy() {
   }

   public static int run(String query) {
      String q = query.trim();
      List<Item> items = new ArrayList<>();
      if (q.startsWith("@")) {
         String mod = q.substring(1);
         for (Item it : BuiltInRegistries.ITEM) {
            if (BuiltInRegistries.ITEM.getKey(it).getNamespace().equals(mod)) {
               items.add(it);
            }
         }
      } else {
         ResourceLocation id = ResourceLocation.tryParse(q.contains(":") ? q : "minecraft:" + q);
         if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
            items.add(BuiltInRegistries.ITEM.get(id));
         }
      }

      if (items.isEmpty()) {
         say(Component.literal("[TEI] No registered item matches " + q).withStyle(ChatFormatting.RED));
         return 0;
      }

      List<ItemStack> list = IndexManager.get().itemList();
      List<ItemStack> creative = new ArrayList<>();
      try {
         creative.addAll(CreativeModeTabs.searchTab().getDisplayItems());
      } catch (Throwable ignored) {
      }

      say(Component.literal("[TEI] " + items.size() + " item(s); index has " + list.size() + " entries").withStyle(ChatFormatting.GOLD));
      int lines = 0;

      for (Item item : items) {
         if (lines++ >= MAX_LINES) {
            say(Component.literal("... " + (items.size() - MAX_LINES) + " more").withStyle(ChatFormatting.GRAY));
            break;
         }

         String id = BuiltInRegistries.ITEM.getKey(item).toString();
         int inList = 0;
         ItemStack sample = null;
         for (ItemStack s : list) {
            if (s.getItem() == item) {
               inList++;
               if (sample == null) {
                  sample = s;
               }
            }
         }

         boolean inCreative = creative.stream().anyMatch(s -> s.getItem() == item);
         List<String> why = sample != null ? HiddenStacks.reasons(sample) : HiddenStacks.reasons(new ItemStack(item));
         String state;
         ChatFormatting color;
         if (inList == 0) {
            state = "NOT in the index" + (inCreative ? "" : ", not in creative tabs");
            color = ChatFormatting.RED;
         } else if (!why.isEmpty()) {
            state = "in index (" + inList + "), hidden: " + String.join("; ", why);
            color = ChatFormatting.YELLOW;
         } else {
            state = "shown (" + inList + " in index)" + (inCreative ? "" : ", not in creative tabs");
            color = ChatFormatting.GREEN;
         }

         say(Component.literal(id + ": ").withStyle(ChatFormatting.WHITE).append(Component.literal(state).withStyle(color)));
      }

      return 1;
   }

   private static void say(Component c) {
      Minecraft.getInstance().gui.getChat().addMessage(c);
   }
}
