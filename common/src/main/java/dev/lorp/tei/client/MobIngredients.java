package dev.lorp.tei.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.client.gui.DisplayRenderer;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class MobIngredients {
   public static final String TYPE_ID = "tei:mob";
   private static final int SIZE = 16;
   private static final float BODY_YAW = 210.0F;
   private static final float WINGS_UP = 0.25F;
   private static final float MOUSE_TURN = 20.0F;
   private static final float BIG_WIDTH = 2.5F;
   private static final float BIG_HEIGHT = 3.5F;
   private static final int FULL_LIGHT = 15728880;
   private static final Map<EntityType<?>, MobFrame> FRAMES = new IdentityHashMap<>();
   private static final Map<EntityType<?>, Optional<LivingEntity>> MOBS = new IdentityHashMap<>();
   private static WeakReference<ClientLevel> mobsLevel = new WeakReference<>(null);
   private static final Set<EntityType<?>> DRAWN_DIRECTLY = Collections.newSetFromMap(new IdentityHashMap<>());
   private static final ModIngredientStacks.Handler HANDLER = new ModIngredientStacks.Handler() {
      @Override
      public void render(GuiGraphics g, Object ingredient) {
         draw(g, (EntityType<?>)ingredient);
      }

      @Override
      public List<Component> tooltip(Object ingredient) {
         return new ArrayList<>(List.of(((EntityType<?>)ingredient).getDescription()));
      }

      @Override
      public String name(Object ingredient) {
         return ((EntityType<?>)ingredient).getDescription().getString();
      }

      @Override
      public String namespace(Object ingredient) {
         return BuiltInRegistries.ENTITY_TYPE.getKey((EntityType<?>)ingredient).getNamespace();
      }

      @Override
      public String uid(Object ingredient) {
         return BuiltInRegistries.ENTITY_TYPE.getKey((EntityType<?>)ingredient).toString();
      }
   };

   private MobIngredients() {
   }

   public static ItemStack stack(EntityType<?> type) {
      return ModIngredientStacks.carrier(TYPE_ID, TYPE_ID, type, HANDLER, true);
   }

   public static boolean isMob(ItemStack stack) {
      ModIngredientStacks.Entry e = stack.is(ModIngredientStacks.CARRIER) ? ModIngredientStacks.entry(stack) : null;
      return e != null && TYPE_ID.equals(e.typeId());
   }

   public static void withoutHitboxes(Runnable draw) {
      EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
      boolean hitboxes = dispatcher.shouldRenderHitBoxes();
      dispatcher.setRenderHitBoxes(false);

      try {
         draw.run();
      } finally {
         dispatcher.setRenderHitBoxes(hitboxes);
         dispatcher.setRenderShadow(true);
      }
   }

   private static Optional<LivingEntity> mob(EntityType<?> type) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level == null) {
         return Optional.empty();
      }

      if (mobsLevel.get() != level) {
         MOBS.clear();
         mobsLevel = new WeakReference<>(level);
      }

      Optional<LivingEntity> known = MOBS.get(type);
      if (known != null) {
         return known;
      }

      Optional<LivingEntity> made = Optional.empty();
      try {
         if (type.create(level) instanceof LivingEntity mob) {
            pose(mob);
            made = Optional.of(mob);
         }
      } catch (Throwable t) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Could not create {} for the item list", type, t);
      }

      MOBS.put(type, made);
      return made;
   }

   public static void clear() {
      MOBS.clear();
      FRAMES.clear();
      DRAWN_DIRECTLY.clear();
      MobImages.forget();
   }

   public static void prepare(GuiGraphics g) {
      MobImages.prepare(g);
   }

   static void release(EntityType<?> type) {
      Optional<LivingEntity> mob = MOBS.get(type);
      if (mob != null && mob.isPresent() && !DRAWN_DIRECTLY.contains(type)) {
         MOBS.remove(type);
      }
   }

   private static void draw(GuiGraphics g, EntityType<?> type) {
      Optional<LivingEntity> known = MOBS.get(type);
      if (known != null && known.isEmpty()) {
         drawPlain(g, type);
      } else if (!DisplayRenderer.offscreen() && MobImages.usable() && fullSize(g)) {
         MobImages.draw(g, type);
      } else {
         DRAWN_DIRECTLY.add(type);
         drawClipped(g, type);
      }
   }

   private static boolean fullSize(GuiGraphics g) {
      Matrix4f m = g.pose().last().pose();
      return Math.abs(m.m00() - 1.0F) < 0.001F && Math.abs(m.m11() - 1.0F) < 0.001F;
   }

   private static void drawClipped(GuiGraphics g, EntityType<?> type) {
      PoseStack pose = g.pose();
      PoseStack.Pose top = pose.last();
      boolean clip = !DisplayRenderer.offscreen();
      boolean drawn;
      g.flush();
      if (clip) {
         DisplayRenderer.poseScissor++;
         g.enableScissor(0, 0, SIZE, SIZE);
      }

      try {
         drawn = drawModel(g, type);
         while (pose.last() != top && !pose.clear()) {
            pose.popPose();
         }
      } finally {
         if (clip) {
            g.disableScissor();
            DisplayRenderer.poseScissor--;
         }
      }

      if (!drawn) {
         drawPlain(g, type);
      }
   }

   static boolean drawModel(GuiGraphics g, EntityType<?> type) {
      Optional<LivingEntity> found = mob(type);
      if (found.isEmpty()) {
         return false;
      }

      LivingEntity mob = found.get();

      try {
         withoutHitboxes(() -> drawFitted(g, mob, SIZE / 2.0F, SIZE / 2.0F, SIZE, 0.0F, 0.0F));
         return true;
      } catch (Throwable t) {
         MOBS.put(type, Optional.empty());
         TrulyEnoughItems.LOGGER.warn("[TEI] Mob {} failed to draw; its icon is used instead: {}", BuiltInRegistries.ENTITY_TYPE.getKey(type), t.toString());

         try {
            g.flush();
         } catch (Throwable ignored) {
         }

         Lighting.setupFor3DItems();
         return false;
      }
   }

   public static boolean isBig(EntityType<?> type) {
      return type.getWidth() > BIG_WIDTH || type.getHeight() > BIG_HEIGHT || MobView.of(type) != MobView.PLAIN;
   }

   public static void drawBig(GuiGraphics g, LivingEntity mob, float x, float y, float pixels, float mouseX, float mouseY) {
      pose(mob);
      float turn = (float)Math.atan((x - mouseX) / 40.0F) * MOUSE_TURN;
      float tilt = (float)Math.atan((y - mouseY) / 40.0F) * MOUSE_TURN;
      drawFitted(g, mob, x, y, pixels, turn, tilt);
   }

   private static void drawFitted(GuiGraphics g, LivingEntity mob, float x, float y, float pixels, float turn, float tilt) {
      MobView view = MobView.of(mob.getType());
      MobFrame frame = FRAMES.computeIfAbsent(mob.getType(), t -> measure(mob, view));
      InventoryScreen.renderEntityInInventory(
         g, x, y, pixels / frame.size(), new Vector3f(-frame.x(), -frame.y(), 0.0F), facing(view, turn, tilt), null, mob
      );
   }

   private static Quaternionf facing(MobView view, float turn, float tilt) {
      return new Quaternionf()
         .rotateZ((float)Math.PI)
         .rotateX((float)Math.toRadians(view.pitch() + tilt))
         .rotateY((float)Math.toRadians(view.yaw() + turn));
   }

   private static MobFrame measure(LivingEntity mob, MobView view) {
      MobFrame.Shape shape = new MobFrame.Shape();
      EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
      MobFrame frame = null;

      try {
         PoseStack pose = new PoseStack();
         pose.mulPose(facing(view, 0.0F, 0.0F));
         dispatcher.setRenderShadow(false);
         RenderSystem.runAsFancy(() -> dispatcher.render(mob, 0.0, 0.0, 0.0, 0.0F, 1.0F, pose, shape, FULL_LIGHT));
         frame = MobFrame.of(shape);
      } catch (Throwable t) {
         TrulyEnoughItems.LOGGER.debug("[TEI] Could not measure {}; its hitbox is used", mob.getType(), t);
      } finally {
         dispatcher.setRenderShadow(true);
      }

      if (frame == null) {
         float w = Math.max(0.1F, mob.getBbWidth());
         float h = Math.max(0.1F, mob.getBbHeight());
         frame = new MobFrame(0.0F, -h / 2.0F, Math.max(h * 16.0F / 14.0F, w * 16.0F / 12.0F));
      }

      return frame.viewed(view);
   }

   private static void pose(LivingEntity mob) {
      mob.setYRot(BODY_YAW);
      mob.yRotO = BODY_YAW;
      mob.setXRot(0.0F);
      mob.xRotO = 0.0F;
      mob.yBodyRot = BODY_YAW;
      mob.yBodyRotO = BODY_YAW;
      mob.yHeadRot = BODY_YAW;
      mob.yHeadRotO = BODY_YAW;
      if (mob instanceof EnderDragon dragon) {
         dragon.flapTime = WINGS_UP;
         dragon.oFlapTime = WINGS_UP;
      }
   }

   private static void drawPlain(GuiGraphics g, EntityType<?> type) {
      Item egg = dev.lorp.tei.lootview.platform.Services.getPlatform().getSpawnEggItem(type);
      if (egg != null) {
         g.renderFakeItem(new ItemStack(egg), 0, 0);
      } else {
         g.drawCenteredString(Minecraft.getInstance().font, "?", SIZE / 2, 4, -1);
      }
   }
}
