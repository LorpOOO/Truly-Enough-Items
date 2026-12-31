package mezz.jei.common.transfer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.helpers.IStackHelper;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class RecipeTransferUtil {
   private static final int MOST_STEPS = 20000;

   private RecipeTransferUtil() {
   }

   public static RecipeTransferOperationsResult getRecipeTransferOperations(
      IStackHelper stackhelper, Map<Slot, ItemStack> availableItemStacks, List<IRecipeSlotView> requiredItemStacks, List<Slot> craftingSlots
   ) {
      RecipeTransferOperationsResult out = new RecipeTransferOperationsResult();
      Map<Object, List<Slot>> sources = new HashMap<>();
      Map<Object, Integer> left = new HashMap<>();
      availableItemStacks.forEach((slot, stack) -> {
         if (!stack.isEmpty()) {
            Object uid = stackhelper.getUidForStack(stack, UidContext.Recipe);
            sources.computeIfAbsent(uid, k -> new ArrayList<>()).add(slot);
            left.merge(uid, stack.getCount(), Integer::sum);
         }
      });
      Map<IRecipeSlotView, Map<Object, Integer>> accepted = new IdentityHashMap<>();
      List<RecipeTransferUtil.Need> needs = new ArrayList<>();

      for (int i = 0; i < requiredItemStacks.size(); i++) {
         IRecipeSlotView view = requiredItemStacks.get(i);
         if (!view.isEmpty()) {
            Map<Object, Integer> counts = accepted.computeIfAbsent(view, v -> accepted(v, stackhelper));
            List<Object> choices = counts.keySet()
               .stream()
               .filter(uid -> left.getOrDefault(uid, 0) >= counts.get(uid))
               .sorted(Comparator.comparingInt((Object uid) -> -left.get(uid)))
               .toList();
            if (choices.isEmpty()) {
               out.missingItems.add(view);
            } else {
               needs.add(new RecipeTransferUtil.Need(view, craftingSlots.get(i), counts, choices));
            }
         }
      }

      if (!out.missingItems.isEmpty()) {
         return out;
      }

      List<RecipeTransferUtil.Need> order = new ArrayList<>(needs);
      order.sort(Comparator.comparingInt(n -> n.choices.size()));
      Map<RecipeTransferUtil.Need, Object> picked = new IdentityHashMap<>();
      Map<RecipeTransferUtil.Need, Object> best = new IdentityHashMap<>();
      if (!assign(order, 0, left, picked, best, new int[]{MOST_STEPS})) {
         for (RecipeTransferUtil.Need n : needs) {
            if (!best.containsKey(n)) {
               out.missingItems.add(n.view);
            }
         }

         return out;
      }

      Map<Slot, Integer> remaining = new HashMap<>();
      availableItemStacks.forEach((slot, stack) -> remaining.put(slot, stack.getCount()));
      sources.values().forEach(l -> l.sort(Comparator.comparingInt((Slot s) -> availableItemStacks.get(s).getCount()).thenComparingInt(s -> s.index)));

      for (RecipeTransferUtil.Need n : needs) {
         Object uid = picked.get(n);
         int wanted = n.counts.get(uid);

         for (Slot s : sources.get(uid)) {
            int take = Math.min(wanted, remaining.get(s));
            if (take > 0) {
               remaining.merge(s, -take, Integer::sum);
               out.results.add(new TransferOperation(s.index, n.target.index, take));
               wanted -= take;
            }

            if (wanted == 0) {
               break;
            }
         }
      }

      return out;
   }

   private static boolean assign(
      List<RecipeTransferUtil.Need> needs,
      int at,
      Map<Object, Integer> left,
      Map<RecipeTransferUtil.Need, Object> picked,
      Map<RecipeTransferUtil.Need, Object> best,
      int[] steps
   ) {
      if (picked.size() > best.size()) {
         best.clear();
         best.putAll(picked);
      }

      if (at == needs.size()) {
         return picked.size() == needs.size();
      }

      RecipeTransferUtil.Need n = needs.get(at);

      for (Object uid : n.choices) {
         int count = n.counts.get(uid);
         if (left.get(uid) >= count && steps[0]-- > 0) {
            left.merge(uid, -count, Integer::sum);
            picked.put(n, uid);
            if (assign(needs, at + 1, left, picked, best, steps)) {
               return true;
            }

            picked.remove(n);
            left.merge(uid, count, Integer::sum);
         }
      }

      if (steps[0]-- > 0) {
         assign(needs, at + 1, left, picked, best, steps);
      }

      return false;
   }

   private static Map<Object, Integer> accepted(IRecipeSlotView view, IStackHelper stackhelper) {
      Map<Object, Integer> counts = new LinkedHashMap<>();
      view.getItemStacks()
         .forEach(stack -> counts.merge(stackhelper.getUidForStack(stack, UidContext.Recipe), Math.max(1, stack.getCount()), Math::max));
      return counts;
   }

   private static final class Need {
      private final IRecipeSlotView view;
      private final Slot target;
      private final Map<Object, Integer> counts;
      private final List<Object> choices;

      private Need(IRecipeSlotView view, Slot target, Map<Object, Integer> counts, List<Object> choices) {
         this.view = view;
         this.target = target;
         this.counts = counts;
         this.choices = choices;
      }
   }
}
