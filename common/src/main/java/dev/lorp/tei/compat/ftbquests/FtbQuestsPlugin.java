package dev.lorp.tei.compat.ftbquests;

import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.ITeiPlugin;
import dev.lorp.tei.api.TeiCategory;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.api.TeiPlugin;
import dev.lorp.tei.api.TeiRegistry;
import dev.lorp.tei.api.TeiSlot;
import dev.lorp.tei.client.gui.TeiDraw;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.core.RecipeIndex;
import dev.lorp.tei.platform.Services;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

@TeiPlugin
public final class FtbQuestsPlugin implements ITeiPlugin {
   private static final int W = 160;
   private static final TeiCategory QUESTS = new TeiCategory(
      TrulyEnoughItems.id("ftb_quests"), Component.translatable("tei.category.tei.ftb_quests"), icon("ftbquests:book", Items.BOOK), 160, 48, List.of(), 0
   );
   private static final TeiCategory CRATES = new TeiCategory(
      TrulyEnoughItems.id("ftb_loot_crates"),
      Component.translatable("tei.category.tei.ftb_loot_crates"),
      icon("ftbquests:lootcrate", Items.CHEST),
      160,
      36,
      List.of(),
      1
   );
   private final boolean present = Services.PLATFORM.isModLoaded("ftbquests");
   private volatile FtbQuestsEntries.Snapshot data = FtbQuestsEntries.EMPTY;
   @Nullable
   private static volatile FtbQuestsPlugin instance;
   /** The quest/crate displays currently live in the index, by entry key, with the signature they were built from. */
   private final Map<String, FtbQuestsPlugin.Live> live = new ConcurrentHashMap<>();

   public FtbQuestsPlugin() {
      instance = this;
   }

   @Override
   public ResourceLocation id() {
      return TrulyEnoughItems.id("ftbquests");
   }

   @Override
   public void prepare(RegistryAccess access) {
      if (this.present) {
         try {
            this.data = FtbQuestsData.read();
            TrulyEnoughItems.LOGGER.debug("[TEI] FTB Quests: {} quest page(s), {} loot crate page(s)", this.data.quests().size(), this.data.crates().size());
         } catch (Throwable var3) {
            this.data = FtbQuestsEntries.EMPTY;
            TrulyEnoughItems.LOGGER.warn("[TEI] Could not read the FTB Quests quest book: {}", var3.toString());
         }
      }
   }

   @Override
   public void clear() {
      this.data = FtbQuestsEntries.EMPTY;
      this.live.clear();
   }

   /**
    * FTB Quests asks recipe viewers to refresh on every quest/task completion and every editor change. Rebuilding the
    * whole index for that (tens of thousands of displays, seconds of work partly on the render thread) dropped the
    * frame rate each time a task completed. Instead re-read the quest book and swap only the quest/crate pages that
    * changed, through the index's runtime add/hide (the same path JEI's runtime recipe edits use).
    *
    * @return false while an index build is running (retry after it); true otherwise. With no index yet there is
    *         nothing to patch: the coming build reads the quest book itself.
    */
   static boolean refresh() {
      FtbQuestsPlugin self = instance;
      RecipeIndex index = IndexManager.get();
      if (IndexManager.isBuilding()) {
         return false;
      } else if (self == null || !self.present || index == RecipeIndex.EMPTY) {
         return true;
      } else {
         FtbQuestsEntries.Snapshot next = FtbQuestsData.read();
         Map<String, Object> wanted = new LinkedHashMap<>();

         for (FtbQuestsEntries.QuestEntry q : next.quests()) {
            wanted.put("q" + q.id(), q);
         }

         for (FtbQuestsEntries.CrateEntry c : next.crates()) {
            wanted.put("c" + c.id(), c);
         }

         List<TeiDisplay> remove = new ArrayList<>();
         List<TeiDisplay> add = new ArrayList<>();
         self.live.entrySet().removeIf(e -> {
            Object entry = wanted.get(e.getKey());
            if (entry != null && signature(entry).equals(e.getValue().signature())) {
               return false;
            } else {
               remove.add(e.getValue().display());
               return true;
            }
         });

         for (Entry<String, Object> e : wanted.entrySet()) {
            if (!self.live.containsKey(e.getKey())) {
               TeiDisplay d = e.getValue() instanceof FtbQuestsEntries.QuestEntry q
                  ? new FtbQuestsPlugin.QuestDisplay(q)
                  : new FtbQuestsPlugin.CrateDisplay((FtbQuestsEntries.CrateEntry)e.getValue());
               self.live.put(e.getKey(), new FtbQuestsPlugin.Live(d, signature(e.getValue())));
               add.add(d);
            }
         }

         self.data = next;
         index.hideDisplays(remove);
         index.addDisplays(add);
         return true;
      }
   }

   /** What a page shows: id, title, task and reward stacks (item, count, components). Equal signature, same page. */
   private static String signature(Object entry) {
      StringBuilder sb = new StringBuilder();
      if (entry instanceof FtbQuestsEntries.QuestEntry q) {
         sb.append(q.id()).append('|').append(q.title().getString()).append('|');
         stack(sb, q.icon());

         for (FtbQuestsEntries.TaskItems t : q.tasks()) {
            sb.append("|t").append(t.count());

            for (ItemStack s : t.items()) {
               stack(sb, s);
            }
         }

         for (FtbQuestsEntries.RewardSlot r : q.rewards()) {
            sb.append("|r");

            for (int i = 0; i < r.stacks().size(); i++) {
               sb.append(r.min()[i]).append('-').append(r.max()[i]);
               stack(sb, r.stacks().get(i));
            }
         }
      } else if (entry instanceof FtbQuestsEntries.CrateEntry c) {
         sb.append(c.id()).append('|').append(c.title().getString()).append('|');
         stack(sb, c.crate());

         for (FtbQuestsEntries.CrateReward r : c.rewards()) {
            sb.append('|').append(r.chance());
            stack(sb, r.stack());
         }
      }

      return sb.toString();
   }

   private static void stack(StringBuilder sb, ItemStack s) {
      sb.append(BuiltInRegistries.ITEM.getKey(s.getItem())).append('x').append(s.getCount()).append('#').append(s.getComponentsPatch().hashCode()).append(';');
   }

   private record Live(TeiDisplay display, String signature) {
   }

   @Override
   public void register(TeiRegistry r) {
      FtbQuestsEntries.Snapshot d = this.data;
      this.live.clear();
      if (!d.quests().isEmpty()) {
         r.addCategory(QUESTS);

         for (FtbQuestsEntries.QuestEntry q : d.quests()) {
            FtbQuestsPlugin.QuestDisplay display = new FtbQuestsPlugin.QuestDisplay(q);
            this.live.put("q" + q.id(), new FtbQuestsPlugin.Live(display, signature(q)));
            r.addDisplay(display);
         }
      }

      if (!d.crates().isEmpty()) {
         r.addCategory(CRATES);

         for (FtbQuestsEntries.CrateEntry c : d.crates()) {
            FtbQuestsPlugin.CrateDisplay display = new FtbQuestsPlugin.CrateDisplay(c);
            this.live.put("c" + c.id(), new FtbQuestsPlugin.Live(display, signature(c)));
            r.addDisplay(display);
         }
      }
   }

   private static ItemStack icon(String id, Item fallback) {
      Item item = (Item)BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
      return new ItemStack(item == Items.AIR ? fallback : item);
   }

   private static int rows(int n, int cols) {
      return Math.max(1, (n + cols - 1) / cols);
   }

   private static void header(GuiGraphics g, Font font, ItemStack icon, Component title, int x, int y, int color) {
      int tw = Math.min(font.width(title), 140);
      int hx = x + (140 - tw) / 2;
      g.renderItem(icon, hx, y + 1);
      TeiDraw.fit(g, font, title, hx + 20, y + 5, 140, color, true);
   }

   private static final class CrateDisplay implements TeiDisplay {
      private static final int COLS = 5;
      private final FtbQuestsEntries.CrateEntry c;
      private final List<TeiSlot> slots = new ArrayList<>();
      private final Map<TeiSlot, Float> chances = new IdentityHashMap<>();
      private final int height;
      private final int arrowX;
      private final int arrowY;

      CrateDisplay(FtbQuestsEntries.CrateEntry c) {
         this.c = c;
         FtbQuestsPlugin.Grid g = new FtbQuestsPlugin.Grid(1, 1, c.rewards().size(), 5);
         this.slots.add(TeiSlot.input(g.leftX(0), g.leftY(0), List.of(c.crate())));

         for (int i = 0; i < c.rewards().size(); i++) {
            FtbQuestsEntries.CrateReward r = c.rewards().get(i);
            TeiSlot s = TeiSlot.output(g.rightX(i), g.rightY(i), List.of(r.stack()))
               .withNote(Component.translatable("tei.ftbquests.chance", new Object[]{percent(r.chance())}));
            this.slots.add(s);
            this.chances.put(s, r.chance());
         }

         this.height = g.height;
         this.arrowX = g.arrowX;
         this.arrowY = g.arrowY;
      }

      private static String percent(float chance) {
         float p = chance * 100.0F;
         return !(p >= 10.0F) && p != (float)Math.round(p) ? String.format(Locale.ROOT, "%.2f", p) : String.valueOf(Math.round(p));
      }

      @Override
      public ResourceLocation id() {
         return TrulyEnoughItems.id("ftb_loot_crates/" + this.c.id().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_"));
      }

      @Override
      public TeiCategory category() {
         return FtbQuestsPlugin.CRATES;
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }

      @Override
      public List<TeiSlot> slots() {
         return this.slots;
      }

      @Override
      public int width() {
         return 160;
      }

      @Override
      public int height() {
         return this.height;
      }

      @Override
      public float chance(TeiSlot slot) {
         Float f = this.chances.get(slot);
         return f == null ? 1.0F : f;
      }

      @Override
      public void render(GuiGraphics g, Font font, int x, int y, int mouseX, int mouseY, long tick) {
         FtbQuestsPlugin.header(g, font, this.c.crate(), this.c.title(), x, y, -12566464);
         TeiDraw.emptyArrow(g, x + this.arrowX, y + this.arrowY);
      }
   }

   private static final class Grid {
      static final int TOP = 20;
      static final int GAP = 6;
      static final int ARROW_W = 24;
      final int leftCols;
      final int rightCols;
      final int leftTop;
      final int rightTop;
      final int leftX0;
      final int rightX0;
      final int arrowX;
      final int arrowY;
      final int height;

      Grid(int left, int maxLeft, int right, int maxRight) {
         this.leftCols = Math.max(1, Math.min(maxLeft, left));
         this.rightCols = Math.max(1, Math.min(maxRight, right));
         int lr = FtbQuestsPlugin.rows(left, this.leftCols);
         int rr = FtbQuestsPlugin.rows(right, this.rightCols);
         int r = Math.max(lr, rr);
         int lw = left == 0 ? 0 : this.leftCols * 18;
         int rw = right == 0 ? 0 : this.rightCols * 18;
         int total = lw + 6 + 24 + 6 + rw;
         this.leftX0 = (160 - total) / 2;
         this.arrowX = this.leftX0 + lw + 6;
         this.rightX0 = this.arrowX + 24 + 6;
         this.leftTop = 20 + (r - lr) * 9;
         this.rightTop = 20 + (r - rr) * 9;
         this.arrowY = 20 + (r * 18 - 17) / 2;
         this.height = 20 + r * 18;
      }

      int leftX(int i) {
         return this.leftX0 + i % this.leftCols * 18;
      }

      int leftY(int i) {
         return this.leftTop + i / this.leftCols * 18;
      }

      int rightX(int i) {
         return this.rightX0 + i % this.rightCols * 18;
      }

      int rightY(int i) {
         return this.rightTop + i / this.rightCols * 18;
      }
   }

   private static final class QuestDisplay implements TeiDisplay {
      private static final int TASK_COLS = 4;
      private static final int REWARD_COLS = 3;
      private static final int TOP = 20;
      private final FtbQuestsEntries.QuestEntry q;
      private final List<TeiSlot> slots = new ArrayList<>();
      private final java.util.Map<TeiSlot, FtbQuestsEntries.RewardSlot> rewardOf = new java.util.IdentityHashMap<>();
      private final int height;
      private final int arrowX;
      private final int arrowY;

      QuestDisplay(FtbQuestsEntries.QuestEntry q) {
         this.q = q;
         FtbQuestsPlugin.Grid g = new FtbQuestsPlugin.Grid(q.tasks().size(), 4, q.rewards().size(), 3);

         for (int i = 0; i < q.tasks().size(); i++) {
            FtbQuestsEntries.TaskItems t = q.tasks().get(i);
            int amount = t.count() > 1L ? (int)Math.min(2147483647L, t.count()) : 0;
            this.slots.add(new TeiSlot(g.leftX(i), g.leftY(i), t.items(), TeiSlot.Role.INPUT, false, amount, null, true));
         }

         for (int i = 0; i < q.rewards().size(); i++) {
            FtbQuestsEntries.RewardSlot r = q.rewards().get(i);
            TeiSlot s = TeiSlot.output(g.rightX(i), g.rightY(i), r.stacks()).withNote(r.note());
            this.slots.add(s);
            this.rewardOf.put(s, r);
         }

         this.height = g.height;
         this.arrowX = g.arrowX;
         this.arrowY = g.arrowY;
      }

      @Override
      public ResourceLocation id() {
         return TrulyEnoughItems.id("ftb_quests/" + Long.toHexString(this.q.id()).toLowerCase(Locale.ROOT));
      }

      @Override
      public TeiCategory category() {
         return FtbQuestsPlugin.QUESTS;
      }

      @Override
      public boolean usableForRecipeTree() {
         return false;
      }

      @Override
      public List<TeiSlot> slots() {
         return this.slots;
      }

      @Override
      public String amountLabel(TeiSlot slot, ItemStack shown) {
         FtbQuestsEntries.RewardSlot r = this.rewardOf.get(slot);
         if (r != null) {
            // The renderer may show a grouped icon rather than the exact stack: match by item and components too
            for (int pass = 0; pass < 2; pass++) {
               for (int i = 0; i < r.stacks().size(); i++) {
                  ItemStack st = r.stacks().get(i);
                  if (pass == 0 ? st == shown : ItemStack.isSameItemSameComponents(st, shown)) {
                     return r.min()[i] == r.max()[i] ? null : r.min()[i] + "-" + r.max()[i];
                  }
               }
            }
         }

         return null;
      }

      @Override
      public int width() {
         return 160;
      }

      @Override
      public int height() {
         return this.height;
      }

      @Override
      public void render(GuiGraphics g, Font font, int x, int y, int mouseX, int mouseY, long tick) {
         boolean over = this.overTitle(mouseX - x, mouseY - y);
         Component title = (Component)(over ? this.q.title().copy().withStyle(ChatFormatting.UNDERLINE) : this.q.title());
         FtbQuestsPlugin.header(g, font, this.q.icon(), title, x, y, over ? -14659392 : -12566464);
         TeiDraw.emptyArrow(g, x + this.arrowX, y + this.arrowY);
      }

      private boolean overTitle(int relX, int relY) {
         return relX >= 0 && relX < 160 && relY >= 0 && relY < 18;
      }

      @Override
      public List<Component> tooltip(int relX, int relY) {
         return !this.overTitle(relX, relY)
            ? List.of()
            : List.of(this.q.title(), Component.translatable("tei.ftbquests.open_quest").withStyle(ChatFormatting.GRAY));
      }

      @Override
      public boolean mouseClicked(double relX, double relY, int button) {
         if (button == 0 && this.overTitle((int)relX, (int)relY)) {
            long id = this.q.id();
            Minecraft.getInstance().execute(() -> FtbQuestsData.openQuest(id));
            return true;
         } else {
            return false;
         }
      }
   }
}
