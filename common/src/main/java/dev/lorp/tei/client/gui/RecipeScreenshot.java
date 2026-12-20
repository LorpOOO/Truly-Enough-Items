package dev.lorp.tei.client.gui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.TeiConfig;
import dev.lorp.tei.api.TeiCategory;
import java.io.File;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.SystemToast;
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

      try {
         save("tei/recipes/" + path, d, true);
      } catch (Throwable var4) {
         TrulyEnoughItems.LOGGER.error("[TEI] Failed to take recipe screenshot of {}", id, var4);
         Minecraft.getInstance().gui.getChat().addMessage(Component.translatable("screenshot.failure", new Object[]{String.valueOf(var4.getMessage())}));
      }
   }

   private static void save(String path, TeiDisplay d, boolean announce) {
      int[] b = d.bounds();
      int width = b[2] + 8 + Math.max(0, d.overflowRight());
      int height = b[3] + 8;
      long tick = dev.lorp.tei.client.CycleClock.tick();
      Consumer<GuiGraphics> renderer = g -> DisplayRenderer.render(g, d, 4 - b[0], 4 - b[1], -1000, -1000, tick);
      if (!RenderSystem.isOnRenderThread()) {
         RenderSystem.recordRenderCall(() -> saveInner(path, width, height, renderer, announce));
      } else {
         saveInner(path, width, height, renderer, announce);
      }
   }

   private static final int EXPORT_PER_FRAME = 4;
   private static boolean exporting;

   public static void takeAll(TeiCategory category, List<TeiDisplay> displays) {
      if (exporting || displays.isEmpty()) {
         return;
      }

      exporting = true;
      String dir = "tei/categories/" + category.id().getNamespace() + "/" + category.id().getPath().replace("/", "_");
      Deque<TeiDisplay> queue = new ArrayDeque<>(displays);
      int total = displays.size();
      RenderSystem.recordRenderCall(() -> exportStep(dir, queue, total));
   }

   private static void exportStep(String dir, Deque<TeiDisplay> queue, int total) {
      for (int i = 0; i < EXPORT_PER_FRAME && !queue.isEmpty(); i++) {
         TeiDisplay d = queue.poll();
         ResourceLocation id = d.id();
         String name = id == null ? "recipe" : (id.getNamespace() + "_" + id.getPath()).replace("/", "_");
         try {
            save(dir + "/" + name, d, false);
         } catch (Throwable e) {
            TrulyEnoughItems.LOGGER.error("[TEI] Failed to export recipe {}", id, e);
         }
      }

      if (!queue.isEmpty()) {
         RenderSystem.recordRenderCall(() -> exportStep(dir, queue, total));
      } else {
         exporting = false;
         Minecraft mc = Minecraft.getInstance();
         File folder = new File(new File(mc.gameDirectory, SCREENSHOTS_DIRNAME), dir);
         Component link = Component.literal(dir)
            .withStyle(Style.EMPTY.withUnderlined(true).withClickEvent(new ClickEvent(Action.OPEN_FILE, folder.getAbsolutePath())));
         Component msg = Component.translatable("tei.recipes.export_category.done", total, link);
         mc.gui.getChat().addMessage(msg);
         SystemToast.add(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.translatable("tei.recipes.export_category.toast"), Component.literal(String.valueOf(total)));
      }
   }

   public static void save(String path, int width, int height, Consumer<GuiGraphics> renderer) {
      if (!RenderSystem.isOnRenderThread()) {
         RenderSystem.recordRenderCall(() -> saveInner(path, width, height, renderer, true));
      } else {
         saveInner(path, width, height, renderer, true);
      }
   }

   private static void saveInner(String path, int width, int height, Consumer<GuiGraphics> renderer, boolean announce) {
      try {
         saveChecked(path, width, height, renderer, announce);
      } catch (Throwable var7) {
         TrulyEnoughItems.LOGGER.error("[TEI] Failed to save recipe screenshot {}", path, var7);
         Minecraft mc = Minecraft.getInstance();

         try {
            mc.getMainRenderTarget().bindWrite(true);
         } catch (Throwable var6) {
         }

         if (announce) {
            mc.gui.getChat().addMessage(Component.translatable("screenshot.failure", new Object[]{String.valueOf(var7.getMessage())}));
         }
      }
   }

   private static void saveChecked(String path, int width, int height, Consumer<GuiGraphics> renderer, boolean announce) {
      Minecraft mc = Minecraft.getInstance();
      int configured = TeiConfig.RECIPE_SCREENSHOT_SCALE.get();
      int scale = configured < 1 ? Math.max(1, (int)mc.getWindow().getGuiScale()) : configured;
      int maxTexture = RenderSystem.maxSupportedTextureSize();
      int largest = Math.max(1, Math.max(width, height));
      if (largest > maxTexture) {
         throw new IllegalStateException("Recipe is " + width + "x" + height + ", larger than the maximum texture size " + maxTexture);
      }

      scale = Math.max(1, Math.min(scale, maxTexture / largest));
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
               if (announce) {
                  mc.execute(() -> mc.gui.getChat().addMessage(m));
               }
            }
         );
      } catch (Throwable var20) {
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
