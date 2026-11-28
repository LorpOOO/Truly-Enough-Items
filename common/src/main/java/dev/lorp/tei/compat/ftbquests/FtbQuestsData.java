package dev.lorp.tei.compat.ftbquests;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.item.MissingItem;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.loot.LootCrate;
import dev.ftb.mods.ftbquests.quest.loot.RewardTable;
import dev.ftb.mods.ftbquests.quest.loot.WeightedReward;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import dev.ftb.mods.ftbquests.quest.reward.RandomReward;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.lorp.tei.client.ModIngredientStacks;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class FtbQuestsData {
   private static final Pattern ITEM_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
   /** Non-item rewards (XP, commands, currency, stages...) shown as their quest-book icon, titled as in the book. */
   private static final ModIngredientStacks.Handler REWARD = new ModIngredientStacks.Handler() {
      @Override
      public void render(GuiGraphics g, Object ingredient) {
         ((Reward)ingredient).getIcon().draw(g, 0, 0, 16, 16);
      }

      @Override
      public List<Component> tooltip(Object ingredient) {
         return List.of(((Reward)ingredient).getTitle());
      }

      @Override
      public String name(Object ingredient) {
         return ((Reward)ingredient).getTitle().getString();
      }

      @Override
      public String namespace(Object ingredient) {
         return "ftbquests";
      }

      @Override
      public String uid(Object ingredient) {
         return ((Reward)ingredient).getCodeString();
      }
   };

   private FtbQuestsData() {
   }

   static FtbQuestsEntries.Snapshot read() {
      if (!ClientQuestFile.exists()) {
         return FtbQuestsEntries.EMPTY;
      } else {
         ClientQuestFile file = ClientQuestFile.INSTANCE;
         TeamData team = file.selfTeamData;
         boolean editor = ClientQuestFile.canClientPlayerEdit();
         List<FtbQuestsEntries.QuestEntry> quests = new ArrayList<>();
         file.forAllQuests(q -> {
            try {
               if (!editor && (team == null || !q.isVisible(team))) {
                  return;
               }

               FtbQuestsEntries.QuestEntry ex = quest(q);
               if (ex != null) {
                  quests.add(ex);
               }
            } catch (Throwable var5) {
            }
         });
         List<FtbQuestsEntries.CrateEntry> crates = new ArrayList<>();

         for (LootCrate crate : LootCrate.getLootCrates(true).values()) {
            try {
               FtbQuestsEntries.CrateEntry e = crate(crate);
               if (e != null) {
                  crates.add(e);
               }
            } catch (Throwable var8) {
            }
         }

         return new FtbQuestsEntries.Snapshot(List.copyOf(quests), List.copyOf(crates));
      }
   }

   private static FtbQuestsEntries.QuestEntry quest(Quest q) {
      List<FtbQuestsEntries.TaskItems> tasks = new ArrayList<>();
      Map<String, ItemStack> missing = new LinkedHashMap<>();
      boolean unresolved = false;

      for (Task t : q.getTasks()) {
         if (t instanceof ItemTask) {
            ItemTask it = (ItemTask)t;
            List<ItemStack> valid = new ArrayList<>();

            for (ItemStack s : it.getValidDisplayItems()) {
               ItemStack r = resolve(s, missing);
               if (!r.isEmpty()) {
                  valid.add(r.copyWithCount(1));
               }
            }

            if (!valid.isEmpty()) {
               tasks.add(new FtbQuestsEntries.TaskItems(valid, Math.max(1L, it.getMaxProgress())));
            } else if (!it.getValidDisplayItems().isEmpty()) {
               unresolved = true;
            }
         }
      }

      // Every item task points at an item that does not exist in this pack: FTB itself only shows "?" for it.
      if (unresolved && tasks.isEmpty()) {
         return null;
      } else {
         List<FtbQuestsEntries.RewardSlot> rewards = new ArrayList<>();

         for (Reward r : q.getRewards()) {
            rewardStacks(r, rewards, missing);
         }

         // A quest that gives nothing is not a recipe: TEI shows only quests with at least one reward
         if (rewards.isEmpty()) {
            return null;
         } else {
            ItemStack icon = resolve(stackOf(q.getIcon()), missing);
            if (icon.isEmpty()) {
               icon = !tasks.isEmpty() ? tasks.getFirst().items().getFirst() : new ItemStack(Items.BOOK);
            }

            return new FtbQuestsEntries.QuestEntry(q.id, title(q.getTitle(), missing), icon, tasks, rewards);
         }
      }
   }

   /**
    * FTB Quests replaces an item it cannot parse (unknown id, or components that no longer decode) with its "?" missing
    * item, named after the original id. Recover the plain item while that id still exists; EMPTY when it does not.
    */
   private static ItemStack resolve(ItemStack s, Map<String, ItemStack> missing) {
      if (s.isEmpty() || !(s.getItem() instanceof MissingItem)) {
         return s;
      } else {
         String desc = s.getHoverName().getString();
         ItemStack found = ItemStack.EMPTY;
         Matcher m = ITEM_ID.matcher(desc);
         if (m.find()) {
            ResourceLocation id = ResourceLocation.tryParse(m.group());
            Optional<Item> item = id == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(id);
            if (item.isPresent() && item.get() != Items.AIR && !(item.get() instanceof MissingItem)) {
               found = new ItemStack(item.get(), Math.max(1, s.getCount()));
            }
         }

         missing.putIfAbsent(desc, found);
         return found;
      }
   }

   /** A quest without its own title is named after its first task, i.e. after the missing item's raw description. */
   private static Component title(Component title, Map<String, ItemStack> missing) {
      String t = title.getString();

      for (Map.Entry<String, ItemStack> e : missing.entrySet()) {
         if (!e.getValue().isEmpty() && t.contains(e.getKey())) {
            return Component.literal(t.replace(e.getKey(), e.getValue().getHoverName().getString()));
         }
      }

      return title;
   }

   private static void rewardStacks(Reward r, List<FtbQuestsEntries.RewardSlot> out, Map<String, ItemStack> missing) {
      int before = out.size();
      if (r instanceof ItemReward ir) {
         ItemStack s = resolve(ir.getItem(), missing);
         if (!s.isEmpty()) {
            int min = Math.max(1, ir.getCount());
            out.add(FtbQuestsEntries.RewardSlot.single(s.copyWithCount(min), min, min + randomBonus(ir)));
         }

         return;
      } else if (r instanceof RandomReward rr) {
         RewardTable table = rr.getTable();
         LootCrate crate = table == null ? null : table.getLootCrate();
         if (crate != null) {
            out.add(FtbQuestsEntries.RewardSlot.single(crate.createStack(), 1, 1));
         } else if (table != null) {
            // "All table" gives every entry: separate slots. Choice / random / loot give one entry: one slot cycling them.
            boolean all = r instanceof dev.ftb.mods.ftbquests.quest.reward.AllTableReward;
            List<ItemStack> stacks = new ArrayList<>();
            List<int[]> ranges = new ArrayList<>();

            for (WeightedReward w : table.getWeightedRewards()) {
               if (w.getReward() instanceof ItemReward irx) {
                  ItemStack s = resolve(irx.getItem(), missing);
                  if (!s.isEmpty()) {
                     int min = Math.max(1, irx.getCount());
                     int max = min + randomBonus(irx);
                     if (all) {
                        out.add(FtbQuestsEntries.RewardSlot.single(s.copyWithCount(min), min, max));
                     } else {
                        stacks.add(s.copyWithCount(min));
                        ranges.add(new int[]{min, max});
                     }
                  }
               }
            }

            if (stacks.size() == 1) {
               out.add(FtbQuestsEntries.RewardSlot.single(stacks.getFirst(), ranges.getFirst()[0], ranges.getFirst()[1]));
            } else if (!stacks.isEmpty()) {
               int[] min = new int[stacks.size()];
               int[] max = new int[stacks.size()];

               for (int i = 0; i < stacks.size(); i++) {
                  min[i] = ranges.get(i)[0];
                  max[i] = ranges.get(i)[1];
               }

               Component note = Component.translatable(
                  r instanceof dev.ftb.mods.ftbquests.quest.reward.ChoiceReward ? "tei.ftbquests.choice" : "tei.ftbquests.random"
               );
               out.add(new FtbQuestsEntries.RewardSlot(List.copyOf(stacks), min, max, note));
            }
         }
      }

      if (out.size() == before) {
         try {
            if (!r.getIcon().isEmpty()) {
               out.add(FtbQuestsEntries.RewardSlot.single(ModIngredientStacks.carrier("ftbquests:reward", "ftbquests:reward", r, REWARD), 1, 1));
            }
         } catch (Throwable var10) {
         }
      }
   }

   private static java.lang.reflect.Field randomBonusField;
   private static boolean randomBonusMissing;

   /** ItemReward gives count + random(0..randomBonus); FTB has no getter for the bonus. */
   private static int randomBonus(ItemReward r) {
      if (!randomBonusMissing) {
         try {
            if (randomBonusField == null) {
               randomBonusField = ItemReward.class.getDeclaredField("randomBonus");
               randomBonusField.setAccessible(true);
            }

            return Math.max(0, randomBonusField.getInt(r));
         } catch (Throwable var2) {
            randomBonusMissing = true;
         }
      }

      return 0;
   }

   private static FtbQuestsEntries.CrateEntry crate(LootCrate crate) {
      RewardTable table = crate.getTable();
      if (table == null) {
         return null;
      } else {
         float total = table.getTotalWeight(true);
         List<FtbQuestsEntries.CrateReward> rewards = new ArrayList<>();

         for (WeightedReward w : table.getWeightedRewards()) {
            Reward chance = w.getReward();
            if (chance instanceof ItemReward) {
               ItemReward ir = (ItemReward)chance;
               ItemStack s = resolve(ir.getItem(), new LinkedHashMap<>());
               if (!s.isEmpty()) {
                  float chancex = total > 0.0F ? Math.min(1.0F, w.getWeight() / total) : 1.0F;
                  rewards.add(new FtbQuestsEntries.CrateReward(s.copyWithCount(Math.max(1, ir.getCount())), chancex));
               }
            }
         }

         return rewards.isEmpty() ? null : new FtbQuestsEntries.CrateEntry(crate.getStringID(), crate.createStack(), table.getTitle(), rewards);
      }
   }

   private static ItemStack stackOf(Icon icon) {
      return icon instanceof ItemIcon ii ? ii.getStack().copyWithCount(1) : ItemStack.EMPTY;
   }

   static void openQuest(long id) {
      if (ClientQuestFile.exists()) {
         Quest q = ClientQuestFile.INSTANCE.getQuest(id);
         if (q != null) {
            ClientQuestFile.openGui(q, true);
         }
      }
   }
}
