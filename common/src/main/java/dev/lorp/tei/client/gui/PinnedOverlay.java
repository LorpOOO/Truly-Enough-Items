package dev.lorp.tei.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.lorp.tei.api.TeiDisplay;
import dev.lorp.tei.client.PinnedRecipes;
import dev.lorp.tei.core.IndexManager;
import dev.lorp.tei.platform.ClientServices;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class PinnedOverlay {
   public static final PinnedOverlay INSTANCE = new PinnedOverlay();
   @Nullable
   private PinnedRecipes.Pin dragging;
   private double dragOffX;
   private double dragOffY;
   @Nullable
   private ItemStack hovered;

   private PinnedOverlay() {
   }

   /** Drops the stack and pin held from the world being left. */
   public void reset() {
      this.dragging = null;
      this.hovered = null;
   }

   @Nullable
   private static TeiDisplay display(PinnedRecipes.Pin p) {
      return IndexManager.get().byRecipeId(p.recipe);
   }

   private static boolean onFrame(PinnedRecipes.Pin p, TeiDisplay d, double mx, double my) {
      return mx >= (double)(p.x - 4) && mx < (double)(p.x + d.width() + 4) && my >= (double)(p.y - 4) && my < (double)(p.y + d.height() + 4);
   }

   private static void clamp(PinnedRecipes.Pin p, TeiDisplay d, Screen s) {
      p.x = Mth.clamp(p.x, 4, Math.max(4, s.width - d.width() - 4));
      p.y = Mth.clamp(p.y, 4, Math.max(4, s.height - d.height() - 4));
   }

   public void render(Screen screen, GuiGraphics g, int mx, int my) {
      this.hovered = null;
      List<PinnedRecipes.Pin> pins = PinnedRecipes.pins();
      if (!pins.isEmpty()) {
         long tick = dev.lorp.tei.client.CycleClock.tick();
         List<Component> tooltip = null;
         DisplayRenderer.Hover tipHover = null;
         g.flush();
         RenderSystem.clear(256, Minecraft.ON_OSX);
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 300.0F);

         for (PinnedRecipes.Pin p : new ArrayList<>(pins)) {
            TeiDisplay d = display(p);
            if (d != null) {
               clamp(p, d, screen);
               DisplayRenderer.Hover h = DisplayRenderer.render(g, d, p.x, p.y, mx, my, tick);
               if (h != null) {
                  tooltip = h.tooltip();
                  tipHover = h;
                  this.hovered = h.stack();
               }
            }
         }

         if (tooltip != null && this.dragging == null) {
            ClientServices.CLIENT
               .renderTooltip(
                  g,
                  Minecraft.getInstance().font,
                  tooltip,
                  DisplayRenderer.image(tipHover),
                  tipHover != null && tipHover.stack() != null ? tipHover.stack() : ItemStack.EMPTY,
                  mx,
                  my
               );
         }

         g.pose().popPose();
      }
   }

   public boolean removeAt(double mx, double my) {
      PinnedRecipes.Pin p = this.at(mx, my);
      if (p == null) {
         return false;
      } else {
         PinnedRecipes.remove(p);
         return true;
      }
   }

   @Nullable
   public ItemStack hoveredStack() {
      return this.hovered;
   }

   @Nullable
   private PinnedRecipes.Pin at(double mx, double my) {
      List<PinnedRecipes.Pin> pins = PinnedRecipes.pins();

      for (int i = pins.size() - 1; i >= 0; i--) {
         PinnedRecipes.Pin p = pins.get(i);
         TeiDisplay d = display(p);
         if (d != null && onFrame(p, d, mx, my)) {
            return p;
         }
      }

      return null;
   }

   public boolean mouseClicked(double mx, double my, int button) {
      PinnedRecipes.Pin p = this.at(mx, my);
      if (p == null) {
         return false;
      } else if (this.hovered != null && !this.hovered.isEmpty()) {
         if (button == 0) {
            RecipeScreen.open(this.hovered, false);
         } else if (button == 1) {
            RecipeScreen.open(this.hovered, true);
         }

         return true;
      } else if (button == 1) {
         PinnedRecipes.remove(p);
         return true;
      } else if (button == 0) {
         PinnedRecipes.raise(p);
         this.dragging = p;
         this.dragOffX = mx - (double)p.x;
         this.dragOffY = my - (double)p.y;
         return true;
      } else {
         return true;
      }
   }

   public boolean mouseDragged(double mx, double my) {
      if (this.dragging == null) {
         return false;
      } else {
         this.dragging.x = (int)(mx - this.dragOffX);
         this.dragging.y = (int)(my - this.dragOffY);
         return true;
      }
   }

   public boolean mouseReleased() {
      if (this.dragging == null) {
         return false;
      } else {
         this.dragging = null;
         PinnedRecipes.save();
         return true;
      }
   }

   public boolean mouseScrolled(double mx, double my, double delta) {
      PinnedRecipes.Pin p = this.at(mx, my);
      if (p == null) {
         return false;
      } else {
         TeiDisplay d = display(p);
         return d != null && d.mouseScrolled(mx - (double)p.x, my - (double)p.y, delta);
      }
   }
}
