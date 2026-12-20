package dev.lorp.tei.plugin.external;

import dev.lorp.tei.api.ITeiPlugin;
import java.util.ArrayDeque;
import org.jetbrains.annotations.Nullable;

abstract class SlicedBridge implements ITeiPlugin {
   interface SliceJob {
      boolean step(long deadlineNs);
   }

   @Nullable
   protected ArrayDeque<Runnable> regSteps;
   @Nullable
   protected SliceJob job;

   protected void onStepsDone() {
   }

   protected void release() {
   }

   protected final void dropWork() {
      this.regSteps = null;
      this.job = null;
   }

   @Override
   public final boolean prepareStep(long deadlineNs) {
      ArrayDeque<Runnable> steps = this.regSteps;
      if (steps != null) {
         boolean failed = true;

         try {
            do {
               steps.poll().run();
            } while (!steps.isEmpty() && System.nanoTime() < deadlineNs);

            if (steps.isEmpty()) {
               this.regSteps = null;
               this.onStepsDone();
            }

            failed = false;
         } finally {
            if (failed) {
               this.dropWork();
               this.release();
            }
         }

         return false;
      }

      SliceJob j = this.job;
      if (j == null) {
         return true;
      }

      boolean done = true;

      try {
         done = j.step(deadlineNs);
      } finally {
         if (done) {
            this.job = null;
            this.release();
         }
      }

      return done;
   }
}
