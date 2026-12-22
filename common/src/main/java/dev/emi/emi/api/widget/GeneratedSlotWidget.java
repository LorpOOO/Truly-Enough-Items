package dev.emi.emi.api.widget;

import dev.emi.emi.api.render.EmiRender;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.runtime.EmiDrawContext;
import dev.lorp.tei.client.SlotVariety;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;

public class GeneratedSlotWidget extends SlotWidget {
   private static final int INCREMENT = 1000;
   private final Function<Random, EmiIngredient> stackSupplier;
   private final int unique;
   private long lastGenerate = 0L;
   private static final int SAMPLES = 24;
   private EmiIngredient stack = null;
   private Boolean varies;

   public GeneratedSlotWidget(Function<Random, EmiIngredient> stackSupplier, int unique, int x, int y) {
      super(EmiStack.EMPTY, x, y);
      this.stackSupplier = stackSupplier;
      this.unique = unique;
   }

   @Override
   public void drawOverlay(GuiGraphics draw, int mouseX, int mouseY, float delta) {
      EmiDrawContext context = EmiDrawContext.wrap(draw);
      if (!this.tei$isResult() && !this.getStack().isEmpty() && this.varies()) {
         int off = 1;
         if (this.output) {
            off = 5;
         }

         EmiRender.renderIngredientIcon(this.getStack(), context.raw(), this.x + off, this.y + off);
      }

      super.drawOverlay(context.raw(), mouseX, mouseY, delta);
   }

   @Override
   public EmiIngredient getStack() {
      long time = dev.lorp.tei.client.CycleClock.seconds();
      if (this.stack == null || time > this.lastGenerate) {
         this.lastGenerate = time;
         EmiIngredient next = this.stackSupplier.apply(this.getRandom(time));
         if (this.stack != null && this.varies == Boolean.FALSE && SlotVariety.differ(this.stack, next)) {
            this.varies = true;
         }

         this.stack = next;
      }

      return this.stack;
   }

   private boolean varies() {
      if (this.varies == null) {
         this.varies = this.sample();
      }

      return this.varies;
   }

   private boolean sample() {
      try {
         EmiIngredient first = this.getStack();
         if (SlotVariety.several(first)) {
            return true;
         }

         for (int i = 0; i < SAMPLES; i++) {
            if (SlotVariety.differ(first, this.stackSupplier.apply(new Random(i * 7919L + this.unique)))) {
               return true;
            }
         }

         return false;
      } catch (RuntimeException e) {
         return true;
      }
   }

   private Random getRandom(long time) {
      return new Random((long)new Random(time ^ (long)this.unique).nextInt());
   }
}
