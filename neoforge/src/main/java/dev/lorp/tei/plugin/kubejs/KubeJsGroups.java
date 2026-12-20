package dev.lorp.tei.plugin.kubejs;

import dev.latvian.mods.kubejs.client.KubeSessionData;
import dev.latvian.mods.kubejs.plugin.builtin.event.RecipeViewerEvents;
import dev.latvian.mods.kubejs.recipe.viewer.GroupEntriesKubeEvent;
import dev.latvian.mods.kubejs.recipe.viewer.RecipeViewerEntryType;
import dev.latvian.mods.kubejs.recipe.viewer.server.RecipeViewerData;
import dev.latvian.mods.kubejs.recipe.viewer.server.ItemData.Group;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.rhino.Context;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.FluidIngredients;
import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.TeiGroups;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public final class KubeJsGroups implements TeiGroups.Provider {
   private KubeJsGroups() {
   }

   public static void register() {
      TeiGroups.addProvider(new KubeJsGroups());
   }

   @Override
   public void collect(List<TeiGroups.Group> out) {
      RecipeViewerData remote = null;

      try {
         KubeSessionData session = KubeSessionData.of(Minecraft.getInstance());
         if (session != null) {
            remote = session.recipeViewerData;
         }
      } catch (Throwable var7) {
         TrulyEnoughItems.LOGGER.debug("[TEI] No KubeJS session data: {}", var7.toString());
      }

      if (remote != null) {
         for (Group g : remote.itemData().groupedEntries()) {
            try {
               out.add(new TeiGroups.Group(g.groupId(), g.description(), itemMatcher(g.filter()::test), null));
            } catch (Throwable var8) {
               TrulyEnoughItems.LOGGER.warn("[TEI] KubeJS item group skipped: {}", var8.toString());
            }
         }

         for (dev.latvian.mods.kubejs.recipe.viewer.server.FluidData.Group g : remote.fluidData().groupedEntries()) {
            try {
               out.add(new TeiGroups.Group(g.groupId(), g.description(), fluidMatcher(g.filter()::test), null));
            } catch (Throwable var8) {
               TrulyEnoughItems.LOGGER.warn("[TEI] KubeJS fluid group skipped: {}", var8.toString());
            }
         }
      }

      for (RecipeViewerEntryType type : (List<RecipeViewerEntryType>)RecipeViewerEntryType.ALL_TYPES.get()) {
         if (RecipeViewerEvents.GROUP_ENTRIES.hasListeners(type)) {
            try {
               RecipeViewerEvents.GROUP_ENTRIES.post(ScriptType.CLIENT, type, new KubeJsGroups.Event(type, out));
            } catch (Throwable var6) {
               TrulyEnoughItems.LOGGER.error("[TEI] KubeJS groupEntries ({}) failed", type.id, var6);
            }
         }
      }
   }

   private static final java.util.concurrent.atomic.AtomicBoolean PREDICATE_FAILED = new java.util.concurrent.atomic.AtomicBoolean();

   private static Predicate<ItemStack> guarded(Predicate<ItemStack> matcher) {
      return s -> {
         try {
            return matcher.test(s);
         } catch (Throwable var3) {
            if (!PREDICATE_FAILED.getAndSet(true)) {
               TrulyEnoughItems.LOGGER.warn("[TEI] A KubeJS group filter threw; treated as no match (logged once)", var3);
            }

            return false;
         }
      };
   }

   private static Predicate<ItemStack> itemMatcher(Predicate<ItemStack> filter) {
      return guarded(s -> !ModIngredientStacks.isCarrier(s) && filter.test(s));
   }

   private static Predicate<ItemStack> fluidMatcher(Predicate<FluidStack> filter) {
      return guarded(s -> {
         Fluid f = FluidIngredients.fluidOf(s);
         return f != null && filter.test(new FluidStack(f, 1000));
      });
   }

   private static Predicate<ItemStack> customMatcher(Predicate filter) {
      return guarded(s -> {
         ModIngredientStacks.Entry e = ModIngredientStacks.entry(s);
         if (e != null && !"tei:fluid".equals(e.typeId())) {
            try {
               return filter.test(e.ingredient());
            } catch (ClassCastException var4) {
               return false;
            }
         } else {
            return false;
         }
      });
   }

   public static final class Event implements GroupEntriesKubeEvent {
      private final RecipeViewerEntryType type;
      private final List<TeiGroups.Group> out;

      Event(RecipeViewerEntryType type, List<TeiGroups.Group> out) {
         this.type = type;
         this.out = out;
      }

      public void group(Context cx, Object filter, ResourceLocation groupId, Component description) {
         Predicate predicate = (Predicate)this.type.wrapPredicate(cx, filter);
         Predicate<ItemStack> matcher = this.type == RecipeViewerEntryType.ITEM
            ? KubeJsGroups.itemMatcher(predicate)
            : (this.type == RecipeViewerEntryType.FLUID ? KubeJsGroups.fluidMatcher(predicate) : KubeJsGroups.customMatcher(predicate));
         this.out.add(new TeiGroups.Group(groupId, description, matcher, null));
      }
   }
}
