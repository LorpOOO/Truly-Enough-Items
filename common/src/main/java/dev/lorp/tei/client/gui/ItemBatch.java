package dev.lorp.tei.client.gui;

import com.mojang.blaze3d.platform.Lighting;
import dev.lorp.tei.TrulyEnoughItems;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class ItemBatch {
   private ItemStack[] stacks = new ItemStack[64];
   private BakedModel[] models = new BakedModel[64];
   private int[] pos = new int[128];
   private int count;
   private static boolean warned;

   public void add(ItemStack stack, int x, int y) {
      Minecraft mc = Minecraft.getInstance();
      BakedModel model;

      try {
         model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
      } catch (Throwable var8) {
         model = null;
         if (!warned) {
            warned = true;
            TrulyEnoughItems.LOGGER.warn("[TEI] Model lookup for {} failed in the batched item list; drawing it on its own (logged once)", stack, var8);
         } else {
            TrulyEnoughItems.LOGGER.debug("[TEI] model lookup for {} failed", stack, var8);
         }
      }

      int n = this.count;
      if (n == this.stacks.length) {
         this.stacks = Arrays.copyOf(this.stacks, n * 2);
         this.models = Arrays.copyOf(this.models, n * 2);
         this.pos = Arrays.copyOf(this.pos, n * 4);
      }

      this.stacks[n] = stack;
      this.models[n] = model;
      this.pos[n * 2] = x;
      this.pos[n * 2 + 1] = y;
      this.count = n + 1;
   }

   public void discard() {
      Arrays.fill(this.stacks, 0, this.count, null);
      Arrays.fill(this.models, 0, this.count, null);
      this.count = 0;
   }

   public boolean isEmpty() {
      return this.count == 0;
   }

   public void flush(GuiGraphics g) {
      if (this.count != 0) {
         Minecraft mc = Minecraft.getInstance();
         ItemRenderer ir = mc.getItemRenderer();
         BufferSource buffers = mc.renderBuffers().bufferSource();
         g.flush();

         for (int pass = 0; pass < 2; pass++) {
            boolean flat = pass == 0;
            boolean any = false;

            for (int i = 0, n = this.count; i < n; i++) {
               ItemStack eStack = this.stacks[i];
               BakedModel eModel = this.models[i];
               int ex = this.pos[i * 2];
               int ey = this.pos[i * 2 + 1];
               if (eModel == null) {
                  if (flat) {
                     try {
                        buffers.endBatch();
                     } catch (Throwable var16) {
                     }

                     try {
                        g.renderItem(eStack, ex, ey);
                     } catch (Throwable var15) {
                     }

                     if (any) {
                        Lighting.setupForFlatItems();
                     }
                  }
               } else if (eModel.usesBlockLight() != flat) {
                  if (!any) {
                     if (flat) {
                        Lighting.setupForFlatItems();
                     } else {
                        Lighting.setupFor3DItems();
                     }

                     any = true;
                  }

                  g.pose().pushPose();
                  g.pose().translate((float)(ex + 8), (float)(ey + 8), 150.0F);
                  g.pose().scale(16.0F, -16.0F, 16.0F);
                  Throwable failed = null;

                  try {
                     ir.render(eStack, ItemDisplayContext.GUI, false, g.pose(), buffers, 15728880, OverlayTexture.NO_OVERLAY, eModel);
                  } catch (Throwable var14) {
                     failed = var14;
                  }

                  g.pose().popPose();
                  if (failed != null) {
                     if (!warned) {
                        warned = true;
                        TrulyEnoughItems.LOGGER
                           .warn("[TEI] Item {} failed to render in the batched item list; drawing it on its own (logged once)", eStack, failed);
                     } else {
                        TrulyEnoughItems.LOGGER.debug("[TEI] item {} failed to render", eStack, failed);
                     }

                     try {
                        buffers.endBatch();
                     } catch (Throwable var13) {
                     }

                     try {
                        g.renderItem(eStack, ex, ey);
                     } catch (Throwable var12) {
                     }

                     if (flat) {
                        Lighting.setupForFlatItems();
                     } else {
                        Lighting.setupFor3DItems();
                     }
                  }
               }
            }

            if (any) {
               buffers.endBatch();
            }
         }

         Lighting.setupFor3DItems();
         Arrays.fill(this.stacks, 0, this.count, null);
         Arrays.fill(this.models, 0, this.count, null);
         this.count = 0;
      }
   }
}
