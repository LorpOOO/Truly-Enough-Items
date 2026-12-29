package dev.lorp.tei.effect;

import dev.lorp.tei.core.IndexManager;
import java.util.ArrayList;
import java.util.List;

public final class EffectData {
   private static volatile List<EffectProviderRecipe> effects = List.of();
   private static volatile List<PotionProviderRecipe> potions = List.of();
   private static final List<EffectProviderRecipe> PENDING_EFFECTS = new ArrayList<>();
   private static final List<PotionProviderRecipe> PENDING_POTIONS = new ArrayList<>();

   private EffectData() {
   }

   public static List<EffectProviderRecipe> effects() {
      return effects;
   }

   public static List<PotionProviderRecipe> potions() {
      return potions;
   }

   public static void receive(EffectNetwork.EffectSyncPayload chunk) {
      if (chunk.first()) {
         PENDING_EFFECTS.clear();
         PENDING_POTIONS.clear();
      }

      PENDING_EFFECTS.addAll(chunk.effects());
      PENDING_POTIONS.addAll(chunk.potions());
      if (chunk.last()) {
         effects = List.copyOf(PENDING_EFFECTS);
         potions = List.copyOf(PENDING_POTIONS);
         PENDING_EFFECTS.clear();
         PENDING_POTIONS.clear();
         IndexManager.markDirty();
      }
   }

   public static void clear() {
      effects = List.of();
      potions = List.of();
      PENDING_EFFECTS.clear();
      PENDING_POTIONS.clear();
   }
}
