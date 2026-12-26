package dev.lorp.tei.mixin;

import dev.lorp.tei.client.ModIngredientStacks;
import dev.lorp.tei.client.PatchouliBookSpot;
import dev.lorp.tei.client.ScreenTooltips;
import dev.lorp.tei.client.SmoothTextures;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.spongepowered.asm.mixin.Shadow;
import dev.lorp.tei.client.gui.DisplayRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({GuiGraphics.class})
public abstract class GuiGraphicsMixin implements ScreenTooltips.TooltipInvoker {
   @Shadow
   private void renderTooltipInternal(Font font, List<ClientTooltipComponent> lines, int x, int y, ClientTooltipPositioner positioner) {
      throw new AssertionError();
   }

   @Override
   public void tei$renderTooltip(Font font, List<ClientTooltipComponent> lines, int x, int y, ClientTooltipPositioner positioner) {
      this.renderTooltipInternal(font, lines, x, y, positioner);
   }

   @Inject(method = {"renderTooltipInternal"}, at = {@At("HEAD")})
   private void tei$captureTooltip(Font font, List<ClientTooltipComponent> lines, int x, int y, ClientTooltipPositioner positioner, CallbackInfo ci) {
      ScreenTooltips.captured((GuiGraphics)(Object)this, font, lines, x, y, positioner);
      PatchouliBookSpot.capture((GuiGraphics)(Object)this, font, lines, x, y, positioner);
   }

   @Shadow
   abstract void innerBlit(ResourceLocation texture, int x1, int x2, int y1, int y2, int z, float u1, float u2, float v1, float v2);

   @Shadow
   abstract void innerBlit(
      ResourceLocation texture, int x1, int x2, int y1, int y2, int z, float u1, float u2, float v1, float v2, float r, float g, float b, float a
   );

   @Inject(method = {"innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFF)V"}, at = {@At("HEAD")}, cancellable = true)
   private void tei$smooth(
      ResourceLocation texture, int x1, int x2, int y1, int y2, int z, float u1, float u2, float v1, float v2, CallbackInfo ci
   ) {
      ResourceLocation smooth = SmoothTextures.replacement(
         ((GuiGraphics)(Object)this).pose().last().pose(), texture, x1, x2, y1, y2, u1, u2, v1, v2
      );
      if (smooth != null) {
         ci.cancel();
         this.innerBlit(smooth, x1, x2, y1, y2, z, u1, u2, v1, v2);
      }
   }

   @Inject(method = {"innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFFFFFF)V"}, at = {@At("HEAD")}, cancellable = true)
   private void tei$smoothTinted(
      ResourceLocation texture, int x1, int x2, int y1, int y2, int z, float u1, float u2, float v1, float v2, float r, float g, float b, float a, CallbackInfo ci
   ) {
      ResourceLocation smooth = SmoothTextures.replacement(
         ((GuiGraphics)(Object)this).pose().last().pose(), texture, x1, x2, y1, y2, u1, u2, v1, v2
      );
      if (smooth != null) {
         ci.cancel();
         this.innerBlit(smooth, x1, x2, y1, y2, z, u1, u2, v1, v2, r, g, b, a);
      }
   }

   @Unique
   private static boolean tei$mapping;

   @Inject(
      method = {"renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void tei$renderModIngredient(LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed, int guiOffset, CallbackInfo ci) {
      if (!stack.isEmpty() && stack.is(ModIngredientStacks.CARRIER) && ModIngredientStacks.render((GuiGraphics)(Object)this, stack, x, y)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"enableScissor"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void tei$poseScissor(int minX, int minY, int maxX, int maxY, CallbackInfo ci) {
      if (!tei$mapping && DisplayRenderer.poseScissor > 0) {
         GuiGraphics g = (GuiGraphics)(Object)this;
         Matrix4f m = g.pose().last().pose();
         if ((m.properties() & 4) == 0) {
            float x0 = Float.MAX_VALUE;
            float y0 = Float.MAX_VALUE;
            float x1 = -Float.MAX_VALUE;
            float y1 = -Float.MAX_VALUE;
            Vector3f v = new Vector3f();

            for (int i = 0; i < 4; i++) {
               m.transformPosition((i & 1) == 0 ? (float)minX : (float)maxX, (i & 2) == 0 ? (float)minY : (float)maxY, 0.0F, v);
               x0 = Math.min(x0, v.x);
               y0 = Math.min(y0, v.y);
               x1 = Math.max(x1, v.x);
               y1 = Math.max(y1, v.y);
            }

            int nx0 = (int)Math.floor((double)(x0 + 0.001F));
            int ny0 = (int)Math.floor((double)(y0 + 0.001F));
            int nx1 = (int)Math.ceil((double)(x1 - 0.001F));
            int ny1 = (int)Math.ceil((double)(y1 - 0.001F));
            if (nx0 != minX || ny0 != minY || nx1 != maxX || ny1 != maxY) {
               ci.cancel();
               tei$mapping = true;

               try {
                  g.enableScissor(nx0, ny0, Math.max(nx0, nx1), Math.max(ny0, ny1));
               } finally {
                  tei$mapping = false;
               }
            }
         }
      }
   }
}
