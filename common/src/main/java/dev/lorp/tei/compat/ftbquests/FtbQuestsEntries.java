package dev.lorp.tei.compat.ftbquests;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

final class FtbQuestsEntries {
   static final FtbQuestsEntries.Snapshot EMPTY = new FtbQuestsEntries.Snapshot(List.of(), List.of());

   private FtbQuestsEntries() {
   }

   static record CrateEntry(String id, ItemStack crate, Component title, List<FtbQuestsEntries.CrateReward> rewards) {
   }

   static record CrateReward(ItemStack stack, float chance) {
   }

   static record QuestEntry(long id, Component title, ItemStack icon, List<FtbQuestsEntries.TaskItems> tasks, List<FtbQuestsEntries.RewardSlot> rewards) {
   }

   /**
    * One reward slot. Several stacks = the quest gives one of them (a choice or random table), cycled in the slot;
    * min/max per stack = how many it gives (FTB's count .. count + random bonus).
    */
   static record RewardSlot(List<ItemStack> stacks, int[] min, int[] max, @org.jetbrains.annotations.Nullable Component note) {
      static RewardSlot single(ItemStack s, int min, int max) {
         return new RewardSlot(List.of(s), new int[]{min}, new int[]{max}, null);
      }
   }

   static record Snapshot(List<FtbQuestsEntries.QuestEntry> quests, List<FtbQuestsEntries.CrateEntry> crates) {
   }

   static record TaskItems(List<ItemStack> items, long count) {
   }
}
