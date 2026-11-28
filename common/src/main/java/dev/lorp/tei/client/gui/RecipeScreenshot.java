package dev.lorp.tei.client.gui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.TeiConfig;
import java.io.File;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent.Action;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

public final class RecipeScreenshot {
   private static final String SCREENSHOTS_DIRNAME = "screenshots";

   private RecipeScreenshot() {
   }

   public static void take(TeiDisplay d) {
      ResourceLocation id = d.id();
      String path = id == null ? "unknown-recipe" : id.getNamespace() + "/" + id.getPath().replace("/", "_");
      int width = d.width() + 8;
      int height = d.height() + 8;
      save("tei/recipes/" + path, width, height, g -> DisplayRenderer.render(g, d, 4, 4, -1000, -1000, System.currentTimeMillis() / 50L));
   }

   public static void save(String path, int width, int height, Consumer<GuiGraphics> renderer) {
      if (!RenderSystem.isOnRenderThread()) {
         RenderSystem.recordRenderCall(() -> saveInner(path, width, height, renderer));
      } else {
         saveInner(path, width, height, renderer);
      }
   }

   private static void saveInner(String path, int width, int height, Consumer<GuiGraphics> renderer) {
      Minecraft mc = Minecraft.getInstance();
      int configured = TeiConfig.RECIPE_SCREENSHOT_SCALE.get();
      int scale = configured < 1 ? Math.max(1, (int)mc.getWindow().getGuiScale()) : configured;
      RenderTarget fb = new TextureTarget(width * scale, height * scale, true, Minecraft.ON_OSX);
      fb.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
      fb.clear(Minecraft.ON_OSX);
      fb.bindWrite(true);
      Matrix4fStack view = RenderSystem.getModelViewStack();
      view.pushMatrix();
      view.identity();
      view.translate(-1.0F, 1.0F, 0.0F);
      view.scale(2.0F / (float)width, -2.0F / (float)height, -0.001F);
      view.translate(0.0F, 0.0F, 10.0F);
      RenderSystem.applyModelViewMatrix();
      Matrix4f backupProj = RenderSystem.getProjectionMatrix();
      VertexSorting backupSort = RenderSystem.getVertexSorting();
      RenderSystem.setProjectionMatrix(new Matrix4f().identity(), VertexSorting.ORTHOGRAPHIC_Z);
      GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
      DisplayRenderer.offscreen = true;

      try {
         renderer.accept(g);
         g.flush();
      } catch (Throwable var18) {
         TrulyEnoughItems.LOGGER.error("[TEI] Failed to render recipe screenshot", var18);
      } finally {
         DisplayRenderer.offscreen = false;
         RenderSystem.setProjectionMatrix(backupProj, backupSort);
         view.popMatrix();
         RenderSystem.applyModelViewMatrix();
      }

      NativeImage image;
      try {
         fb.unbindWrite();
         mc.getMainRenderTarget().bindWrite(true);
         image = new NativeImage(fb.width, fb.height, false);

         try {
            RenderSystem.bindTexture(fb.getColorTextureId());
            image.downloadTexture(0, false);
            image.flipY();
         } catch (Throwable var19) {
            image.close();
            throw var19;
         }
      } finally {
         // Always free the off-screen framebuffer (FBO + colour/depth textures), even when the readback fails.
         fb.destroyBuffers();
      }

      File screenshots = new File(mc.gameDirectory, "screenshots");
      screenshots.mkdir();
      String filename = filename(screenshots, path);
      File file = new File(screenshots, filename);
      file.getParentFile().mkdirs();
      try {
         Util.ioPool()
         .execute(
            () -> {
               Component message;
               try {
                  image.writeToFile(file);
                  Component link = Component.literal(filename)
                     .withStyle(Style.EMPTY.withUnderlined(true).withClickEvent(new ClickEvent(Action.OPEN_FILE, file.getAbsolutePath())));
                  message = Component.translatable("screenshot.success", new Object[]{link});
               } catch (Throwable var9x) {
                  TrulyEnoughItems.LOGGER.error("[TEI] Failed to write screenshot", var9x);
                  message = Component.translatable("screenshot.failure", new Object[]{var9x.getMessage()});
               } finally {
                  image.close();
               }

               Component m = message;
               mc.execute(() -> mc.gui.getChat().addMessage(m));
            }
         );
      } catch (Throwable var20) {
         // The IO task owns the image; if it could not be submitted, nothing else will close it.
         image.close();
         TrulyEnoughItems.LOGGER.error("[TEI] Failed to save recipe screenshot", var20);
      }
   }

   private static String filename(File directory, String path) {
      int i = 1;

      while (new File(directory, path + (i == 1 ? "" : "_" + i) + ".png").exists()) {
         i++;
      }

      return path + (i == 1 ? "" : "_" + i) + ".png";
   }
}
