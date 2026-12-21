package dev.lorp.tei.api;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public record TeiSlot(int x, int y, List<ItemStack> stacks, TeiSlot.Role role, boolean large, int amount, @Nullable Component note, boolean drawBack) {
   public TeiSlot(int x, int y, List<ItemStack> stacks, TeiSlot.Role role, boolean large, int amount, @Nullable Component note, boolean drawBack) {
      // Shared stacks instead of one copy per slot (see StackPool): most of TEI's recipe memory was duplicate stacks.
      List<ItemStack> interned = dev.lorp.tei.core.StackPool.internAll(stacks);
      if (interned != stacks) {
         dev.lorp.tei.core.StackPool.carryOver(stacks, interned);
      }

      stacks = interned;
      this.x = x;
      this.y = y;
      this.stacks = stacks;
      this.role = role;
      this.large = large;
      this.amount = amount;
      this.note = note == null ? null : dev.lorp.tei.core.StackPool.internNote(note);
      this.drawBack = drawBack;
   }

   public static TeiSlot input(int x, int y, List<ItemStack> stacks) {
      return new TeiSlot(x, y, stacks, TeiSlot.Role.INPUT, false, 0, null, true);
   }

   public static TeiSlot output(int x, int y, List<ItemStack> stacks) {
      return new TeiSlot(x, y, stacks, TeiSlot.Role.OUTPUT, false, 0, null, true);
   }

   public static TeiSlot largeOutput(int x, int y, List<ItemStack> stacks) {
      return new TeiSlot(x, y, stacks, TeiSlot.Role.OUTPUT, true, 0, null, true);
   }

   public static TeiSlot catalyst(int x, int y, List<ItemStack> stacks) {
      return new TeiSlot(x, y, stacks, TeiSlot.Role.CATALYST, false, 0, null, true);
   }

   public TeiSlot withNote(@Nullable Component note) {
      return new TeiSlot(this.x, this.y, this.stacks, this.role, this.large, this.amount, note, this.drawBack);
   }

   public TeiSlot noBack() {
      return new TeiSlot(this.x, this.y, this.stacks, this.role, this.large, this.amount, this.note, false);
   }

   public static final int HIDDEN = -10000;

   public boolean hidden() {
      return this.x <= HIDDEN;
   }

   public int size() {
      return this.large ? 26 : 18;
   }

   public ItemStack displayed(long tick) {
      return this.stacks.isEmpty() ? ItemStack.EMPTY : this.stacks.get((int)(tick / 20L % (long)this.stacks.size()));
   }

   public static enum Role {
      INPUT,
      OUTPUT,
      CATALYST;
   }
}
