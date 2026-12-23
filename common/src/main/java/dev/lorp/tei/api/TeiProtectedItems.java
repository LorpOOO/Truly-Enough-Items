package dev.lorp.tei.api;

import dev.lorp.tei.TrulyEnoughItems;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Stacks another mod wants TEI to leave alone for a player, such as items the player marked as kept in their inventory.
 *
 * <p>TEI moves items without vanilla slot clicks in a few places, so a mod that guards clicks never sees those moves. For a
 * protected stack TEI:
 * <ul>
 *   <li>never takes it as an ingredient when it fills a recipe (+), on the server or in the client's click fill;</li>
 *   <li>never deletes it from the cursor (the delete area / key) and never replaces it on the cursor with a cheated item.</li>
 * </ul>
 *
 * <p>Register from common code on both sides (the server check is the one that counts; the client one avoids a flicker),
 * only when TEI is loaded, for example:
 * <pre>{@code
 * if (isModLoaded("tei")) TeiProtectedItems.register((player, stack) -> isMyFavorite(player, stack));
 * }</pre>
 * The rule is asked on the server thread or the client thread, with a non-empty stack. It should be cheap and must not change
 * the stack.
 */
public final class TeiProtectedItems {
   private static final List<BiPredicate<Player, ItemStack>> RULES = new CopyOnWriteArrayList<>();
   private static volatile boolean warned;

   private TeiProtectedItems() {
   }

   /** Adds a rule: it returns true for a stack TEI must leave alone for that player. */
   public static void register(BiPredicate<Player, ItemStack> rule) {
      RULES.add(java.util.Objects.requireNonNull(rule, "rule"));
   }

   /** True when some registered rule protects this stack for this player. A rule that throws counts as not protecting. */
   public static boolean isProtected(Player player, ItemStack stack) {
      if (player == null || stack == null || stack.isEmpty() || RULES.isEmpty()) {
         return false;
      }

      for (BiPredicate<Player, ItemStack> rule : RULES) {
         try {
            if (rule.test(player, stack)) {
               return true;
            }
         } catch (RuntimeException e) {
            if (!warned) {
               warned = true;
               TrulyEnoughItems.LOGGER.warn("[TEI] A protected-items rule failed; treating the stack as not protected (logged once)", e);
            }
         }
      }

      return false;
   }
}
