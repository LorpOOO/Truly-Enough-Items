package dev.lorp.tei.plugin.multiblock;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.lorp.tei.TrulyEnoughItems;
import dev.lorp.tei.platform.ClientServices;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

final class SceneMesh implements AutoCloseable {
   private static final float RESORT_COSINE = 0.996F;
   private static final int START_BYTES = 65536;
   private static boolean warned;
   private final List<Layer> layers = new ArrayList<>();

   private static final class Layer {
      final RenderType type;
      final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
      @Nullable
      MeshData.SortState sort;
      final Vector3f sortedFrom = new Vector3f();

      Layer(RenderType type) {
         this.type = type;
      }
   }

   static VertexSorting along(Vector3f view) {
      return VertexSorting.byDistance(p -> -p.dot(view));
   }

   SceneMesh(SceneLevel level, Collection<BlockPos> blocks, Vector3f view) {
      Map<RenderType, ByteBufferBuilder> memory = new LinkedHashMap<>();
      Map<RenderType, BufferBuilder> building = new LinkedHashMap<>();
      PoseStack pose = new PoseStack();
      RandomSource random = RandomSource.create();

      try {
         for (BlockPos pos : blocks) {
            BlockState st = level.getBlockState(pos);
            FluidState fluid = st.getFluidState();
            if (!fluid.isEmpty()) {
               try {
                  VertexConsumer to = begin(memory, building, ItemBlockRenderTypes.getRenderLayer(fluid));
                  Minecraft.getInstance().getBlockRenderer().renderLiquid(pos, level, new SectionOffset(to, pos), st, fluid);
               } catch (Throwable t) {
                  warn(st, t);
               }
            }

            if (st.getRenderShape() == RenderShape.MODEL) {
               pose.pushPose();
               pose.translate((float)pos.getX(), (float)pos.getY(), (float)pos.getZ());
               try {
                  ClientServices.CLIENT.tesselateBlock(st, pos, level, pose, type -> begin(memory, building, type), random);
               } catch (Throwable t) {
                  warn(st, t);
               }

               pose.popPose();
            }
         }

         for (Entry<RenderType, BufferBuilder> e : building.entrySet()) {
            MeshData mesh = e.getValue().build();
            if (mesh != null) {
               Layer layer = new Layer(e.getKey());
               this.layers.add(layer);
               if (e.getKey().sortOnUpload()) {
                  layer.sort = mesh.sortQuads(memory.get(e.getKey()), along(view));
                  layer.sortedFrom.set(view);
               }

               layer.buffer.bind();
               layer.buffer.upload(mesh);
            }
         }

         this.layers.sort(java.util.Comparator.comparing(l -> l.sort != null));
      } finally {
         VertexBuffer.unbind();
         memory.values().forEach(ByteBufferBuilder::close);
         ModelBlockRenderer.clearCache();
      }
   }

   private static int startSize(RenderType type) {
      return Math.min(type.bufferSize(), START_BYTES);
   }

   private static BufferBuilder begin(Map<RenderType, ByteBufferBuilder> memory, Map<RenderType, BufferBuilder> building, RenderType type) {
      return building.computeIfAbsent(
         type, t -> new BufferBuilder(memory.computeIfAbsent(t, k -> new ByteBufferBuilder(startSize(k))), t.mode(), t.format())
      );
   }

   private static void warn(BlockState st, Throwable t) {
      if (!warned) {
         warned = true;
         TrulyEnoughItems.LOGGER.warn("[TEI] {} could not be drawn in a multiblock (logged once)", st, t);
      }
   }

   void draw(Matrix4f modelView, boolean translucent, Vector3f view) {
      for (Layer layer : this.layers) {
         if (layer.sort != null == translucent) {
            int target = Minecraft.useShaderTransparency() ? GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) : -1;
            layer.type.setupRenderState();
            if (target >= 0) {
               GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target);
            }

            layer.buffer.bind();
            if (layer.sort != null && layer.sortedFrom.dot(view) < RESORT_COSINE) {
               resort(layer, view);
            }

            layer.buffer.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            VertexBuffer.unbind();
            layer.type.clearRenderState();
            if (target >= 0) {
               GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target);
            }
         }
      }
   }

   private static void resort(Layer layer, Vector3f view) {
      try (ByteBufferBuilder memory = new ByteBufferBuilder(startSize(layer.type))) {
         ByteBufferBuilder.Result sorted = layer.sort.buildSortedIndexBuffer(memory, along(view));
         if (sorted != null) {
            layer.buffer.uploadIndexBuffer(sorted);
         }

         layer.sortedFrom.set(view);
      }
   }

   @Override
   public void close() {
      this.layers.forEach(l -> l.buffer.close());
      this.layers.clear();
   }

   private record SectionOffset(VertexConsumer to, float x, float y, float z) implements VertexConsumer {
      SectionOffset(VertexConsumer to, BlockPos pos) {
         this(to, pos.getX() - (pos.getX() & 15), pos.getY() - (pos.getY() & 15), pos.getZ() - (pos.getZ() & 15));
      }

      @Override
      public VertexConsumer addVertex(float px, float py, float pz) {
         this.to.addVertex(px + this.x, py + this.y, pz + this.z);
         return this;
      }

      @Override
      public VertexConsumer setColor(int r, int g, int b, int a) {
         this.to.setColor(r, g, b, a);
         return this;
      }

      @Override
      public VertexConsumer setUv(float u, float v) {
         this.to.setUv(u, v);
         return this;
      }

      @Override
      public VertexConsumer setUv1(int u, int v) {
         this.to.setUv1(u, v);
         return this;
      }

      @Override
      public VertexConsumer setUv2(int u, int v) {
         this.to.setUv2(u, v);
         return this;
      }

      @Override
      public VertexConsumer setNormal(float nx, float ny, float nz) {
         this.to.setNormal(nx, ny, nz);
         return this;
      }
   }
}
